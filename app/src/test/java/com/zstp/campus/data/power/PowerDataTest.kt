package com.zstp.campus.data.power

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerDataTest {
    @Test
    fun parsesBalanceAndRoomFromPageText() {
        val text = """
            常工
            自己充值    代人充值
            房间号：
            6栋 6-101
            剩余电量：102.97度
            已绑定该房间 解绑
        """.trimIndent()
        val reading = parsePowerReading(text)
        assertNotNull(reading)
        assertEquals(102.97, reading!!.kwh, 1e-6)
        assertEquals("6栋 6-101", reading.room)

        assertEquals(5.5, parsePowerReading("剩余电量: 5.5 度")!!.kwh, 1e-6)
        assertNull(parsePowerReading("这里没有电量"))
        assertNull(parsePowerReading(""))
    }

    @Test
    fun keepsOnePointPerDay() {
        var points = emptyList<PowerPoint>()
        points = addPowerPoint(points, 100L, 50.0)
        points = addPowerPoint(points, 100L, 48.0)
        points = addPowerPoint(points, 101L, 47.0)
        assertEquals(2, points.size)
        assertEquals(48.0, points[0].kwh, 1e-6)
        assertEquals(47.0, points[1].kwh, 1e-6)
    }

    @Test
    fun averagesUsageAndIgnoresRecharges() {
        val points = listOf(
            PowerPoint(1L, 100.0),
            PowerPoint(2L, 98.0),  // -2 over 1 day
            PowerPoint(3L, 96.0),  // -2 over 1 day
            PowerPoint(4L, 46.0),  // dropped? wait 96 -> 46 = 50 drop (recharge? no, a big consumption). Use recharge case below.
        )
        // recharge: 96 -> 50 (should be ignored as increase? 46 is drop, so build explicit scenario)
        val usage = listOf(
            PowerPoint(1L, 100.0),
            PowerPoint(2L, 98.0),  // 2 in 1 day
            PowerPoint(3L, 148.0), // recharge +50, ignored
            PowerPoint(5L, 140.0), // 8 in 2 days
        )
        val avg = averageDailyUsage(usage)
        assertNotNull(avg)
        assertEquals((2.0 + 8.0) / 3.0, avg!!, 1e-6)
        assertTrue(averageDailyUsage(points)!! > 0)
        assertEquals(48.0 / avg, estimateDaysLeft(48.0, avg)!!, 1e-6)
        assertNull(averageDailyUsage(listOf(PowerPoint(1L, 10.0))))
        assertNull(estimateDaysLeft(10.0, 0.0))
    }

    @Test
    fun summarizesLowBalance() {
        val summary = summarizePowerHistory(listOf(PowerPoint(1L, 20.0), PowerPoint(2L, 18.0)), 9.5)
        assertTrue(summary.low)
        assertEquals(2.0, summary.averageDaily!!, 1e-6)
        assertEquals(4.75, summary.daysLeft!!, 1e-6)
        assertFalse(isLowBalance(10.0))
    }
}
