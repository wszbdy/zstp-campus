import Foundation

enum WaterRxdAction: Equatable {
    case ignore
    case sendStartEpilogueOld
    case sendUnlockResponse([UInt8])
    case sendStartEpilogueNew
    case keyAuthFailed
    case sendStartEpilogueNewAndUnknown
    case started
    case endAndDisconnect
    case sendBaAck
    case sendOfflineBombFix
    case refused
    case unknown
}

/// Wire protocol for the Changgong (常工电子) Bluetooth water controller, service 0xf1f0.
/// Ported from waterctl v2.x (MIT License, Copyright (c) 2021-2024 celesWuff, Deputy).
enum WaterProtocol {
    static let startEpilogueDelay: TimeInterval = 0.5
    static let responseTimeout: TimeInterval = 15

    static let startPrologue: [UInt8] = [0xFE, 0xFE, 0x09, 0xB0, 0x01, 0x01, 0x00, 0x00]
    static let endPrologue: [UInt8] = [0xFE, 0xFE, 0x09, 0xB3, 0x00, 0x00]
    static let endEpilogue: [UInt8] = [0xFE, 0xFE, 0x09, 0xB4, 0x00, 0x00]
    static let baAck: [UInt8] = [0xFE, 0xFE, 0x09, 0xBA, 0x00, 0x00]
    static let offlineBombFix: [UInt8] = [0xFE, 0xFE, 0x09, 0xBC, 0x00, 0x00]

    /// CRC-16/ChangGong (init 0x1017, reflected poly 0xA001).
    static func crc16Changgong(_ text: String) -> Int {
        var crc = 0x1017
        for unit in text.utf16 {
            crc ^= Int(unit)
            for _ in 0..<8 {
                if crc & 1 == 1 {
                    crc = (crc >> 1) ^ 0xA001
                } else {
                    crc >>= 1
                }
            }
        }
        return crc & 0xFFFF
    }

    /// CRC-16/CGAEAF (init 0x6a1f, reflected poly 0xA001, xorout 0x75), truncated to 8 bits.
    static func crc16Cgaeaf(_ bytes: [UInt8]) -> UInt8 {
        var crc = 0x6A1F
        for byte in bytes {
            crc ^= Int(byte)
            for _ in 0..<8 {
                if crc & 1 == 1 {
                    crc = (crc >> 1) ^ 0xA001
                } else {
                    crc >>= 1
                }
            }
        }
        return UInt8((crc ^ 0x75) & 0xFF)
    }

    /// 42 => 0x42: decimal digits written as BCD-style hex bytes.
    static func decAsHex(_ n: Int) -> Int {
        n <= 0 ? 0 : (n % 10) | (decAsHex(n / 10) << 4)
    }

    static func makeStartEpilogue(
        deviceName: String,
        keyAuth: Bool = false,
        now: Date = Date(),
        randomId: Int = Int.random(in: 1...9999)
    ) -> [UInt8] {
        let checksum = crc16Changgong(String(deviceName.suffix(5)))
        let magic: UInt8 = keyAuth ? 0x0B : 0xFF
        let riHi = decAsHex((randomId >> 8) & 0xFF)
        let riLo = decAsHex(randomId & 0xFF)
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Asia/Shanghai") ?? TimeZone.current
        let comps = calendar.dateComponents([.year, .month, .day, .hour, .minute, .second], from: now)
        let dt = [
            (comps.year ?? 2000) % 100, comps.month ?? 1, comps.day ?? 1,
            comps.hour ?? 0, comps.minute ?? 0, comps.second ?? 0,
        ].map(decAsHex)
        var out: [UInt8] = [
            0xFE, 0xFE, 0x09, 0xB2, 0x01,
            UInt8(checksum & 0xFF), UInt8((checksum >> 8) & 0xFF), magic, 0x00,
            UInt8(riHi), UInt8(riLo),
        ]
        for value in dt { out.append(UInt8(value)) }
        out += [0x0F, 0x27, 0x00]
        return out
    }

