import Foundation
import WebKit

enum PowerSessionStatus {
    case valid
    case invalid
    case error(String)
}

private final class NoRedirectDelegate: NSObject, URLSessionTaskDelegate {
    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        willPerformHTTPRedirection response: HTTPURLResponse,
        newRequest request: URLRequest,
        completionHandler: @escaping (URLRequest?) -> Void
    ) {
        completionHandler(nil)
    }
}

/// Lightweight ecardhall session probe carrying cookies from WKWebView's HTTP cookie store.
enum PowerSessionChecker {
    private static let homeURL = "https://ecardhall.zstp.edu.cn/"
    private static let userAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"

    static func check() async -> PowerSessionStatus {
        do {
            let cookies = await WKWebsiteDataStore.default().httpCookieStore.allCookies()
            let cookieHeader = cookies.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
            guard let url = URL(string: homeURL) else { return .error("无效地址") }
            var request = URLRequest(url: url)
            request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
            if !cookieHeader.isEmpty {
                request.setValue(cookieHeader, forHTTPHeaderField: "Cookie")
            }
            let config = URLSessionConfiguration.ephemeral
            config.httpShouldSetCookies = false
            config.timeoutIntervalForRequest = 15
            config.timeoutIntervalForResource = 20
            let session = URLSession(configuration: config)
            let (data, response) = try await session.data(for: request, delegate: NoRedirectDelegate())
            guard let http = response as? HTTPURLResponse else { return .error("无效响应") }
            if (300..<400).contains(http.statusCode) {
                let location = http.value(forHTTPHeaderField: "Location") ?? ""
                if location.contains("ecardhall.zstp.edu.cn") && !location.lowercased().contains("login") {
                    return .valid
                }
                return .invalid
            }
            if http.statusCode == 401 || http.statusCode == 403 { return .invalid }
            if !(200..<300).contains(http.statusCode) { return .error("HTTP \(http.statusCode)") }
            let body = String(data: data, encoding: .utf8) ?? ""
            let loginPage = body.contains("统一身份认证") || body.contains("账号登录")
                || body.contains("请输入学号") || body.contains("用户登录")
            return loginPage ? .invalid : .valid
        } catch {
            return .error(error.localizedDescription)
        }
    }
}
