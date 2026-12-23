package com.zstp.campus.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.time.LocalDate
import java.util.Base64
import javax.crypto.Cipher

class JwParsersTest {
    @Test
    fun parsesWeekPatterns() {
        assertEquals((1..16).toSet(), parseWeeks("1-16周"))
        assertEquals((1..15 step 2).toSet(), parseWeeks("1-16周(单)"))
        assertEquals((2..16 step 2).toSet(), parseWeeks("1-16周（双）"))
        assertEquals((1..8).toSet() + (10..16).toSet(), parseWeeks("1-8周,10-16周"))
        assertEquals(setOf(1, 3, 5), parseWeeks("1,3,5周"))
    }

    @Test
    fun parsesPeriods() {
        assertEquals(3 to 4, parsePeriods("3-4"))
        assertEquals(7 to 7, parsePeriods("7"))
        assertEquals(5 to 6, parsePeriods("5~6节"))
    }

    @Test
    fun parsesTimetable() {
        val json = """
            {"kbList":[
              {"kcmc":"离散数学","xm":"覃海燕","cdmc":"明理楼 A-305","xqj":"3","jcs":"3-4","zcd":"1-16周","kch_id":"C001","jxbmc":"离散数学1班"},
              {"kcmc":"大学英语（三）","xm":"黄晓梅","cdmc":"明理楼 B-305","xqj":"1","jcs":"3-4","zcd":"1-16周(单)","kch_id":"C002","jxbmc":"英语"},
              {"kcmc":"体育","xm":"李老师","cdmc":"运动场","xqj":"5","jcs":"7","zcd":"1-8周,10-16周","kch_id":"C003","jxbmc":"体育"}
            ]}
        """.trimIndent()
        val slots = parseTimetable(json)
        assertEquals(3, slots.size)
        assertEquals("离散数学", slots[0].name)
        assertEquals(3, slots[0].weekday)
        assertEquals(3, slots[0].startPeriod)
        assertEquals(4, slots[0].endPeriod)
        assertEquals((1..16).toSet(), slots[0].weeks)
        assertEquals((1..15 step 2).toSet(), slots[1].weeks)
        assertEquals(7, slots[2].startPeriod)
        assertEquals(7, slots[2].endPeriod)
    }

    @Test
    fun parsesAndSummarizesGrades() {
        val json = """
            {"items":[
              {"kcmc":"高等数学","jsxm":"陈立群","xf":"4","cj":"88","jd":"3.3","kcxzmc":"必修","kclbmc":"公共基础课","xnm":"2025","xqm":"12","ksxz":"正常考试","jxbmc":"高数1班","kch_id":"G001"},
              {"kcmc":"大学英语","jsxm":"黄晓梅","xf":"2","cj":"优秀","jd":"4.0","kcxzmc":"必修","kclbmc":"公共基础课","xnm":"2025","xqm":"12"},
              {"kcmc":"选修课","jsxm":"某老师","xf":"1.5","cj":"90","jd":"4.0","kcxzmc":"选修","kclbmc":"专业选修","xnm":"2025","xqm":"12"},
              {"kcmc":"体育","jsxm":"李老师","xf":"1","cj":"不及格","jd":"0","kcxzmc":"必修","xnm":"2025","xqm":"12"}
            ]}
        """.trimIndent()
        val items = parseGrades(json)
        assertEquals(4, items.size)
        assertEquals(true, items[0].passed)
        assertEquals(true, items[1].passed)
        assertEquals(false, items[3].passed)

        val summary = summarizeGrades(items)
        assertEquals(8.5, summary.totalCredits, 1e-6)
        assertEquals(7.0, summary.requiredCredits, 1e-6)
        assertNotNull(summary.gpa)
        assertEquals(21.2 / 7.0, summary.gpa!!, 1e-6)
        assertNotNull(summary.weightedAverage)
        assertEquals((88 * 4 + 90 * 1.5) / 5.5, summary.weightedAverage!!, 1e-6)
        assertEquals(4, summary.courseCount)
    }

    @Test
    fun parsesExams() {
        val json = """
            {"items":[
              {"kcmc":"高等数学","kssj":"2027-01-05 09:00-11:00","cdmc":"A-203","cdxqmc":"校本部","zwh":"12","ksmc":"2026秋期末考试","ksfs":"闭卷","xf":"4","jxbmc":"高数1班","jsxx":"陈立群"},
              {"kcmc":"大学英语","kssj":"2027-01-07 14:30-16:30","cdmc":"B-105","zwh":"08","ksmc":"2026秋期末考试","ksfs":"闭卷","xf":"2"}
            ]}
        """.trimIndent()
        val exams = parseExams(json)
        assertEquals(2, exams.size)
        assertEquals("高等数学", exams[0].courseName)
        assertEquals("A-203", exams[0].location)
        assertEquals("12", exams[0].seatNo)
        assertEquals("大学英语", exams[1].courseName)
    }

    @Test
    fun computesAcademicTerms() {
        assertEquals(JwTerm(2026, 3), academicTermOf(LocalDate.of(2026, 12, 23)))
        assertEquals(JwTerm(2025, 12), academicTermOf(LocalDate.of(2026, 5, 1)))
        assertEquals(JwTerm(2025, 3), academicTermOf(LocalDate.of(2026, 1, 10)))
        val recent = recentTerms(LocalDate.of(2026, 12, 23))
        assertEquals(JwTerm(2025, 12), recent[0])
        assertEquals(JwTerm(2025, 3), recent[1])
        assertEquals(JwTerm(2024, 12), recent[2])
    }

    @Test
    fun extractsLoginPageMarkers() {
        val html = """
            <form method="post" action="/jwglxt/xtgl/login_slogin.html">
              <input type="hidden" id="csrftoken" name="csrftoken" value="abc-123,abc123"/>
              <input type="text" name="yhm" id="yhm"/>
              <p id="tips">用户名或密码不正确</p>
            </form>
        """.trimIndent()
        assertEquals("abc-123,abc123", JwClient.extractCsrf(html))
        assertEquals("用户名或密码不正确", JwClient.extractTips(html))
        assertTrue(JwClient.looksLikeLoginPage(html))
        assertFalse(JwClient.looksLikeLoginPage("""{"kbList":[]}"""))
        assertNull(JwClient.extractCsrf("<html></html>"))
    }

    @Test
    fun encryptsPasswordWithRsaPublicKey() {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(1024)
        val pair = generator.generateKeyPair()
        val pub = pair.public as RSAPublicKey
        val modulus = Base64.getEncoder().encodeToString(pub.modulus.toByteArray())
        val exponent = Base64.getEncoder().encodeToString(pub.publicExponent.toByteArray())

        val encrypted = JwRsa.encryptPassword("s3cret!", modulus, exponent)
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.DECRYPT_MODE, pair.private)
        val decrypted = String(cipher.doFinal(Base64.getDecoder().decode(encrypted)), Charsets.UTF_8)
        assertEquals("s3cret!", decrypted)
        assertFalse(encrypted.contains("s3cret!"))
    }
}
