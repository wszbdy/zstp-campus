package com.zstp.campus.data.jw

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JwClientSessionTest {
    @Test
    fun detectsSessionInvalid() {
        assertTrue(JwClient.isSessionInvalid(901, "http://x/jwglxt/kb", "{}"))
        assertTrue(JwClient.isSessionInvalid(200, "http://x/jwglxt/xtgl/login_slogin.html", "{}"))
        assertTrue(JwClient.isSessionInvalid(200, "http://x/", "<html><input id=\"yhm\"></html>"))
        assertFalse(JwClient.isSessionInvalid(200, "http://x/jwglxt/kb", "{\"kbList\":[]}"))
    }

    @Test
    fun classifiesCredentialErrors() {
        assertTrue(JwClient.isCredentialErrorMessage("用户名或密码不正确"))
        assertTrue(JwClient.isCredentialErrorMessage("账号已被锁定"))
        assertFalse(JwClient.isCredentialErrorMessage("timeout"))
    }
}
