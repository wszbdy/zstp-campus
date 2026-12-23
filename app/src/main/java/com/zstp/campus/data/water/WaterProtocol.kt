package com.zstp.campus.data.water

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

/**
 * Wire protocol for the Changgong (常工电子) Bluetooth water controller, service 0xf1f0.
 *
 * Ported from waterctl v2.x (MIT License, Copyright (c) 2021-2024 celesWuff, Deputy):
 * https://github.com/celesWuff/waterctl
 *
 * The key-derivation function `makeUnlockKey` is a direct port of the white-box table in
 * deputy.wat; `WaterProtocolTest` checks it against the upstream test vectors.
 */
object WaterProtocol {
    const val START_EPILOGUE_DELAY_MS = 500L
    const val RESPONSE_TIMEOUT_MS = 15_000L
    const val STARTUP_TIMEOUT_MS = 15_000L

    val START_PROLOGUE = byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0x09, 0xB0.toByte(), 0x01, 0x01, 0x00, 0x00)
    val END_PROLOGUE = byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0x09, 0xB3.toByte(), 0x00, 0x00)
    val END_EPILOGUE = byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0x09, 0xB4.toByte(), 0x00, 0x00)
    val BA_ACK = byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0x09, 0xBA.toByte(), 0x00, 0x00)
    val OFFLINE_BOMB_FIX = byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0x09, 0xBC.toByte(), 0x00, 0x00)

    /** CRC-16/ChangGong (init 0x1017, poly 0xA001 reflected). */
    fun crc16changgong(text: String): Int {
        var crc = 0x1017
        for (ch in text) {
            crc = crc xor ch.code
            repeat(8) {
                crc = if (crc and 1 == 1) (crc ushr 1) xor 0xA001 else crc ushr 1
            }
        }
        return crc and 0xFFFF
    }

    /** CRC-16/CGAEAF (init 0x6a1f, reflected poly 0xA001, xorout 0x75), truncated to 8 bits. */
    fun crc16cgaeaf(bytes: ByteArray): Int {
        var crc = 0x6A1F
        for (b in bytes) {
            crc = crc xor (b.toInt() and 0xFF)
            repeat(8) {
                crc = if (crc and 1 == 1) (crc ushr 1) xor 0xA001 else crc ushr 1
            }
        }
        return (crc xor 0x75) and 0xFF
    }

    /** 42 => 0x42: decimal digits written as BCD-style hex bytes. */
    fun decAsHex(n: Int): Int = if (n <= 0) 0 else (n % 10) or (decAsHex(n / 10) shl 4)

    fun makeStartEpilogue(
        deviceName: String,
        keyAuth: Boolean = false,
        now: LocalDateTime = LocalDateTime.now(ZoneId.of("Asia/Shanghai")),
        randomId: Int = Random.nextInt(1, 10000),
    ): ByteArray {
        val checksum = crc16changgong(deviceName.takeLast(5))
        val magic = if (keyAuth) 0x0B else 0xFF
        val riHi = decAsHex((randomId shr 8) and 0xFF)
        val riLo = decAsHex(randomId and 0xFF)
        val dt = intArrayOf(
            now.year % 100, now.monthValue, now.dayOfMonth,
            now.hour, now.minute, now.second,
        ).map(::decAsHex)
        val out = IntArray(20)
        out[0] = 0xFE
        out[1] = 0xFE
        out[2] = 0x09
        out[3] = 0xB2
        out[4] = 0x01
        out[5] = checksum and 0xFF
        out[6] = (checksum shr 8) and 0xFF
        out[7] = magic
        out[8] = 0x00
        out[9] = riHi
        out[10] = riLo
        for (i in 0..5) out[11 + i] = dt[i]
        out[17] = 0x0F
        out[18] = 0x27
        out[19] = 0x00
        return ByteArray(out.size) { out[it].toByte() }
    }

    /** Builds the AF unlock response for an AE unlock request from the water controller. */
    fun makeUnlockResponse(unlockRequest: ByteArray, deviceName: String): ByteArray {
        val unknownByte = unlockRequest[5].toInt() and 0xFF
        val n0 = unlockRequest[6].toInt() and 0xFF
        val n1 = unlockRequest[7].toInt() and 0xFF
        val mac0 = unlockRequest[8].toInt() and 0xFF
        val mac1 = unlockRequest[9].toInt() and 0xFF

        val nonce = (n0 shl 8) or n1
        val newNonce = if (nonce == 0xFFFF) {
            byteArrayOf(0x01, 0x00)
        } else {
            val next = nonce + 1
            byteArrayOf(((next shr 8) and 0xFF).toByte(), (next and 0xFF).toByte())
        }

        val rawKey = makeUnlockKey(byteArrayOf(n0.toByte(), n1.toByte(), mac0.toByte(), mac1.toByte()))
        val suffix = deviceName.takeLast(4)
        val mask = IntArray(4) { i -> (suffix.getOrNull(i)?.code ?: 0) - 0x30 }
        val key = ByteArray(4) { i -> ((rawKey[i].toInt() and 0xFF) xor mask[i]).toByte() }

        val checksumInput = ByteArray(15)
        checksumInput[0] = unknownByte.toByte()
        checksumInput[1] = newNonce[0]
        checksumInput[2] = newNonce[1]
        checksumInput[3] = key[0]
        checksumInput[4] = key[1]
        checksumInput[5] = key[2]
        checksumInput[6] = key[3]
        checksumInput[7] = 0xFE.toByte()
        checksumInput[8] = 0x87.toByte()
        // bytes 9..14 stay zero
        val checksum = crc16cgaeaf(checksumInput)
        return byteArrayOf(
            0xFE.toByte(), 0xFE.toByte(), 0x09, 0xAF.toByte(), checksum.toByte(),
        ) + checksumInput
    }

    /** Port of deputy.wat `makeKey(a, b, c, d)` -> 4 key bytes in output order. */
    internal fun makeUnlockKey(input: ByteArray): ByteArray {
        require(input.size == 4) { "unlock key input must be 4 bytes" }
        val mem = deputyTable.copyOf(2100)
        var a = input[0].toInt() and 0xFF
        val b = input[1].toInt() and 0xFF
        var c = input[2].toInt() and 0xFF
        var d = input[3].toInt() and 0xFF

        if (b == 255 && (a and 1) == 1) a += 2
        if (a == 257) a = 0

        var iA = d and 7
        val md = d and 0xF8
        if (md and (1 shl 3) != 0) iA = iA xor 4
        if (md and (1 shl 4) != 0) iA = iA xor 4
        if (md and (1 shl 5) != 0) iA = iA xor 4
        if (md and (1 shl 6) != 0) iA = iA xor 4
        if (md and (1 shl 7) != 0) iA = iA xor 4
        iA = iA xor (mem[b].toInt() and 0xFF)
        if (a and 1 != 0) iA = iA xor 1
        if (a and 2 != 0) iA = iA xor 1
        if (a and 4 != 0) iA = iA xor 2
        if (a and 8 != 0) iA = iA xor 7
        if (a and 16 != 0) iA = iA xor 1
        if (a and 32 != 0) iA = iA xor 1
        if (a and 64 != 0) iA = iA xor 1
        if (a and 128 != 0) iA = iA xor 1

        var iC = c and 7
        val mc = c and 0xF8
        if (mc and (1 shl 3) != 0) iC = iC xor 4
        if (mc and (1 shl 4) != 0) iC = iC xor 4
        if (mc and (1 shl 5) != 0) iC = iC xor 4
        if (mc and (1 shl 6) != 0) iC = iC xor 4
        if (mc and (1 shl 7) != 0) iC = iC xor 4
        iC = iC xor (mem[768 + (b and 15)].toInt() and 0xFF)

        d = (mem[256 + b].toInt() and 0xFF) xor d
        d = (mem[512 + a].toInt() and 0xFF) xor d
        val iB = mem[1296 + d].toInt() and 0xFF
        c = (mem[784 + b].toInt() and 0xFF) xor c
        c = (mem[1040 + a].toInt() and 0xFF) xor c
        val iD = mem[1552 + c].toInt() and 0xFF

        // deputy.wat stores the four output bytes at mem[2096..2099] (big-endian result word);
        // makeUnlockKey reads them back as [mem[2099], mem[2098], mem[2097], mem[2096]].
        return byteArrayOf(
            mem[1938 + iA],
            mem[1808 + iB],
            mem[2082 + iC],
            mem[1952 + iD],
        )
    }

    /**
     * Normalizes raw RXD bytes (which may lose 1-2 leading 0xFD bytes due to a firmware bug)
     * and maps the frame type to the next protocol action.
     */
    fun interpretRxd(raw: ByteArray): WaterRxdAction {
        // Firmware sometimes leaks an AT command "AT+..." on RXD; not a protocol frame.
        if (raw.size >= 3 && raw[0] == 0x41.toByte() && raw[1] == 0x54.toByte() && raw[2] == 0x2B.toByte()) {
            return WaterRxdAction.Ignore
        }
        if (raw.isEmpty() || (raw[0] != 0xFD.toByte() && raw[0] != 0x09.toByte())) {
            return WaterRxdAction.Unknown
        }
        var payload = raw
        if (payload.size > 1 && payload[1] == 0x09.toByte()) {
            payload = byteArrayOf(0xFD.toByte()) + payload
        }
        if (payload[0] == 0x09.toByte()) {
            payload = byteArrayOf(0xFD.toByte(), 0xFD.toByte()) + payload
        }
        if (payload.size < 4) return WaterRxdAction.Ignore
        return when (payload[3].toInt() and 0xFF) {
            0xB0, 0xB1 -> WaterRxdAction.SendStartEpilogueOld
            0xAE -> WaterRxdAction.SendUnlockResponse(payload)
            0xAF -> when (payload.getOrNull(5)?.toInt()?.and(0xFF)) {
                0x55 -> WaterRxdAction.SendStartEpilogueNew
                0x01, 0x02, 0x04 -> WaterRxdAction.KeyAuthFailed
                else -> WaterRxdAction.SendStartEpilogueNewAndUnknown
            }
            0xB2 -> WaterRxdAction.Started
            0xB3 -> WaterRxdAction.EndAndDisconnect
            0xAA, 0xB5, 0xB8 -> WaterRxdAction.Ignore
            0xBA -> WaterRxdAction.SendBaAck
            0xBC -> WaterRxdAction.SendOfflineBombFix
            0xC8 -> WaterRxdAction.Refused
            else -> WaterRxdAction.Unknown
        }
    }

    /**
     * Table of deputy.wat's data segment (2096 bytes, hex). MIT-licensed waterctl data;
     * used only inside [makeUnlockKey].
     */
    private val deputyTable: ByteArray by lazy {
        require(DEPUTY_TABLE_HEX.length == 4192)
        ByteArray(2096) { i ->
            DEPUTY_TABLE_HEX.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private const val DEPUTY_TABLE_HEX =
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

sealed interface WaterRxdAction {
    data object Ignore : WaterRxdAction
    data object SendStartEpilogueOld : WaterRxdAction
    data class SendUnlockResponse(val payload: ByteArray) : WaterRxdAction
    data object SendStartEpilogueNew : WaterRxdAction
    data object KeyAuthFailed : WaterRxdAction
    data object SendStartEpilogueNewAndUnknown : WaterRxdAction
    data object Started : WaterRxdAction
    data object EndAndDisconnect : WaterRxdAction
    data object SendBaAck : WaterRxdAction
    data object SendOfflineBombFix : WaterRxdAction
    data object Refused : WaterRxdAction
    data object Unknown : WaterRxdAction
}
