import Foundation

/// Shared JS snippets and host validation for the power WebViews (manual and headless auto refresh).
/// Mirrors Android's PowerWebJs so both platforms apply identical rules.
enum PowerWebJs {
    static let homeURL = "https://ecardhall.zstp.edu.cn/"

    static let textJS = "(function(){try{return document.body?document.body.innerText:''}catch(e){return ''}})()"

    /// Page snapshot used by the headless runner: URL, text, login fields and verification hints.
    static let pollJS = """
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
    """

    static let clickPowerJS = """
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

    /// Template for filling the school unified-auth form; use fillJs(username:password:) to substitute safely.
    static let fillJsTemplate = """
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
    """

    /// Installed only on an allowed school page that shows a password field, and only before the
    /// user has answered the save prompt. Reports the submitted account to the native bridge.
    static let credentialHookJS = """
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
            if(u && p && u.value && p.value && window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.zstpCred){
              window.webkit.messageHandlers.zstpCred.postMessage({username: u.value, password: p.value});
            }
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

    /// Substitutes __USERNAME__ / __PASSWORD__ in one pass so placeholder text inside values is safe.
    static func fillJs(username: String, password: String) -> String {
        let parts = fillJsTemplate.components(separatedBy: "__USERNAME__")
        guard parts.count == 2 else { return fillJsTemplate }
        let rest = parts[1].components(separatedBy: "__PASSWORD__")
        guard rest.count == 2 else { return fillJsTemplate }
        return parts[0] + jsQuote(username) + rest[0] + jsQuote(password) + rest[1]
    }

    /// Exact allow-list: https only, host is zstp.edu.cn or a subdomain of it.
    static func isAllowedSchoolHost(_ urlString: String?) -> Bool {
        guard let urlString else { return false }
        let trimmed = urlString.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let url = URL(string: trimmed),
              let scheme = url.scheme?.lowercased(), scheme == "https",
              let host = url.host?.lowercased()
        else { return false }
        return host == "zstp.edu.cn" || host.hasSuffix(".zstp.edu.cn")
    }

    /// Cookie domain check (leading dots are common for domain cookies).
    static func isSchoolCookieDomain(_ domain: String) -> Bool {
        var value = domain.lowercased()
        while value.hasPrefix(".") { value.removeFirst() }
        return value == "zstp.edu.cn" || value.hasSuffix(".zstp.edu.cn")
    }

    /// WKWebView returns the JS string directly (or, on older WebKit, as a JSON string).
    static func parsePollPayload(_ raw: Any?) -> [String: Any]? {
        if let dict = raw as? [String: Any] { return dict }
        guard let text = raw as? String, let data = text.data(using: .utf8) else { return nil }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
    }

    private static func jsQuote(_ value: String) -> String {
        if let data = try? JSONSerialization.data(withJSONObject: [value], options: []),
           let text = String(data: data, encoding: .utf8) {
            return String(text.dropFirst().dropLast())
        }
        return "\"\""
    }
}
