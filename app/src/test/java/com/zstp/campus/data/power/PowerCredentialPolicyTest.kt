package com.zstp.campus.data.power

import com.zstp.campus.data.auth.CredentialDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerCredentialPolicyTest {
    @Test
    fun reuseJwBadCredentialInvalidatesJwAndKeepsIndependentPower() {
        val effect = PowerCredentialPolicy.onBadCredential(reuseJwCredentials = true)
        assertEquals(CredentialDomain.JW, effect.domainToClear)
        assertTrue(effect.disableJwAutoLogin)
        assertTrue(effect.clearReuseJw)
        assertFalse(effect.clearPowerCredentialState)
    }

    @Test
    fun independentPowerBadCredentialClearsOnlyPowerDomain() {
        val effect = PowerCredentialPolicy.onBadCredential(reuseJwCredentials = false)
        assertEquals(CredentialDomain.POWER, effect.domainToClear)
        assertFalse(effect.disableJwAutoLogin)
        assertFalse(effect.clearReuseJw)
        assertTrue(effect.clearPowerCredentialState)
    }
}
