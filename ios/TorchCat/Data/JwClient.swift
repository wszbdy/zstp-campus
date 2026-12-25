import Foundation

enum SessionCheckResult {
    case valid
    case invalid
    case error(String)
}

/// HTTP client for the school's Zhengfang jwglxt (http://119.145.248.32:84/jwglxt).
final class JwClient {
    static let base = "http://119.145.248.32:84/jwglxt"
    private let session: URLSession
    private let userAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"

    init() {
        let config = URLSessionConfiguration.default
        config.httpCookieStorage = HTTPCookieStorage.shared
        config.httpShouldSetCookies = true
        config.httpCookieAcceptPolicy = .always
        config.timeoutIntervalForRequest = 25
        config.timeoutIntervalForResource = 40
        session = URLSession(configuration: config)
    }

    var hasSession: Bool {
        let cookies = HTTPCookieStorage.shared.cookies ?? []
        return cookies.contains { $0.domain.contains("119.145.248.32") }
    }

    func clearCookies() {
        for cookie in HTTPCookieStorage.shared.cookies ?? [] where cookie.domain.contains("119.145.248.32") {
            HTTPCookieStorage.shared.deleteCookie(cookie)
        }
    }

    private var nowMs: String { String(Int(Date().timeIntervalSince1970 * 1000)) }

    private func makeRequest(
        url: String,
        method: String = "GET",
        form: [String: String]? = nil,
        referer: String? = nil,
        xhr: Bool = false
    ) -> URLRequest? {
        guard let u = URL(string: url) else { return nil }
        var request = URLRequest(url: u)
        request.httpMethod = method
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue("zh-CN,zh;q=0.9", forHTTPHeaderField: "Accept-Language")
        if let referer { request.setValue(referer, forHTTPHeaderField: "Referer") }
        if xhr { request.setValue("XMLHttpRequest", forHTTPHeaderField: "X-Requested-With") }
        if let form {
            request.setValue("application/x-www-form-urlencoded; charset=UTF-8", forHTTPHeaderField: "Content-Type")
            request.httpBody = Self.formBody(form).data(using: .utf8)
        }
        return request
    }

