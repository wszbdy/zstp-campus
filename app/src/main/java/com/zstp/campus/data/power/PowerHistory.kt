package com.zstp.campus.data.power

/** Daily last-known electricity balance. */
data class PowerPoint(val epochDay: Long, val kwh: Double)

data class PowerHistorySummary(
    val averageDaily: Double?,
    val daysLeft: Double?,
    val recordedDays: Int,
    val low: Boolean,
)

const val LOW_BALANCE_KWH = 10.0

/** Adds/replaces today's point, keeps the last [maxPoints] days sorted ascending. */
fun addPowerPoint(
    points: List<PowerPoint>,
    epochDay: Long,
    kwh: Double,
    maxPoints: Int = 60,
): List<PowerPoint> {
    val byDay = points.associateBy { it.epochDay }.toMutableMap()
    byDay[epochDay] = PowerPoint(epochDay, kwh)
    return byDay.values.sortedBy { it.epochDay }.takeLast(maxPoints)
}

/**
 * Average daily consumption: only drops between consecutive days count as usage,
 * so a recharge (balance going up) is ignored instead of being treated as negative usage.
 */
fun averageDailyUsage(points: List<PowerPoint>): Double? {
    if (points.size < 2) return null
    val sorted = points.sortedBy { it.epochDay }
    var totalDrop = 0.0
    var totalDays = 0L
    for (i in 1 until sorted.size) {
        val prev = sorted[i - 1]
        val cur = sorted[i]
        val days = cur.epochDay - prev.epochDay
        if (days <= 0) continue
        val drop = prev.kwh - cur.kwh
        if (drop > 0.01) {
            totalDrop += drop
            totalDays += days
        }
    }
    return if (totalDays > 0) totalDrop / totalDays else null
}

fun estimateDaysLeft(kwh: Double, averageDaily: Double?): Double? =
    if (averageDaily != null && averageDaily > 0.05) kwh / averageDaily else null

fun isLowBalance(kwh: Double, threshold: Double = LOW_BALANCE_KWH): Boolean = kwh < threshold

fun summarizePowerHistory(points: List<PowerPoint>, currentKwh: Double): PowerHistorySummary {
    val avg = averageDailyUsage(points)
    return PowerHistorySummary(
        averageDaily = avg,
        daysLeft = estimateDaysLeft(currentKwh, avg),
        recordedDays = points.size,
        low = isLowBalance(currentKwh),
    )
}
