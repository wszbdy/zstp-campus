package com.zstp.campus.ui.power

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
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
import com.zstp.campus.data.power.parsePowerReading
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import org.json.JSONTokener

private const val POWER_HOME_URL = "https://ecardhall.zstp.edu.cn/"
private const val POLL_MS = 900L

private class PollState {
    var found = false
    var polling = false
    var clickAttempts = 0
}

private const val TEXT_JS =
    "(function(){try{return document.body?document.body.innerText:''}catch(e){return ''}})()"

private const val CLICK_POWER_JS = """
(function(){
  try{
    var all=document.querySelectorAll('*');
    for(var i=0;i<all.length;i++){
      var el=all[i];
      if(el.children.length===0 && (el.textContent||'').trim()==='电费充值'){
        el.click();
        if(el.parentElement){ el.parentElement.click(); }
        return 'clicked';
      }
    }
  }catch(e){}
  return 'none';
})()
"""

private const val CREDENTIAL_HOOK_JS = """
(function(){
  try{
    if(window.__zstpCredHook) return;
    window.__zstpCredHook = true;
    function report(){
      try{
        var u=document.querySelector('input[name="username"], input#username, input[name="yhm"], input[name="account"], input[type="text"], input[type="tel"]');
        var p=document.querySelector('input[type="password"]');
        if(u && p && u.value && p.value && window.ZstpCredBridge){ window.ZstpCredBridge.onCredentials(u.value, p.value); }
      }catch(e){}
    }
    document.addEventListener('submit', report, true);
    document.addEventListener('keydown', function(e){ if(e.key==='Enter') setTimeout(report, 50); }, true);
    document.addEventListener('click', function(e){
      var t=e.target;
      if(t && (t.type==='submit' || /登录|登 录/.test((t.textContent||'')))) setTimeout(report, 50);
    }, true);
  }catch(e){}
})()
"""

/**
 * Embedded school SSO + 一卡通服务大厅 WebView.
 * After the user signs in with 学号 + 密码, it opens 电费充值 and polls the page text for
 * "剩余电量：xx度". Read-only: it never taps recharge/pay buttons.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PowerWebViewScreen(vm: PowerViewModel) {
    val c = cdsColors
    val context = LocalContext.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    val pollState = remember { PollState() }
    val webHolder = remember { arrayOfNulls<WebView>(1) }
    var progress by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("正在打开学校统一认证…") }
    var capturedCredentials by remember { mutableStateOf<Pair<String, String>?>(null) }
    var capturePrompted by remember { mutableStateOf(false) }

    BackHandler { vm.closeWeb() }

    DisposableEffect(Unit) {
        onDispose {
            handler.removeCallbacksAndMessages(null)
            webHolder[0]?.let { web ->
                runCatching { CookieManager.getInstance().flush() }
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
                web.evaluateJavascript(TEXT_JS) { raw ->
                    if (pollState.found) return@evaluateJavascript
                    val text = runCatching { JSONTokener(raw).nextValue() as? String ?: "" }.getOrDefault("")
                    val reading = parsePowerReading(text)
                    if (reading != null) {
                        pollState.found = true
                        vm.onReading(reading)
                        return@evaluateJavascript
                    }
                    val loginPage = text.contains("统一身份认证") ||
                        text.contains("账号登录") ||
                        text.contains("请输入学号") ||
                        text.contains("用户登录")
                    if (text.contains("电费充值") && pollState.clickAttempts < 2) {
                        pollState.clickAttempts++
                        status = "已进入服务大厅，正在打开电费查询…"
                        web.evaluateJavascript(CLICK_POWER_JS) { }
                    } else if (loginPage) {
                        status = "请使用学号 + 密码登录学校统一认证"
                    } else {
                        status = "正在读取宿舍电费…"
                    }
                }
                handler.postDelayed(this, POLL_MS)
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
                    .cdsTap(onTap = { vm.closeWeb() }),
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
                Text("电费查询", color = c.ink, fontSize = CdsType.titleLg, fontWeight = FontWeight.Bold)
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
                        settings.databaseEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onCredentials(username: String, password: String) {
                                    if (username.isBlank() || password.isBlank()) return
                                    handler.post {
                                        if (!capturePrompted) capturedCredentials = username to password
                                    }
                                }
                            },
                            "ZstpCredBridge",
                        )
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                progress = 100
                                if (!url.isNullOrBlank() && url.contains("zstp.edu.cn")) {
                                    view?.evaluateJavascript(CREDENTIAL_HOOK_JS, null)
                                }
                                startPolling()
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean = false
                        }
                        webHolder[0] = this
                        loadUrl(POWER_HOME_URL)
                    }
                },
            )
        }
        Text(
            text = "登录后自动打开「电费充值」并读取剩余电量；只读，不会执行充值。",
            color = c.muted,
            fontSize = CdsType.caption,
            modifier = Modifier.padding(horizontal = CdsLayout.gutter, vertical = CdsSpace.sm),
        )
    }

    val pending = capturedCredentials
    if (pending != null && !capturePrompted) {
        AlertDialog(
            onDismissRequest = {
                capturePrompted = true
                capturedCredentials = null
            },
            title = { Text("保存统一认证账号？") },
            text = {
                Text(
                    "检测到本次手动登录使用的账号 ${pending.first}。是否加密保存在本机，用于电费会话过期时自动重新登录？" +
                        "账号密码仅保存在本机，不会上传。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.savePowerCredentials(pending.first, pending.second)
                    capturePrompted = true
                    capturedCredentials = null
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = {
                    capturePrompted = true
                    capturedCredentials = null
                }) { Text("不保存") }
            },
        )
    }
}
