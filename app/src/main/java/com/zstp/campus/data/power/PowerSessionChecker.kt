package com.zstp.campus.data.power

import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

sealed interface PowerSessionStatus {
    data object Valid : PowerSessionStatus
    data object Invalid : PowerSessionStatus
    data class Error(val message: String) : PowerSessionStatus
}

/** Lightweight one-card (ecardhall) session probe carrying the WebView CookieManager cookies. */
object PowerSessionChecker {
    private const val HOME_URL = "https://ecardhall.zstp.edu.cn/"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun check(): PowerSessionStatus = withContext(Dispatchers.IO) {
        try {
            val cookie = runCatching { CookieManager.getInstance().getCookie(HOME_URL) }.getOrNull().orEmpty()
            val builder = Request.Builder().url(HOME_URL).header("User-Agent", UA)
            if (cookie.isNotBlank()) builder.header("Cookie", cookie)
            client.newCall(builder.build()).execute().use { response ->
                val location = response.header("Location").orEmpty()
                when {
                    response.code in 300..399 -> {
                        if (location.contains("ecardhall.zstp.edu.cn") && !location.contains("login", true)) {
                            PowerSessionStatus.Valid
                        } else {
                            PowerSessionStatus.Invalid
                        }
                    }
                    response.code == 401 || response.code == 403 -> PowerSessionStatus.Invalid
                    !response.isSuccessful -> PowerSessionStatus.Error("HTTP ${response.code}")
                    else -> {
                        val body = response.body?.string().orEmpty()
                        val loginPage = body.contains("统一身份认证") || body.contains("账号登录") ||
                            body.contains("请输入学号") || body.contains("用户登录")
                        if (loginPage) PowerSessionStatus.Invalid else PowerSessionStatus.Valid
                    }
                }
            }
        } catch (e: Exception) {
            PowerSessionStatus.Error(e.message ?: "网络异常")
        }
    }
}
