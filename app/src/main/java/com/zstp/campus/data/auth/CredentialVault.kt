package com.zstp.campus.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class CredentialDomain(val key: String) {
    JW("jw"),
    POWER("power"),
}

/**
 * Unified encrypted credential vault (zero extra dependencies): AES/GCM/NoPadding with a
 * non-exportable key held by Android Keystore. IV + ciphertext are Base64 in private prefs.
 * Any decrypt failure (e.g. key invalidated after backup/restore) silently clears that domain.
 */
class CredentialVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("auth_vault", Context.MODE_PRIVATE)

    fun save(domain: CredentialDomain, username: String, password: String) {
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val ciphertext = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
            prefs.edit()
                .putString(userKey(domain), username)
                .putString(ivKey(domain), Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .putString(cipherKey(domain), Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .apply()
        }
    }

    fun load(domain: CredentialDomain): Pair<String, String>? {
        val username = prefs.getString(userKey(domain), null)?.takeIf { it.isNotBlank() } ?: return null
        val ivText = prefs.getString(ivKey(domain), null) ?: return null
        val cipherText = prefs.getString(cipherKey(domain), null) ?: return null
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(128, Base64.decode(ivText, Base64.NO_WRAP))
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
            val password = String(cipher.doFinal(Base64.decode(cipherText, Base64.NO_WRAP)), Charsets.UTF_8)
            if (password.isEmpty()) null else username to password
        }.getOrNull() ?: run {
            clear(domain)
            null
        }
    }

    fun username(domain: CredentialDomain): String? =
        prefs.getString(userKey(domain), null)?.takeIf { it.isNotBlank() }

    fun clear(domain: CredentialDomain) {
        prefs.edit()
            .remove(userKey(domain))
            .remove(ivKey(domain))
            .remove(cipherKey(domain))
            .apply()
    }

    private fun userKey(domain: CredentialDomain) = "${domain.key}_username"

    private fun ivKey(domain: CredentialDomain) = "${domain.key}_iv"

    private fun cipherKey(domain: CredentialDomain) = "${domain.key}_ciphertext"

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "zstp_credential_vault_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/** 60–120s debounce gate for startup session probes (prevents ON_START storms). */
class SessionCheckGate(private val intervalMs: Long = 60_000L) {
    fun shouldCheck(now: Long, lastCompletedAt: Long, inProgress: Boolean): Boolean {
        if (inProgress) return false
        if (lastCompletedAt <= 0L) return true
        return now - lastCompletedAt >= intervalMs
    }
}
