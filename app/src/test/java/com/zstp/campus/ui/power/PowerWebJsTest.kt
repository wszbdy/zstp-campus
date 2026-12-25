package com.zstp.campus.ui.power

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerWebJsTest {
    @Test
    fun allowsOnlyHttpsSchoolDomains() {
        assertTrue(PowerWebJs.isAllowedSchoolHost("https://ecardhall.zstp.edu.cn/"))
        assertTrue(PowerWebJs.isAllowedSchoolHost("https://sso.zstp.edu.cn/login?next=1"))
        assertTrue(PowerWebJs.isAllowedSchoolHost("https://zstp.edu.cn"))
        assertTrue(PowerWebJs.isAllowedSchoolHost("HTTPS://EcardUser.ZSTP.EDU.CN/powerfee/index"))

        assertFalse(PowerWebJs.isAllowedSchoolHost("http://ecardhall.zstp.edu.cn/"))
        assertFalse(PowerWebJs.isAllowedSchoolHost("https://evil.com/?next=zstp.edu.cn"))
        assertFalse(PowerWebJs.isAllowedSchoolHost("https://zstp.edu.cn.evil.com/"))
        assertFalse(PowerWebJs.isAllowedSchoolHost("https://evilzstp.edu.cn/"))
        assertFalse(PowerWebJs.isAllowedSchoolHost("https://zstp.edu.cn@evil.com/"))
        assertFalse(PowerWebJs.isAllowedSchoolHost("javascript:alert(1)//zstp.edu.cn"))
        assertFalse(PowerWebJs.isAllowedSchoolHost(""))
        assertFalse(PowerWebJs.isAllowedSchoolHost(null))
        assertFalse(PowerWebJs.isAllowedSchoolHost("not a url"))
    }

    @Test
    fun fillJsQuotesValuesInSinglePass() {
        val js = PowerWebJs.fillJs(username = "u__PASSWORD__", password = "p\"a\\s__USERNAME__")
        assertTrue(js.contains("\"u__PASSWORD__\""))
        assertTrue(js.contains("\"p\\\"a\\\\s__USERNAME__\""))
        assertEquals(1, Regex("__USERNAME__").findAll(js).count())
        assertEquals(1, Regex("__PASSWORD__").findAll(js).count())
    }

    @Test
    fun parsesQuotedPollPayloadFromWebView() {
        val payload = """{"href":"https://ecardhall.zstp.edu.cn/","text":"电费充值","hasUser":false,"hasPass":false,"verify":false}"""
        // WebView wraps a JS string result in JSON quotes.
        val quoted = org.json.JSONObject.quote(payload)
        val parsed = PowerWebJs.parsePollJson(quoted)
        assertNotNull(parsed)
        assertEquals("https://ecardhall.zstp.edu.cn/", parsed!!.optString("href"))
        assertEquals("电费充值", parsed.optString("text"))
        assertFalse(parsed.optBoolean("verify"))
        assertNotNull(PowerWebJs.parsePollJson(payload))
        assertEquals(null, PowerWebJs.parsePollJson("not-json"))
    }
}
