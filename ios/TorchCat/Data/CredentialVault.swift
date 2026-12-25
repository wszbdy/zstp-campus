import Foundation
import Security

enum CredentialDomain: String, Equatable {
    case jw
    case power
}

/// Keychain-backed credential vault with separate domains for Zhengfang (jw) and SSO (power).
final class CredentialVault {
    private let service = "com.zstp.campus.auth"

    func save(domain: CredentialDomain, username: String, password: String) {
        saveItem(account: "\(domain.rawValue)_username", value: username)
        saveItem(account: "\(domain.rawValue)_password", value: password)
    }

    func load(domain: CredentialDomain) -> (username: String, password: String)? {
        guard let username = readItem(account: "\(domain.rawValue)_username"), !username.isEmpty,
              let password = readItem(account: "\(domain.rawValue)_password"), !password.isEmpty
        else { return nil }
        return (username, password)
    }

    func username(domain: CredentialDomain) -> String? {
        readItem(account: "\(domain.rawValue)_username")
    }

    func clear(domain: CredentialDomain) {
        deleteItem(account: "\(domain.rawValue)_username")
        deleteItem(account: "\(domain.rawValue)_password")
    }

    private func baseQuery(account: String) -> [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
    }

    private func saveItem(account: String, value: String) {
        let query = baseQuery(account: account)
        SecItemDelete(query as CFDictionary)
        var attributes = query
        attributes[kSecValueData as String] = Data(value.utf8)
        attributes[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(attributes as CFDictionary, nil)
    }

    private func readItem(account: String) -> String? {
        var query = baseQuery(account: account)
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: AnyObject?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        guard status == errSecSuccess, let data = result as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    private func deleteItem(account: String) {
        SecItemDelete(baseQuery(account: account) as CFDictionary)
    }
}

/// 60s debounce gate for ON_START / scenePhase session probes.
struct SessionCheckGate {
    let intervalMs: Double

    init(intervalMs: Double = 60_000) {
        self.intervalMs = intervalMs
    }

    func shouldCheck(nowMs: Double, lastCompletedAt: Double, inProgress: Bool) -> Bool {
        if inProgress { return false }
        if lastCompletedAt <= 0 { return true }
        return nowMs - lastCompletedAt >= intervalMs
    }
}
