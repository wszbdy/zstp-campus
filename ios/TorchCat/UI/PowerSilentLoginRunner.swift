import Foundation
import WebKit

enum PowerSilentLoginResult {
    case success
    case needManualVerification
    case badCredential(String)
    case error(String)
}

/// Headless temporary WKWebView used only when the ecardhall cookie expired.
/// 20s timeout; fills the school SSO form and submits; aborts on captcha/slider/SMS/2FA.
@MainActor
enum PowerSilentLoginRunner {
    private static let startURL = URL(string: "https://ecardhall.zstp.edu.cn/")!

    static func run(username: String, password: String) async -> PowerSilentLoginResult {
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .default()
        let webView = WKWebView(frame: CGRect(x: 0, y: 0, width: 390, height: 844), configuration: config)
        var submitted = false
        defer {
            webView.stopLoading()
            webView.navigationDelegate = nil
        }
        webView.load(URLRequest(url: startURL))
        let started = Date()
        let pollJs = """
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
        let fillJs = buildFillJs(username: username, password: password)

        while Date().timeIntervalSince(started) < 20 {
            try? await Task.sleep(nanoseconds: 900_000_000)
            let raw = (try? await webView.evaluateJavaScript(pollJs)) as? String
            guard let raw, let data = raw.data(using: .utf8),
                  let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
            else { continue }
            let href = json["href"] as? String ?? ""
            let text = json["text"] as? String ?? ""
            if let bad = badCredentialLine(text) { return .badCredential(bad) }
            let host = URL(string: href)?.host ?? ""
            let loginHint = text.contains("统一身份认证") || text.contains("账号登录")
                || text.contains("请输入学号") || text.contains("用户登录")
            let onPortal = host.hasSuffix("zstp.edu.cn") && !host.contains("sso") && !host.contains("authserver")
                && (host.contains("ecardhall") || host.contains("ecarduser"))
                && !href.lowercased().contains("login")
            if onPortal && !loginHint {
                _ = await WKWebsiteDataStore.default().httpCookieStore.allCookies()
                return .success
            }
            if (json["verify"] as? Bool) == true { return .needManualVerification }
            if (json["hasUser"] as? Bool) == true, (json["hasPass"] as? Bool) == true, !submitted {
                submitted = true
                _ = try? await webView.evaluateJavaScript(fillJs)
            }
        }
        return .error("统一认证自动登录超时")
    }

    private static func buildFillJs(username: String, password: String) -> String {
        let user = jsQuote(username)
        let pass = jsQuote(password)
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
            setVal(u, \(user));
            setVal(p, \(pass));
            var btn = document.querySelector('button[type="submit"], input[type="submit"], button');
            if(btn){ btn.click(); } else if(u.form){ u.form.submit(); } else { return 'no_submit'; }
            return 'submitted';
          }catch(e){ return 'error'; }
        })()
        """
    }

    private static func jsQuote(_ value: String) -> String {
        if let data = try? JSONSerialization.data(withJSONObject: [value], options: []),
           let text = String(data: data, encoding: .utf8) {
            return String(text.dropFirst().dropLast())
        }
        return "\"\""
    }

    private static func badCredentialLine(_ text: String) -> String? {
        let markers = [
            "密码错误", "用户名或密码错误", "账号或密码错误", "用户名或密码不正确",
            "账号或密码不正确", "用户不存在", "账号不存在", "已被锁定", "已锁定",
            "账户已冻结", "账号已冻结",
        ]
        guard let hit = markers.first(where: { text.contains($0) }) else { return nil }
        let line = text.split(separator: "\n").first(where: { $0.contains(hit) }).map(String.init) ?? hit
        return String(line.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80))
    }
}
