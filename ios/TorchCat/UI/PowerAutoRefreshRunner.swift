import Foundation
import WebKit

enum PowerAutoRefreshResult {
    case success
    case needManualVerification
    case badCredential(String)
    case error(String)
}

/// One-channel headless refresh: a single temporary WKWebView opens ecardhall, either reads the
/// balance directly (cookie still valid), or fills the unified-auth form once, then clicks
/// 「电费充值」 and reads "剩余电量：xx度" in the same WebView.
///
/// Never shown; 20s timeout; released afterwards. Aborts on captcha/slider/SMS/2FA.
/// Read-only: it never taps recharge/pay buttons.
@MainActor
enum PowerAutoRefreshRunner {
    private static let pollNs: UInt64 = 900_000_000
    private static let firstPollNs: UInt64 = 1_200_000_000
    private static let timeoutSeconds: TimeInterval = 20
    private static let maxClickAttempts = 3
    private static let clickRetryGap: TimeInterval = 2.5

    /// True when the WebView cookie store has any cookie usable for the campus portal.
    static func hasCampusCookie() async -> Bool {
        let cookies = await WKWebsiteDataStore.default().httpCookieStore.allCookies()
        return cookies.contains { PowerWebJs.isSchoolCookieDomain($0.domain) }
    }

    static func run(
        credentials: (username: String, password: String)?,
        onReading: @escaping @MainActor (PowerReading) -> Void
    ) async -> PowerAutoRefreshResult {
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .default()
        let webView = WKWebView(frame: CGRect(x: 0, y: 0, width: 390, height: 844), configuration: config)
        defer {
            webView.stopLoading()
            webView.navigationDelegate = nil
        }
        guard let start = URL(string: PowerWebJs.homeURL) else {
            return .error("电费地址无效")
        }
        webView.load(URLRequest(url: start))

        let started = Date()
        var submitted = false
        var clickAttempts = 0
        var lastClickAt = Date.distantPast

        try? await Task.sleep(nanoseconds: firstPollNs)
        while Date().timeIntervalSince(started) <= timeoutSeconds {
            if Task.isCancelled { return .error("已取消") }
            let raw = await evaluate(PowerWebJs.pollJS, on: webView)
            if let json = PowerWebJs.parsePollPayload(raw) {
                let href = json["href"] as? String ?? ""
                let text = json["text"] as? String ?? ""
                let allowedHost = PowerWebJs.isAllowedSchoolHost(href)

                if let reading = parsePowerReading(text) {
                    _ = await WKWebsiteDataStore.default().httpCookieStore.allCookies()
                    onReading(reading)
                    return .success
                }
                if let line = badCredentialLine(text) {
                    return .badCredential(line)
                }

                let hasUser = json["hasUser"] as? Bool ?? false
                let hasPass = json["hasPass"] as? Bool ?? false
                let verify = json["verify"] as? Bool ?? false
                let loginHint = text.contains("统一身份认证") || text.contains("账号登录")
                    || text.contains("请输入学号") || text.contains("用户登录")
                let hasLoginFields = hasUser && hasPass

                if verify && (hasLoginFields || loginHint) {
                    return .needManualVerification
                }

                if hasLoginFields {
                    if !allowedHost {
                        return .error("登录页地址异常")
                    }
                    guard let credentials else {
                        return .error("电费登录已失效，请手动查询")
                    }
                    if !submitted {
                        submitted = true
                        let fillRaw = await evaluate(
                            PowerWebJs.fillJs(username: credentials.username, password: credentials.password),
                            on: webView
                        )
                        if !((fillRaw as? String) ?? "").contains("submitted") {
                            submitted = false
                        }
                    }
                } else if allowedHost && text.contains("电费充值") {
                    let now = Date()
                    if clickAttempts < maxClickAttempts, now.timeIntervalSince(lastClickAt) >= clickRetryGap {
                        clickAttempts += 1
                        lastClickAt = now
                        _ = await evaluate(PowerWebJs.clickPowerJS, on: webView)
                    }
                }
            }
            if Task.isCancelled { return .error("已取消") }
            try? await Task.sleep(nanoseconds: pollNs)
        }
        return .error("电量自动刷新超时")
    }

    private static func evaluate(_ js: String, on webView: WKWebView) async -> Any? {
        await withCheckedContinuation { continuation in
            webView.evaluateJavaScript(js) { value, _ in
                continuation.resume(returning: value)
            }
        }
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
