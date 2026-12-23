package com.zstp.campus.data.cet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CetParserTest {
    @Test
    fun parsesScoreAndOralGrade() {
        val text = """
            全国大学英语四、六级考试（含口试）成绩查询
            姓名  张三
            学校  中山火炬职业技术学院
            笔试总分
            425
            口试等级
            A
        """.trimIndent()
        val parsed = parseCetResultText(text)!!
        assertEquals(425, parsed.totalScore)
        assertEquals("A", parsed.oralGrade)

        val inline = parseCetResultText("笔试总分：500 口试等级：B")!!
        assertEquals(500, inline.totalScore)
        assertEquals("B", inline.oralGrade)
    }

    @Test
    fun ignoresQueryFormPage() {
        assertNull(parseCetResultText("请输入姓名 证件号码 验证码 查询"))
        assertNull(parseCetResultText(""))
        // Marker present but no numeric score yet -> null
        assertNull(parseCetResultText("笔试总分"))
    }
}
