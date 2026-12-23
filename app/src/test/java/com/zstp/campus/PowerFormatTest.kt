package com.zstp.campus

import com.zstp.campus.data.power.formatKwh
import com.zstp.campus.data.power.formatKwhShort
import org.junit.Assert.assertEquals
import org.junit.Test

class PowerFormatTest {
    @Test
    fun formatsTwoDecimalsWithDot() {
        assertEquals("102.97", formatKwh(102.97))
        assertEquals("0.00", formatKwh(0.0))
    }

    @Test
    fun formatsShortOneDecimal() {
        assertEquals("102.9", formatKwhShort(102.94))
    }
}