    /// Builds the AF unlock response for an AE unlock request from the water controller.
    static func makeUnlockResponse(unlockRequest: [UInt8], deviceName: String) -> [UInt8] {
        guard unlockRequest.count >= 10 else { return [] }
        let unknownByte = unlockRequest[5]
        let n0 = unlockRequest[6]
        let n1 = unlockRequest[7]
        let mac0 = unlockRequest[8]
        let mac1 = unlockRequest[9]

        let nonce = (Int(n0) << 8) | Int(n1)
        let newNonce: [UInt8]
        if nonce == 0xFFFF {
            newNonce = [0x01, 0x00]
        } else {
            let next = nonce + 1
            newNonce = [UInt8((next >> 8) & 0xFF), UInt8(next & 0xFF)]
        }

        let rawKey = makeUnlockKey([n0, n1, mac0, mac1])
        let suffix = Array(deviceName.suffix(4))
        let mask: [Int] = (0..<4).map { index in
            let code = index < suffix.count ? Int(suffix[index].asciiValue ?? 0x30) : 0x30
            return code - 0x30
        }
        var key = [UInt8](repeating: 0, count: 4)
        for index in 0..<4 {
            key[index] = UInt8((Int(rawKey[index]) ^ mask[index]) & 0xFF)
        }

        var checksumInput = [UInt8](repeating: 0, count: 15)
        checksumInput[0] = unknownByte
        checksumInput[1] = newNonce[0]
        checksumInput[2] = newNonce[1]
        checksumInput[3] = key[0]
        checksumInput[4] = key[1]
        checksumInput[5] = key[2]
        checksumInput[6] = key[3]
        checksumInput[7] = 0xFE
        checksumInput[8] = 0x87
        let checksum = crc16Cgaeaf(checksumInput)
        return [0xFE, 0xFE, 0x09, 0xAF, checksum] + checksumInput
    }

    /// Port of deputy.wat `makeKey(a, b, c, d)` -> 4 key bytes in output order.
    static func makeUnlockKey(_ input: [UInt8]) -> [UInt8] {
        precondition(input.count == 4, "unlock key input must be 4 bytes")
        let mem = deputyTable + [UInt8](repeating: 0, count: 4)
        var a = Int(input[0])
        let b = Int(input[1])
        var c = Int(input[2])
        var d = Int(input[3])

        if b == 255 && (a & 1) == 1 { a += 2 }
        if a == 257 { a = 0 }

        var iA = d & 7
        let md = d & 0xF8
        if md & (1 << 3) != 0 { iA ^= 4 }
        if md & (1 << 4) != 0 { iA ^= 4 }
        if md & (1 << 5) != 0 { iA ^= 4 }
        if md & (1 << 6) != 0 { iA ^= 4 }
        if md & (1 << 7) != 0 { iA ^= 4 }
        iA ^= Int(mem[b])
        if a & 1 != 0 { iA ^= 1 }
        if a & 2 != 0 { iA ^= 1 }
        if a & 4 != 0 { iA ^= 2 }
        if a & 8 != 0 { iA ^= 7 }
        if a & 16 != 0 { iA ^= 1 }
        if a & 32 != 0 { iA ^= 1 }
        if a & 64 != 0 { iA ^= 1 }
        if a & 128 != 0 { iA ^= 1 }

        var iC = c & 7
        let mc = c & 0xF8
        if mc & (1 << 3) != 0 { iC ^= 4 }
        if mc & (1 << 4) != 0 { iC ^= 4 }
        if mc & (1 << 5) != 0 { iC ^= 4 }
        if mc & (1 << 6) != 0 { iC ^= 4 }
        if mc & (1 << 7) != 0 { iC ^= 4 }
        iC ^= Int(mem[768 + (b & 15)])

        d = Int(mem[256 + b]) ^ d
        d = Int(mem[512 + a]) ^ d
        let iB = Int(mem[1296 + d])
        c = Int(mem[784 + b]) ^ c
        c = Int(mem[1040 + a]) ^ c
        let iD = Int(mem[1552 + c])

        return [
            mem[1938 + iA],
            mem[1808 + iB],
            mem[2082 + iC],
            mem[1952 + iD],
        ]
    }