    private func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw URLError(.badServerResponse) }
        return (data, http)
    }

    func login(username: String, password: String, captcha: String?) async -> LoginOutcome {
        do {
            let loginUrl = "\(Self.base)/xtgl/login_slogin.html"
            guard let pageRequest = makeRequest(url: loginUrl) else { return .error("登录地址无效") }
            let (pageData, pageResponse) = try await send(pageRequest)
            guard (200..<400).contains(pageResponse.statusCode) else {
                return .error("教务系统无法访问：HTTP \(pageResponse.statusCode)")
            }
            let page = String(data: pageData, encoding: .utf8) ?? ""
            guard let csrf = Self.extractCsrf(page) else {
                return .error("未找到 csrftoken，教务登录页可能已改版")
            }

            let pubUrl = "\(Self.base)/xtgl/login_getPublicKey.html?time=\(nowMs)"
            guard let pubRequest = makeRequest(url: pubUrl, referer: loginUrl) else {
                return .error("获取加密公钥失败")
            }
            let (pubData, _) = try await send(pubRequest)
            guard let pubAny = try? JSONSerialization.jsonObject(with: pubData),
                  let pubObj = pubAny as? [String: Any]
            else { return .error("获取加密公钥失败") }
            let modulus = pubObj["modulus"] as? String ?? ""
            let exponent = pubObj["exponent"] as? String ?? ""
            if modulus.isEmpty || exponent.isEmpty { return .error("获取加密公钥失败") }

            let encrypted: String
            do {
                encrypted = try JwRsa.encryptPassword(password, modulusBase64: modulus, exponentBase64: exponent)
            } catch {
                return .error("密码加密失败")
            }

            var form = ["csrftoken": csrf, "yhm": username, "mm": encrypted]
            if let captcha, !captcha.trimmingCharacters(in: .whitespaces).isEmpty {
                form["yzm"] = captcha.trimmingCharacters(in: .whitespaces)
            }
            guard let loginRequest = makeRequest(url: loginUrl, method: "POST", form: form, referer: loginUrl) else {
                return .error("登录请求失败")
            }
            let (bodyData, http) = try await send(loginRequest)
            let body = String(data: bodyData, encoding: .utf8) ?? ""
            if !(200..<400).contains(http.statusCode) {
                return .error("登录请求失败：HTTP \(http.statusCode)")
            }
            let tips = Self.extractTips(body)
            let captchaRequired = body.contains("id=\"yzm\"") || body.contains("name=\"yzm\"")
                || (tips?.contains("验证码") ?? false)
            if captchaRequired {
                let image = await fetchCaptchaBytes(loginUrl: loginUrl)
                return .needCaptcha(image, tips ?? "请输入验证码")
            }
            if let tips, !tips.isEmpty { return .error(tips) }
            let finalUrl = http.url?.absoluteString ?? loginUrl
            if Self.looksLikeLoginPage(body) || finalUrl.contains("login_slogin") {
                return .error("登录失败，请检查学号或密码")
            }
            return .success
        } catch {
            let message = error.localizedDescription
            return .error(message.isEmpty ? "网络异常，请稍后重试" : message)
        }
    }

    private func fetchCaptchaBytes(loginUrl: String) async -> Data {
        guard let request = makeRequest(url: "\(Self.base)/kaptcha?time=\(nowMs)", referer: loginUrl) else {
            return Data()
        }
        let result = try? await send(request)
        return result?.0 ?? Data()
    }

    func fetchScheduleRaw(_ term: JwTerm) async -> JwResult<String> {
        await postApi(
            url: "\(Self.base)/kbcx/xskbcx_cxXsKb.html?gnmkdm=N2151",
            form: ["xnm": term.xnm, "xqm": term.xqm],
            referer: "\(Self.base)/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151"
        )
    }

    func fetchGradesRaw(_ term: JwTerm) async -> JwResult<String> {
        await postApi(
            url: "\(Self.base)/cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005",
            form: queryForm(term),
            referer: "\(Self.base)/cjcx/cjcx_cxXsgrcj.html?gnmkdm=N305005"
        )
    }

    /// 节次作息: period number -> start/end clock times.
    func fetchPeriodTimesRaw(_ term: JwTerm) async -> JwResult<String> {
        await postApi(
            url: "\(Self.base)/kbcx/xskbcx_cxRjc.html?gnmkdm=N2151",
            form: [
                "xnm": term.xnm, "xqm": term.xqm, "kzlx": "ck",
                "xsdm": "", "kclbdm": "", "kclxdm": "",
            ],
            referer: "\(Self.base)/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151"
        )
    }

    /// 校历: week numbers with dates, used to derive the current teaching week.
    func fetchCalendarRaw(_ term: JwTerm) async -> JwResult<String> {
        await postApi(
            url: "\(Self.base)/kbcx/xskbcxZccx_cxZcByXnxq.html?gnmkdm=N2154",
            form: ["xnm": term.xnm, "xqm": term.xqm],
            referer: "\(Self.base)/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151"
        )
    }

    private func queryForm(_ term: JwTerm) -> [String: String] {
        [
            "xnm": term.xnm,
            "xqm": term.xqm,
            "_search": "false",
            "nd": nowMs,
            "queryModel.showCount": "100",
            "queryModel.currentPage": "1",
            "queryModel.sortName": "",
            "queryModel.sortOrder": "asc",
            "time": "0",
        ]
    }

    /// Lightweight probe of an authenticated Zhengfang page.
    func checkSession() async -> SessionCheckResult {
        do {
            let url = "\(Self.base)/xtgl/index_initMenu.html"
            guard let request = makeRequest(url: url, referer: "\(Self.base)/xtgl/index_slogin.html") else {
                return .error("请求地址无效")
            }
            let (data, http) = try await send(request)
            let body = String(data: data, encoding: .utf8) ?? ""
            let finalUrl = http.url?.absoluteString ?? url
            if Self.isSessionInvalid(code: http.statusCode, finalUrl: finalUrl, body: body) { return .invalid }
            if !(200..<300).contains(http.statusCode) { return .error("HTTP \(http.statusCode)") }
            return .valid
        } catch {
            return .error(error.localizedDescription)
        }
    }

    private func postApi(url: String, form: [String: String], referer: String) async -> JwResult<String> {
        guard let request = makeRequest(url: url, method: "POST", form: form, referer: referer, xhr: true) else {
            return .error("请求地址无效")
        }
        do {
            let (data, http) = try await send(request)
            let body = String(data: data, encoding: .utf8) ?? ""
            let finalUrl = http.url?.absoluteString ?? url
            if Self.isSessionInvalid(code: http.statusCode, finalUrl: finalUrl, body: body) { return .needsLogin }
            if !(200..<300).contains(http.statusCode) { return .error("教务返回 HTTP \(http.statusCode)") }
            if body.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return .error("教务返回空内容") }
            return .ok(body)
        } catch {
            return .error(error.localizedDescription)
        }
    }

    static func formBody(_ params: [String: String]) -> String {
        params.map { "\(formEncode($0.key))=\(formEncode($0.value))" }.joined(separator: "&")
    }

    static func formEncode(_ text: String) -> String {
        let allowed = CharacterSet(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._*")
        return text.addingPercentEncoding(withAllowedCharacters: allowed) ?? text
    }

    static func extractCsrf(_ html: String) -> String? {
        let patterns = [
            "id=\"csrftoken\"[^>]*value=\"([^\"]+)\"",
            "name=\"csrftoken\"[^>]*value=\"([^\"]+)\"",
            "value=\"([^\"]+)\"[^>]*id=\"csrftoken\"",
        ]
        for pattern in patterns {
            if let groups = regexGroups(pattern, html) {
                let value = groups[1].trimmingCharacters(in: .whitespacesAndNewlines)
                if !value.isEmpty { return value }
            }
        }
        return nil
    }

    static func extractTips(_ html: String) -> String? {
        guard let groups = regexGroups("id=\"tips\"[^>]*>(.*?)</", html) else { return nil }
        let stripped = groups[1].replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
        let text = stripped
            .replacingOccurrences(of: "&nbsp;", with: " ")
            .replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return text.isEmpty ? nil : text
    }

    static func isSessionInvalid(code: Int, finalUrl: String, body: String) -> Bool {
        code == 901 || finalUrl.contains("login_slogin") || looksLikeLoginPage(body)
    }

    static func isCredentialErrorMessage(_ message: String) -> Bool {
        let text = message.lowercased()
        let markers = ["密码", "用户名", "学号", "账号", "锁定", "冻结", "不存在", "验证码", "登录失败"]
        return markers.contains { text.contains($0) }
    }

    static func looksLikeLoginPage(_ body: String) -> Bool {
        let trimmed = body.drop(while: { $0.isWhitespace })
        if !trimmed.hasPrefix("<") { return false }
        let text = String(trimmed)
        return text.contains("id=\"yhm\"") || text.contains("用户登录") || text.contains("login_slogin")
    }
}
