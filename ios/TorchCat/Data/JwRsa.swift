import Foundation
import Security

enum JwRsaError: Error {
    case invalidKey
    case encryptFailed
}

/// RSA/PKCS1v1.5 password encryption for Zhengfang login (modulus + exponent base64).
enum JwRsa {
    static func encryptPassword(_ password: String, modulusBase64: String, exponentBase64: String) throws -> String {
        guard let modulusData = Data(base64Encoded: modulusBase64.trimmingCharacters(in: .whitespacesAndNewlines)),
              let exponentData = Data(base64Encoded: exponentBase64.trimmingCharacters(in: .whitespacesAndNewlines))
        else { throw JwRsaError.invalidKey }

        let modulus = trimLeadingZeros(modulusData)
        let exponent = trimLeadingZeros(exponentData)
        let der = derSequence(derInteger(modulus) + derInteger(exponent))
        let attributes: [CFString: Any] = [
            kSecAttrKeyType: kSecAttrKeyTypeRSA,
            kSecAttrKeyClass: kSecAttrKeyClassPublic,
        ]
        var keyError: Unmanaged<CFError>?
        guard let key = SecKeyCreateWithData(der as CFData, attributes as CFDictionary, &keyError) else {
            throw JwRsaError.invalidKey
        }
        guard let plain = password.data(using: .utf8) else { throw JwRsaError.encryptFailed }
        var encError: Unmanaged<CFError>?
        guard let encrypted = SecKeyCreateEncryptedData(key, .rsaEncryptionPKCS1, plain as CFData, &encError) else {
            throw JwRsaError.encryptFailed
        }
        return (encrypted as Data).base64EncodedString()
    }

    private static func trimLeadingZeros(_ data: Data) -> Data {
        var bytes = [UInt8](data)
        while bytes.count > 1 && bytes.first == 0 { bytes.removeFirst() }
        return Data(bytes)
    }

    private static func derLength(_ length: Int) -> Data {
        if length < 0x80 { return Data([UInt8(length)]) }
        if length < 0x100 { return Data([0x81, UInt8(length)]) }
        return Data([0x82, UInt8((length >> 8) & 0xFF), UInt8(length & 0xFF)])
    }

    private static func derInteger(_ raw: Data) -> Data {
        var bytes = [UInt8](raw)
        if bytes.isEmpty { bytes = [0] }
        if bytes[0] & 0x80 != 0 { bytes.insert(0x00, at: 0) }
        return Data([0x02]) + derLength(bytes.count) + Data(bytes)
    }

    private static func derSequence(_ content: Data) -> Data {
        Data([0x30]) + derLength(content.count) + content
    }
}