    /// Normalizes raw RXD bytes (firmware may drop 1-2 leading 0xFD bytes) and maps the frame type.
    static func interpretRxd(_ raw: [UInt8]) -> WaterRxdAction {
        if raw.count >= 3 && raw[0] == 0x41 && raw[1] == 0x54 && raw[2] == 0x2B {
            return .ignore
        }
        guard let first = raw.first, first == 0xFD || first == 0x09 else {
            return .unknown
        }
        var payload = raw
        if payload.count > 1 && payload[1] == 0x09 {
            payload.insert(0xFD, at: 0)
        }
        if payload[0] == 0x09 {
            payload.insert(contentsOf: [0xFD, 0xFD], at: 0)
        }
        if payload.count < 4 { return .ignore }
        switch payload[3] {
        case 0xB0, 0xB1:
            return .sendStartEpilogueOld
        case 0xAE:
            return .sendUnlockResponse(payload)
        case 0xAF:
            let code: UInt8 = payload.count > 5 ? payload[5] : 0
            switch code {
            case 0x55: return .sendStartEpilogueNew
            case 0x01, 0x02, 0x04: return .keyAuthFailed
            default: return .sendStartEpilogueNewAndUnknown
            }
        case 0xB2:
            return .started
        case 0xB3:
            return .endAndDisconnect
        case 0xAA, 0xB5, 0xB8:
            return .ignore
        case 0xBA:
            return .sendBaAck
        case 0xBC:
            return .sendOfflineBombFix
        case 0xC8:
            return .refused
        default:
            return .unknown
        }
    }

    private static let deputyTable: [UInt8] = {
        let hex = deputyTableHex
        var out: [UInt8] = []
        out.reserveCapacity(2096)
        var index = hex.startIndex
        while index < hex.endIndex {
            let next = hex.index(index, offsetBy: 2)
            out.append(UInt8(hex[index..<next], radix: 16) ?? 0)
            index = next
        }
        return out
    }()

