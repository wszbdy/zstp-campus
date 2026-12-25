package com.zstp.campus.ui.power

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import com.zstp.campus.data.power.PowerReading
import com.zstp.campus.data.power.parsePowerReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

sealed interface PowerAutoRefreshResult {
    data object Success : PowerAutoRefreshResult
    data object NeedManualVerification : PowerAutoRefreshResult
    data class BadCredential(val message: String) : PowerAutoRefreshResult
    data class Error(val message: String) : PowerAutoRefreshResult
}

/**
 * One-channel headless refresh: a single temporary WebView opens ecardhall, either reads the
 * balance directly (cookie still valid), or fills the unified-auth form once, then clicks
 * 「电费充值」 and reads "剩余电量：xx度" in the same WebView.
 *
 * Never shown; 20s timeout; strictly destroyed afterwards. Aborts on captcha/slider/SMS/2FA.
 * Read-only: it never taps recharge/pay buttons.
 */
object PowerAutoRefreshRunner {
    private const val POLL_MS = 900L
    private const val FIRST_POLL_MS = 1_200L
    private const val TIMEOUT_MS = 20_000L
    private const val MAX_CLICK_ATTEMPTS = 3
    private const val CLICK_RETRY_GAP_MS = 2_500L

    /** True when the WebView cookie store has any cookie usable for the campus portal. */
    fun hasCampusCookie(): Boolean = runCatching {
        CookieManager.getInstance().getCookie(PowerWebJs.HOME_URL).orEmpty().isNotBlank()
    }.getOrDefault(false)

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun run(
        context: Context,
        credentials: Pair<String, String>?,
        onReading: (PowerReading) -> Unit,
    ): PowerAutoRefreshResult = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val appContext = context.applicationContext
            val handler = Handler(Looper.getMainLooper())
            val finished = AtomicBoolean(false)
            var webView: WebView? = null
            var pollTask: Runnable? = null
            var pollRunnable: Runnable? = null
            var submitted = false
            var clickAttempts = 0
            var lastClickAt = 0L
            val startedAt = System.currentTimeMillis()

            fun cleanup() {
                pollTask?.let { handler.removeCallbacks(it) }
                handler.removeCallbacksAndMessages(null)
                val view = webView
                webView = null
                if (view != null) {
                    runCatching { CookieManager.getInstance().flush() }
                    runCatching { view.stopLoading() }
                    runCatching { view.loadUrl("about:blank") }
                    runCatching { (view.parent as? ViewGroup)?.removeView(view) }
                    runCatching { view.destroy() }
                }
            }

            fun finish(result: PowerAutoRefreshResult) {
                if (!finished.compareAndSet(false, true)) return
                cleanup()
                if (continuation.isActive) continuation.resume(result)
            }

            continuation.invokeOnCancellation {
                if (finished.compareAndSet(false, true)) cleanup()
            }

            fun scheduleNext() {
                if (finished.get()) return
                val runnable = pollRunnable ?: return
                pollTask = runnable
                handler.postDelayed(runnable, POLL_MS)
            }

            fun poll() {
                if (finished.get()) return
                val view = webView
                if (view == null) {
                    finish(PowerAutoRefreshResult.Error("WebView 不可用"))
                    return
                }
                if (System.currentTimeMillis() - startedAt > TIMEOUT_MS) {
                    finish(PowerAutoRefreshResult.Error("电量自动刷新超时"))
                    return
                }
                view.evaluateJavascript(PowerWebJs.POLL_JS) { raw ->
                    if (finished.get()) return@evaluateJavascript
                    val json = PowerWebJs.parsePollJson(raw)
                    if (json == null) {
                        scheduleNext()
                        return@evaluateJavascript
                    }
                    val href = json.optString("href")
                    val text = json.optString("text")
                    val allowedHost = PowerWebJs.isAllowedSchoolHost(href)

                    parsePowerReading(text)?.let { reading ->
                        runCatching { CookieManager.getInstance().flush() }
                        onReading(reading)
                        finish(PowerAutoRefreshResult.Success)
                        return@evaluateJavascript
                    }

                    badCredentialLine(text)?.let { line ->
                        finish(PowerAutoRefreshResult.BadCredential(line))
                        return@evaluateJavascript
                    }

                    val hasUser = json.optBoolean("hasUser")
                    val hasPass = json.optBoolean("hasPass")
                    val loginHint = text.contains("统一身份认证") || text.contains("账号登录") ||
                        text.contains("请输入学号") || text.contains("用户登录")
                    val hasLoginFields = hasUser && hasPass

                    if (json.optBoolean("verify") && (hasLoginFields || loginHint)) {
                        finish(PowerAutoRefreshResult.NeedManualVerification)
                        return@evaluateJavascript
                    }

                    if (hasLoginFields) {
                        if (!allowedHost) {
                            finish(PowerAutoRefreshResult.Error("登录页地址异常"))
                            return@evaluateJavascript
                        }
                        val creds = credentials
                        if (creds == null) {
                            finish(PowerAutoRefreshResult.Error("电费登录已失效，请手动查询"))
                            return@evaluateJavascript
                        }
                        if (!submitted) {
                            submitted = true
                            view.evaluateJavascript(PowerWebJs.fillJs(creds.first, creds.second)) { fillRaw ->
                                if (finished.get()) return@evaluateJavascript
                                if (!fillRaw.orEmpty().contains("submitted")) submitted = false
                            }
                        }
                    } else if (allowedHost && text.contains("电费充值")) {
                        val now = System.currentTimeMillis()
                        if (clickAttempts < MAX_CLICK_ATTEMPTS && now - lastClickAt >= CLICK_RETRY_GAP_MS) {
                            clickAttempts++
                            lastClickAt = now
                            view.evaluateJavascript(PowerWebJs.CLICK_POWER_JS, null)
                        }
                    }
                    scheduleNext()
                }
            }

            try {
                val view = WebView(appContext)
                webView = view
                view.settings.javaScriptEnabled = true
                view.settings.domStorageEnabled = true
                view.settings.javaScriptCanOpenWindowsAutomatically = true
                view.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?,
                    ): Boolean = false
                }
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
                view.loadUrl(PowerWebJs.HOME_URL)
                val runnable = Runnable { poll() }
                pollRunnable = runnable
                handler.postDelayed(runnable, FIRST_POLL_MS)
            } catch (e: Exception) {
                finish(PowerAutoRefreshResult.Error(e.message ?: "无法启动电费刷新 WebView"))
            }
        }
    }

    private fun badCredentialLine(text: String): String? {
        val markers = listOf(
            "密码错误", "用户名或密码错误", "账号或密码错误", "用户名或密码不正确",
            "账号或密码不正确", "用户不存在", "账号不存在", "已被锁定", "已锁定",
            "账户已冻结", "账号已冻结",
        )
        val hit = markers.firstOrNull { text.contains(it) } ?: return null
        return text.lines().firstOrNull { it.contains(hit) }?.trim()?.take(80) ?: hit
    }
}
