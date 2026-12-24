import XCTest
import Security
@testable import TorchCat

final class JwRsaTests: XCTestCase {
    func testEncryptsAndDecryptsPassword() throws {
        let keyAttributes: [CFString: Any] = [
            kSecAttrKeyType: kSecAttrKeyTypeRSA,
            kSecAttrKeySizeInBits: 1024,
        ]
        var error: Unmanaged<CFError>?
        guard let privateKey = SecKeyCreateRandomKey(keyAttributes as CFDictionary, &error) else {
            XCTFail("cannot generate RSA key")
            return
        }
        guard let publicKey = SecKeyCopyPublicKey(privateKey),
              let publicDer = SecKeyCopyExternalRepresentation(publicKey, &error) as Data?
        else {
            XCTFail("no public key")
            return
        }
        let (modulus, exponent) = parseRSAPublicKeyDer(publicDer)
        let encrypted = try JwRsa.encryptPassword(
            "s3cret!",
            modulusBase64: modulus.base64EncodedString(),
            exponentBase64: exponent.base64EncodedString()
        )
        XCTAssertFalse(encrypted.contains("s3cret!"))

        guard let cipherData = Data(base64Encoded: encrypted),
              let decrypted = SecKeyCreateDecryptedData(
                  privateKey,
                  .rsaEncryptionPKCS1,
                  cipherData as CFData,
                  &error
              ) as Data?
        else {
            XCTFail("decrypt failed")
            return
        }
        XCTAssertEqual(String(data: decrypted, encoding: .utf8), "s3cret!")
    }

    private func parseRSAPublicKeyDer(_ der: Data) -> (Data, Data) {
        let bytes = [UInt8](der)
        var index = 0
        func readLength() -> Int {
            let first = Int(bytes[index])
            index += 1
            if first < 0x80 { return first }
            let count = first & 0x7F
            var length = 0
            for _ in 0..<count {
                length = (length << 8) | Int(bytes[index])
                index += 1
            }
            return length
        }
        XCTAssertEqual(bytes[index], 0x30)
        index += 1
        _ = readLength()
        XCTAssertEqual(bytes[index], 0x02)
        index += 1
        let modulusLength = readLength()
        let modulus = Data(bytes[index..<(index + modulusLength)])
        index += modulusLength
        XCTAssertEqual(bytes[index], 0x02)
        index += 1
        let exponentLength = readLength()
        let exponent = Data(bytes[index..<(index + exponentLength)])
        return (modulus, exponent)
    }
}
