import Foundation
import Security

/// Keychain-backed storage for the Zhengfang account + password so an expired session can
/// silently log in again before importing the timetable.
final class JwCredentials {
    private let service = "com.zstp.campus.jw"
    private let usernameAccount = "username"
    private let passwordAccount = "password"

    func save(username: String, password: String) {
        saveItem(account: usernameAccount, value: username)
        saveItem(account: passwordAccount, value: password)
    }

    func load() -> (username: String, password: String)? {
        guard let username = readItem(account: usernameAccount), !username.isEmpty,
              let password = readItem(account: passwordAccount), !password.isEmpty
        else { return nil }
        return (username, password)
    }

    func clear() {
        deleteItem(account: usernameAccount)
        deleteItem(account: passwordAccount)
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
