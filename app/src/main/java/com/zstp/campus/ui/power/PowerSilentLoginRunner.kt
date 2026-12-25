package com.zstp.campus.ui.power

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

sealed interface PowerSilentLoginResult {
    data object Success : PowerSilentLoginResult
    data object NeedManualVerification : PowerSilentLoginResult
    data class BadCredential(val message: String) : PowerSilentLoginResult
    data class Error(val message: String) : PowerSilentLoginResult
}

/**
 * Headless temporary WebView used only when the ecardhall session probe says the cookie expired.
 * Never shown; 20s timeout; strictly destroyed afterwards. Fills the school unified-auth form and
 * submits it, aborting if a captcha/slider/SMS/second-factor challenge is detected.
 */
object PowerSilentLoginRunner {
    private const val START_URL = "https://ecardhall.zstp.edu.cn/"
    private const val POLL_MS = 900L
    private const val TIMEOUT_MS = 20_000L

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun run(context: Context, username: String, password: String): PowerSilentLoginResult =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                val appContext = context.applicationContext
                val handler = Handler(Looper.getMainLooper())
                val finished = AtomicBoolean(false)
                var webView: WebView? = null
                var pollTask: Runnable? = null
                var submitted = false
                val startedAt = System.currentTimeMillis()

                fun cleanup() {
                    pollTask?.let { handler.removeCallbacks(it) }
                    handler.removeCallbacksAndMessages(null)
                    val view = webView
                    webView = null
                    if (view != null) {
                        runCatching { view.stopLoading() }
                        runCatching { view.loadUrl("about:blank") }
                        runCatching { (view.parent as? ViewGroup)?.removeView(view) }
                        runCatching { view.destroy() }
                    }
                }

                fun finish(result: PowerSilentLoginResult) {
                    if (!finished.compareAndSet(false, true)) return
                    cleanup()
                    if (continuation.isActive) continuation.resume(result)
                }

                continuation.invokeOnCancellation {
                    if (finished.compareAndSet(false, true)) cleanup()
                }

                val pollJs = """
                    (function(){
                      try{
                        var u = document.querySelector('input[name="username"], input#username, input[name="yhm"], input[name="account"], input[type="text"], input[type="tel"]');
                        var p = document.querySelector('input[type="password"]');
                        var verifyEl = document.querySelector('input[placeholder*="验证码"], input[name*="captcha" i], input[id*="captcha" i], input[name*="verify" i], input[id*="verify" i], [class*="slider" i], [class*="captcha" i], [id*="captcha" i], [class*="verify" i]');
                        var text = document.body ? (document.body.innerText || '') : '';
                        var verifyText = /验证码|滑块|短信验证|二次认证|动态码|图形验证/.test(text);
                        return JSON.stringify({ href: location.href, text: text, hasUser: !!u, hasPass: !!p, verify: !!(verifyEl || verifyText) });
                      }catch(e){ return JSON.stringify({ href: location.href, text: '', hasUser: false, hasPass: false, verify: false }); }
                    })()
                """.trimIndent()
                val fillJs = buildFillJs(username, password)
                var pollRunnable: Runnable? = null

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
                        finish(PowerSilentLoginResult.Error("WebView 不可用"))
                        return
                    }
                    if (System.currentTimeMillis() - startedAt > TIMEOUT_MS) {
                        finish(PowerSilentLoginResult.Error("统一认证自动登录超时"))
                        return
                    }
                    view.evaluateJavascript(pollJs) { raw ->
                        if (finished.get()) return@evaluateJavascript
                        val json = runCatching { JSONObject(raw ?: "{}") }.getOrNull()
                        if (json == null) {
                            scheduleNext()
                            return@evaluateJavascript
                        }
                        val href = json.optString("href")
                        val text = json.optString("text")
                        badCredentialLine(text)?.let {
                            finish(PowerSilentLoginResult.BadCredential(it))
                            return@evaluateJavascript
                        }
                        val host = runCatching { android.net.Uri.parse(href).host.orEmpty() }.getOrDefault("")
                        val loginHint = text.contains("统一身份认证") || text.contains("账号登录") ||
                            text.contains("请输入学号") || text.contains("用户登录")
                        val onCampusPortal = host.endsWith("zstp.edu.cn") &&
                            !host.contains("sso") && !host.contains("authserver") &&
                            (host.contains("ecardhall") || host.contains("ecarduser")) &&
                            !href.contains("login", true)
                        if (onCampusPortal && !loginHint) {
                            runCatching { CookieManager.getInstance().flush() }
                            finish(PowerSilentLoginResult.Success)
                            return@evaluateJavascript
                        }
                        if (json.optBoolean("verify")) {
                            finish(PowerSilentLoginResult.NeedManualVerification)
                            return@evaluateJavascript
                        }
                        if (json.optBoolean("hasUser") && json.optBoolean("hasPass") && !submitted) {
                            submitted = true
                            view.evaluateJavascript(fillJs, null)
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
                        override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean = false
                    }
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
                    view.loadUrl(START_URL)
                    val runnable = Runnable { poll() }
                    pollRunnable = runnable
                    handler.postDelayed(runnable, 1200L)
                } catch (e: Exception) {
                    finish(PowerSilentLoginResult.Error(e.message ?: "无法启动统一认证 WebView"))
                }
            }
        }

    private fun buildFillJs(username: String, password: String): String {
        val user = JSONObject.quote(username)
        val pass = JSONObject.quote(password)
        return """
            (function(){
              try{
                function setVal(el, val){
                  var proto = Object.getPrototypeOf(el);
                  var desc = Object.getOwnPropertyDescriptor(proto, 'value');
                  if(desc && desc.set){ desc.set.call(el, val); } else { el.value = val; }
                  el.dispatchEvent(new Event('input', {bubbles:true}));
                  el.dispatchEvent(new Event('change', {bubbles:true}));
                  el.dispatchEvent(new Event('blur', {bubbles:true}));
                }
                var u = document.querySelector('input[name="username"], input#username, input[name="yhm"], input[name="account"], input[type="text"], input[type="tel"]');
                var p = document.querySelector('input[type="password"]');
                if(!u || !p) return 'no_fields';
                setVal(u, $user);
                setVal(p, $pass);
                var btn = document.querySelector('button[type="submit"], input[type="submit"], button');
                if(btn){ btn.click(); } else if(u.form){ u.form.submit(); } else { return 'no_submit'; }
                return 'submitted';
              }catch(e){ return 'error'; }
            })()
        """.trimIndent()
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
