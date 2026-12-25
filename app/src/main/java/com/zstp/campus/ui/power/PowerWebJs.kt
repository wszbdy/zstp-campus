package com.zstp.campus.ui.power

import org.json.JSONObject
import org.json.JSONTokener
import java.net.URI

/**
 * Shared JS snippets and host validation for the power WebViews (manual and headless auto refresh).
 * Keeping one source prevents the headless runner and the visible WebView from drifting apart.
 */
object PowerWebJs {
    const val HOME_URL = "https://ecardhall.zstp.edu.cn/"

    const val TEXT_JS =
        "(function(){try{return document.body?document.body.innerText:''}catch(e){return ''}})()"

    /** Page snapshot used by the headless runner: URL, text, login fields and verification hints. */
    val POLL_JS = """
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

    val CLICK_POWER_JS = """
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
    """.trimIndent()

    /** Template for filling the school unified-auth form; use [fillJs] to substitute credentials safely. */
    val FILL_JS = """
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
            setVal(u, __USERNAME__);
            setVal(p, __PASSWORD__);
            var btn = document.querySelector('button[type="submit"], input[type="submit"], button');
            if(btn){ btn.click(); } else if(u.form){ u.form.submit(); } else { return 'no_submit'; }
            return 'submitted';
          }catch(e){ return 'error'; }
        })()
    """.trimIndent()

    /**
     * Installed only on an allowed school page that shows a password field, and only before the
     * user has answered the save prompt. Reports the submitted account to the native bridge.
     */
    val CREDENTIAL_HOOK_JS = """
        (function(){
          try{
            if(window.__zstpCredHook) return;
            if(!document.querySelector('input[type="password"]')) return;
            window.__zstpCredHook = true;
            function report(){
              try{
                if(window.__zstpCredHook !== true) return;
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
    """.trimIndent()

    /** Substitutes __USERNAME__ / __PASSWORD__ in one pass so placeholder text inside values is safe. */
    fun fillJs(username: String, password: String): String {
        val parts = FILL_JS.split("__USERNAME__", limit = 2)
        if (parts.size != 2) return FILL_JS
        val rest = parts[1].split("__PASSWORD__", limit = 2)
        if (rest.size != 2) return FILL_JS
        return parts[0] + JSONObject.quote(username) + rest[0] + JSONObject.quote(password) + rest[1]
    }

    /**
     * Decodes the ValueCallback string from evaluateJavascript(POLL_JS).
     * WebView wraps a JS string result in JSON quotes, so unwrap once before parsing the object.
     */
    fun parsePollJson(raw: String?): JSONObject? {
        if (raw.isNullOrBlank()) return null
        val decoded = runCatching { JSONTokener(raw).nextValue() }.getOrNull()
        val text = (decoded as? String) ?: raw
        return runCatching { JSONObject(text) }.getOrNull()
    }

    /**
     * Exact allow-list: https only, host is zstp.edu.cn or a subdomain of it.
     * Rejects substring tricks such as `?next=zstp.edu.cn` or `zstp.edu.cn.evil.com`.
     */
    fun isAllowedSchoolHost(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "zstp.edu.cn" || host.endsWith(".zstp.edu.cn")
    }
}
