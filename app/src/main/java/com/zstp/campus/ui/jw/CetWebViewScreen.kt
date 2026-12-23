package com.zstp.campus.ui.jw

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.zstp.campus.data.cet.ParsedCet
import com.zstp.campus.data.cet.parseCetResultText
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import org.json.JSONTokener

private const val CET_URL = "https://cet.neea.edu.cn/cet/"
private const val CET_POLL_MS = 900L

private class CetPollState {
    var found = false
    var polling = false
}

private const val CET_TEXT_JS =
    "(function(){try{return document.body?document.body.innerText:''}catch(e){return ''}})()"

/** Official CET score query page (cet.neea.edu.cn/cet) in a read-only WebView. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CetWebViewScreen(
    onClose: () -> Unit,
    onResult: (ParsedCet) -> Unit,
) {
    val c = cdsColors
    val context = LocalContext.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    val pollState = remember { CetPollState() }
    val webHolder = remember { arrayOfNulls<WebView>(1) }
    var progress by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("正在打开中国教育考试网…") }

    BackHandler { onClose() }

    DisposableEffect(Unit) {
        onDispose {
            handler.removeCallbacksAndMessages(null)
            webHolder[0]?.let { web ->
                runCatching { web.stopLoading() }
                runCatching { web.destroy() }
            }
            webHolder[0] = null
        }
    }

    fun startPolling() {
        if (pollState.polling || pollState.found) return
        pollState.polling = true
        val runnable = object : Runnable {
            override fun run() {
                if (pollState.found) {
                    pollState.polling = false
                    return
                }
                val web = webHolder[0]
                if (web == null) {
                    pollState.polling = false
                    return
                }
                web.evaluateJavascript(CET_TEXT_JS) { raw ->
                    if (pollState.found) return@evaluateJavascript
                    val text = runCatching { JSONTokener(raw).nextValue() as? String ?: "" }.getOrDefault("")
                    val parsed = parseCetResultText(text)
                    if (parsed != null) {
                        pollState.found = true
                        onResult(parsed)
                        return@evaluateJavascript
                    }
                    status = when {
                        text.contains("查询") && (text.contains("姓名") || text.contains("准考证")) ->
                            "请在页面输入姓名、证件号/准考证号和验证码查询"
                        text.contains("未开放") || text.contains("尚未") -> "当前不在成绩查询开放时段"
                        else -> "正在打开官方成绩查询页…"
                    }
                }
                handler.postDelayed(this, CET_POLL_MS)
            }
        }
        handler.postDelayed(runnable, 600L)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.page)
            .systemBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CdsLayout.gutter, vertical = CdsSpace.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(CdsRadius.pill))
                    .background(c.s2)
                    .cdsTap(onTap = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "关闭",
                    tint = c.ink,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.size(CdsSpace.sm))
            Column(Modifier.weight(1f)) {
                Text("四六级查询", color = c.ink, fontSize = CdsType.titleLg, fontWeight = FontWeight.Bold)
                Text(status, color = c.inkSecondary, fontSize = CdsType.caption, maxLines = 1)
            }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = c.brand,
                trackColor = c.s1,
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = CdsSpace.sm)
                .clip(RoundedCornerShape(CdsRadius.xl))
                .background(Color.White),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                progress = 100
                                startPolling()
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean = false
                        }
                        webHolder[0] = this
                        loadUrl(CET_URL)
                    }
                },
            )
        }
        Text(
            text = "官方查询页：输入姓名、证件号/准考证号和验证码；只读查询，成绩只保存在本机。",
            color = c.muted,
            fontSize = CdsType.caption,
            modifier = Modifier.padding(horizontal = CdsLayout.gutter, vertical = CdsSpace.sm),
        )
    }
}
