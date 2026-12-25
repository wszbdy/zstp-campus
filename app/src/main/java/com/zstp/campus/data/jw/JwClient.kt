package com.zstp.campus.data.jw

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed interface LoginOutcome {
    data object Success : LoginOutcome
    data class NeedCaptcha(val image: ByteArray, val message: String) : LoginOutcome
    data class Error(val message: String) : LoginOutcome
}

sealed interface JwApiResult<out T> {
    data class Ok<T>(val value: T) : JwApiResult<T>
    data object NeedsLogin : JwApiResult<Nothing>
    data class Error(val message: String) : JwApiResult<Nothing>
}

sealed interface SessionCheckResult {
    data object Valid : SessionCheckResult
    data object Invalid : SessionCheckResult
    data class Error(val message: String) : SessionCheckResult
}

/** HTTP client for the school's Zhengfang jwglxt (http://119.145.248.32:84/jwglxt). */
class JwClient(private val cookieJar: CookieJar) {
    private val client = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun request(url: String, referer: String? = null): Request.Builder {
        val b = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept-Language", "zh-CN,zh;q=0.9")
        if (referer != null) b.header("Referer", referer)
        return b
    }

    private fun execute(req: Request) = client.newCall(req).execute()

    suspend fun login(username: String, password: String, captcha: String? = null): LoginOutcome =
        withContext(Dispatchers.IO) {
            try {
                val loginUrl = "$BASE/xtgl/login_slogin.html"
                val page = execute(request(loginUrl).get().build()).use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext LoginOutcome.Error("教务系统无法访问：HTTP ${resp.code}")
                    }
                    resp.body?.string().orEmpty()
                }
                val csrf = extractCsrf(page)
                    ?: return@withContext LoginOutcome.Error("未找到 csrftoken，教务登录页可能已改版")

                val pubText = execute(
                    request("$BASE/xtgl/login_getPublicKey.html?time=${System.currentTimeMillis()}", loginUrl)
                        .get()
                        .build(),
                ).use { it.body?.string().orEmpty() }
                val pub = runCatching { JSONObject(pubText) }.getOrNull()
                    ?: return@withContext LoginOutcome.Error("获取加密公钥失败")
                val modulus = pub.optString("modulus")
                val exponent = pub.optString("exponent")
                if (modulus.isBlank() || exponent.isBlank()) {
                    return@withContext LoginOutcome.Error("获取加密公钥失败")
                }
                val encrypted = JwRsa.encryptPassword(password, modulus, exponent)

