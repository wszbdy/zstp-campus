package com.zstp.campus.data.power

import com.zstp.campus.data.auth.CredentialDomain

/**
 * What a bad-credential result from the power auto-refresh must invalidate.
 * The failing password always lives in the domain that supplied it: reusing JW credentials must
 * never wipe the independent POWER credential, and vice versa.
 */
data class PowerBadCredentialEffect(
    val domainToClear: CredentialDomain,
    val disableJwAutoLogin: Boolean,
    val clearPowerCredentialState: Boolean,
    val clearReuseJw: Boolean,
)

object PowerCredentialPolicy {
    fun onBadCredential(reuseJwCredentials: Boolean): PowerBadCredentialEffect =
        if (reuseJwCredentials) {
            PowerBadCredentialEffect(
                domainToClear = CredentialDomain.JW,
                disableJwAutoLogin = true,
                clearPowerCredentialState = false,
                clearReuseJw = true,
            )
        } else {
            PowerBadCredentialEffect(
                domainToClear = CredentialDomain.POWER,
                disableJwAutoLogin = false,
                clearPowerCredentialState = true,
                clearReuseJw = false,
            )
        }
}
