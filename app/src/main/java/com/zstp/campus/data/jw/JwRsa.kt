package com.zstp.campus.data.jw

import java.math.BigInteger
import java.security.KeyFactory
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher

/**
 * Zhengfang `login_slogin.html` encrypts the password as RSA/PKCS1v1.5 with
 * the public key from `xtgl/login_getPublicKey.html` (modulus, exponent in base64).
 * Uses java.util.Base64 (API 26+) so the same code runs in plain JVM unit tests.
 */
object JwRsa {
    fun encryptPassword(password: String, modulusBase64: String, exponentBase64: String): String {
        val decoder = Base64.getDecoder()
        val modulus = BigInteger(1, decoder.decode(modulusBase64.trim()))
        val exponent = BigInteger(1, decoder.decode(exponentBase64.trim()))
        val spec = RSAPublicKeySpec(modulus, exponent)
        val key = KeyFactory.getInstance("RSA").generatePublic(spec)
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(encrypted)
    }
}