                val form = FormBody.Builder()
                    .add("csrftoken", csrf)
                    .add("yhm", username)
                    .add("mm", encrypted)
                if (!captcha.isNullOrBlank()) form.add("yzm", captcha.trim())
                val resp = execute(
                    request(loginUrl, loginUrl).post(form.build()).build(),
                )
                val (code, finalUrl, body) = resp.use {
                    Triple(it.code, it.request.url.toString(), it.body?.string().orEmpty())
                }
                if (code !in 200..399) {
                    return@withContext LoginOutcome.Error("登录请求失败：HTTP $code")
                }
                val tips = extractTips(body)
                val captchaRequired = body.contains("id=\"yzm\"") ||
                    body.contains("name=\"yzm\"") ||
                    tips?.contains("验证码") == true
                if (captchaRequired) {
                    val image = fetchCaptchaBytes(loginUrl)
                    return@withContext LoginOutcome.NeedCaptcha(image, tips ?: "请输入验证码")
                }
                if (tips != null) return@withContext LoginOutcome.Error(tips)
                if (looksLikeLoginPage(body) || finalUrl.contains("login_slogin")) {
                    return@withContext LoginOutcome.Error("登录失败，请检查学号或密码")
                }
                LoginOutcome.Success
            } catch (e: Exception) {
                LoginOutcome.Error(e.message ?: "网络异常，请稍后重试")
            }
        }

    private fun fetchCaptchaBytes(loginUrl: String): ByteArray = runCatching {
        execute(
            request("$BASE/kaptcha?time=${System.currentTimeMillis()}", loginUrl).get().build(),
        ).use { it.body?.bytes() ?: ByteArray(0) }
    }.getOrDefault(ByteArray(0))

    suspend fun fetchScheduleRaw(term: JwTerm): JwApiResult<String> = postApi(
        url = "$BASE/kbcx/xskbcx_cxXsKb.html?gnmkdm=N2151",
        form = linkedMapOf("xnm" to term.xnm, "xqm" to term.xqm),
        referer = "$BASE/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151",
    )

    suspend fun fetchGradesRaw(term: JwTerm): JwApiResult<String> = postApi(
        url = "$BASE/cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005",
        form = queryForm(term),
        referer = "$BASE/cjcx/cjcx_cxXsgrcj.html?gnmkdm=N305005",
    )

    suspend fun fetchExamsRaw(term: JwTerm): JwApiResult<String> = postApi(
        url = "$BASE/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105",
        form = queryForm(term),
        referer = "$BASE/kwgl/kscx_cxXsksxxIndex.html?gnmkdm=N358105",
    )

    /** 节次作息: period number -> start/end clock times. */
    suspend fun fetchPeriodTimesRaw(term: JwTerm): JwApiResult<String> = postApi(
        url = "$BASE/kbcx/xskbcx_cxRjc.html?gnmkdm=N2151",
        form = linkedMapOf(
            "xnm" to term.xnm,
            "xqm" to term.xqm,
            "kzlx" to "ck",
            "xsdm" to "",
            "kclbdm" to "",
            "kclxdm" to "",
        ),
        referer = "$BASE/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151",
    )

    /** 校历: week numbers with dates, used to derive the current teaching week. */
    suspend fun fetchCalendarRaw(term: JwTerm): JwApiResult<String> = postApi(
        url = "$BASE/kbcx/xskbcxZccx_cxZcByXnxq.html?gnmkdm=N2154",
        form = linkedMapOf("xnm" to term.xnm, "xqm" to term.xqm),
        referer = "$BASE/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151",
    )

    private fun queryForm(term: JwTerm): Map<String, String> = linkedMapOf(
        "xnm" to term.xnm,
        "xqm" to term.xqm,
        "_search" to "false",
        "nd" to System.currentTimeMillis().toString(),
        "queryModel.showCount" to "100",
        "queryModel.currentPage" to "1",
        "queryModel.sortName" to "",
        "queryModel.sortOrder" to "asc",
        "time" to "0",
    )

    /** Lightweight probe of an authenticated Zhengfang page (GET xtgl/index_initMenu.html). */
    suspend fun checkSession(): SessionCheckResult = withContext(Dispatchers.IO) {
        try {
            val url = "$BASE/xtgl/index_initMenu.html"
            execute(request(url, referer = "$BASE/xtgl/index_slogin.html").get().build()).use { resp ->
                val body = resp.body?.string().orEmpty()
                val finalUrl = resp.request.url.toString()
                when {
                    isSessionInvalid(resp.code, finalUrl, body) -> SessionCheckResult.Invalid
                    !resp.isSuccessful -> SessionCheckResult.Error("HTTP ${resp.code}")
                    else -> SessionCheckResult.Valid
                }
            }
        } catch (e: Exception) {
            SessionCheckResult.Error(e.message ?: "网络异常，请稍后重试")
        }
    }

    private suspend fun postApi(
        url: String,
        form: Map<String, String>,
        referer: String,
    ): JwApiResult<String> = withContext(Dispatchers.IO) {
        try {
            val fb = FormBody.Builder()
            form.forEach { (k, v) -> fb.add(k, v) }
            val req = request(url, referer)
                .header("X-Requested-With", "XMLHttpRequest")
                .post(fb.build())
                .build()
            execute(req).use { resp ->
                val body = resp.body?.string().orEmpty()
                val finalUrl = resp.request.url.toString()
                when {
                    isSessionInvalid(resp.code, finalUrl, body) -> JwApiResult.NeedsLogin
                    !resp.isSuccessful -> JwApiResult.Error("教务返回 HTTP ${resp.code}")
                    body.isBlank() -> JwApiResult.Error("教务返回空内容")
                    else -> JwApiResult.Ok(body)
                }
            }
        } catch (e: Exception) {
            JwApiResult.Error(e.message ?: "网络异常，请稍后重试")
        }
    }

    companion object {
        const val BASE = "http://119.145.248.32:84/jwglxt"
        private const val UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

        /** Shared session-expiry rule for normal API posts and the lightweight session probe. */
        fun isSessionInvalid(code: Int, finalUrl: String, body: String): Boolean =
            code == 901 || finalUrl.contains("login_slogin") || looksLikeLoginPage(body)

        /** Tips that mean the saved username/password itself is rejected (stop auto-login to avoid lockout). */
        fun isCredentialErrorMessage(message: String): Boolean {
            val text = message.lowercase()
            return text.contains("密码") || text.contains("用户名") || text.contains("学号") ||
                text.contains("账号") || text.contains("锁定") || text.contains("冻结") ||
                text.contains("不存在") || text.contains("验证码") || text.contains("登录失败")
        }

        fun extractCsrf(html: String): String? {
            val patterns = listOf(
                Regex("id=\"csrftoken\"[^>]*value=\"([^\"]+)\""),
                Regex("name=\"csrftoken\"[^>]*value=\"([^\"]+)\""),
                Regex("value=\"([^\"]+)\"[^>]*id=\"csrftoken\""),
            )
            for (p in patterns) {
                val v = p.find(html)?.groupValues?.getOrNull(1)?.trim()
                if (!v.isNullOrBlank()) return v
            }
            return null
        }

        fun extractTips(html: String): String? {
            val raw = Regex("id=\"tips\"[^>]*>(.*?)</", RegexOption.DOT_MATCHES_ALL)
                .find(html)?.groupValues?.getOrNull(1) ?: return null
            val text = raw
                .replace(Regex("<[^>]+>"), "")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .trim()
            return text.ifBlank { null }
        }

        fun looksLikeLoginPage(body: String): Boolean {
            val trimmed = body.trimStart()
            if (!trimmed.startsWith("<")) return false
            // The login form has id="yhm"; the dashboard page may contain "csrftoken" in JS,
            // so only the form markers count as a login page.
            return trimmed.contains("id=\"yhm\"") ||
                trimmed.contains("用户登录") ||
                trimmed.contains("login_slogin")
        }
    }
}
