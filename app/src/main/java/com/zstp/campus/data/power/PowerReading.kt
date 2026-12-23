package com.zstp.campus.data.power

/** One electricity reading parsed from the school's 电费 page (常工 H5). */
data class PowerReading(
    val kwh: Double,
    val room: String?,
    val rawMatch: String,
)

private val balanceRegex = Regex("剩余电量\\s*[：:]\\s*([0-9]+(?:\\.[0-9]+)?)")
private val roomRegex = Regex("(\\d+栋\\s*[A-Za-z0-9\\-]+)")

/**
 * Extracts "剩余电量：102.97度" and an optional room label such as "6栋 6-101"
 * from the visible text of https://ecarduser.zstp.edu.cn/powerfee/index.
 */
fun parsePowerReading(text: String): PowerReading? {
    if (text.isBlank()) return null
    val match = balanceRegex.find(text) ?: return null
    val kwh = match.groupValues.getOrNull(1)?.toDoubleOrNull() ?: return null
    val room = roomRegex.find(text)?.groupValues?.getOrNull(1)
        ?.replace(Regex("\\s+"), " ")
        ?.trim()
    return PowerReading(kwh = kwh, room = room, rawMatch = match.value)
}