    private static let deputyTableHex =
        "000405000105040001050401000405000105040100040501000405000105040001050401000405010004050001050401000405000105040001050401" +
        "000405000105040100040501000405000105040100040500010504000105040100040501000405000105040001050401000405000105040100040501" +
        "000405000105040001050401000405010004050001050401000405000105040001050401000405010004050001050400010504010004050001050401" +
        "000405010004050001050401000405000105040001050401000405000105040100040501000405000105040001050401000405010004050001050401" +
        "00040500010504000105040100040500004081c0014180c0014180c1004081c0014180c1004081c1004081c0014180c0014180c1004081c1004081c0" +
        "014180c1004081c0014180c0014180c1004081c0014180c1004081c1004081c0014180c1004081c0014180c0014180c1004081c1004081c0014180c0" +
        "014180c1004081c0014180c1004081c1004081c0014180c0014180c1004081c1004081c0014180c1004081c0014180c0014180c1004081c1004081c0" +
        "014180c0014180c1004081c0014180c1004081c1004081c0014180c1004081c0014180c0014180c1004081c0014180c1004081c1004081c0014180c0" +
        "014180c1004081c1004081c0014180c1004081c0014180c0014180c1004081c0000101000203030207060607050404050d0c0c0d0f0e0e0f0a0b0b0a" +
        "08090908191818191b1a1a1b1e1f1f1e1c1d1d1c14151514161717161312121311101011313030313332323336373736343535343c3d3d3c3e3f3f3e" +
        "3b3a3a3b39383839282929282a2b2b2a2f2e2e2f2d2c2c2d25242425272626272223232220212120616060616362626366676766646565646c6d6d6c" +
        "6e6f6f6e6b6a6a6b69686869787979787a7b7b7a7f7e7e7f7d7c7c7d7574747577767677727373727071717050515150525353525756565755545455" +
        "5d5c5c5d5f5e5e5f5a5b5b5a58595958494848494b4a4a4b4e4f4f4e4c4d4d4c44454544464747464342424341404041000101030302020606070705" +
        "050404000001c103c3c20206c6c707c50504c40ccccd0dcf0f0ececa0a0bcb09c9c80818d8d919db1b1adade1e1fdf1ddddc1cd41415d517d7d61612" +
        "d2d313d11110d030f0f131f33332f2f63637f735f5f434fc3c3dfd3ffffe3e3afafb3bf93938f8e82829e92bebea2a2eeeef2fed2d2cec24e4e525e7" +
        "2726e6e22223e321e1e02060a0a161a36362a2a66667a765a5a464ac6c6dad6fafae6e6aaaab6ba96968a8b87879b97bbbba7a7ebebf7fbd7d7cbc74" +
        "b4b575b77776b6b27273b371b1b070905051915393925256969757955554945c9c9d5d9f5f5e9e9a5a5b9b59999858488889498b4b4a8a8e4e4f8f4d" +
        "8d8c4c8444458547878646428283438141408050009060f0c050a030c050a030009060f0c050a030009060f0009060f0c050a030c050a030009060f0" +
        "009060f0c050a030009060f0c050a030c050a030009060f0c050a030009060f0009060f0c050a030009060f0c050a030c050a030009060f0009060f0" +
        "c050a030c050a030009060f0c050a030009060f0009060f0c050a030c050a030009060f0009060f0c050a030009060f0c050a030c050a030009060f0" +
        "009060f0c050a030c050a030009060f0c050a030009060f0009060f0c050a030009060f0c050a030c050a030009060f0c050a030009060f0009060f0" +
        "c050a030c050a030009060f0009060f0c050a030009060f0c050a030c050a030009060f0000102030405060708090a0b0c0d0e0f1011121311141115" +
        "161718191a1b1c1d131e1f2021220f23182124102325261f222728292a2b2c2d25200f0c132e2f2a3017313233343536373803393a0d243927222506" +
        "3b3c3d3e3f050f404142433a4445462f1e052b471348494a4b1f1b3e4c4d200e4c4e4f505152311e49532254185556105758595a42240d5b335c5d14" +
        "205e435f1d56550b3a60614162393763640406650866676811206917611b1e6a31166b366c07386d6e3c526f26417027715a34447273014c0a6a161c" +
        "7419162b514e75125c3d155d0222534f116976290959771b7844797a7b050f7c2b017d2c5506057e0c7f800f001a8103311e3c780001020300040506" +
        "0708090a0b0c0d0e030f101112131415161718191a1b1c1d161e1f20212223242526142728292a2b2c1c2d22270c2e2f303132333435363313340237" +
        "38393a3b3c1a143d043e3f4041421e4344450d4647484948244a484b1f4c1b4d4b014e454d131c4e351f27244f2850243713351b5152264f53541d1c" +
        "2646445542465639333f57582b09595a535b5c48312d1c3e5d47175e4a5f322f52603f266113146263642b651e66673a6518270c0468434013696a37" +
        "6b141a6c495d5e0a6d02011059676e6f4b706c457106007211737403386c7041750f763556271e730d5c35487778793b7a1a3d7b1d7c114c7d2e187e" +
        "7f053c800781460c75375221f6d548d8a0b9bccc923954f3f93ee257a35bc655d1973266c564c03465c951bd61d71245726aac5920ca5f30c16367cd" +
        "5835235c5ad4f25da714f5603846c4a6684027a21ca9d3413191f8d0040cc7892456d2421843f00aa4191b36b7cf226dd9f71649153da162533a13a8" +
        "f4c8baeb1e446f10c30fa550d66900f177e9cff2a2d5b746c0592043454c4553d46139f2215a5c233558cd676355c1a6c44638f3d560f514a75d48d7" +
        "5145663441d3a91c57a259c0302740682489c70c04d0f83154659192ccbcb9a0d8f652377564c53297d1c65b3ea3e2f912bdc9ac5fca206a721ea1eb" +
        "baf0c86f3d19a44469d650a50fc31043e977f100560a1842d26d22cfb7361b154916f7d9f4a8133a536231ebf3d7ba376592575546463c33"
}
