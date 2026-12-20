package com.example.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.domain.models.SubsonicServerConfig
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts sensitive personal server credentials with an Android Keystore AES-GCM key.
 * The backing SharedPreferences file ("morph_secure_creds") is excluded from backups.
 */
class SecureCredentialStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveSubsonicCredentials(
        serverUrl: String,
        username: String,
        password: String,
        displayName: String
    ) {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        val cleanUser = username.trim()
        val cleanDisplay = displayName.trim().ifBlank { "Personal server" }
        val encryptedPassword = encrypt(password)
        prefs.edit()
            .putString(KEY_SUBSONIC_URL, cleanUrl)
            .putString(KEY_SUBSONIC_USER, cleanUser)
            .putString(KEY_SUBSONIC_SECRET, encryptedPassword)
            .putString(KEY_SUBSONIC_LABEL, cleanDisplay)
            .apply()
    }

    fun getSubsonicConfig(): SubsonicServerConfig {
        val url = prefs.getString(KEY_SUBSONIC_URL, null).orEmpty()
        val user = prefs.getString(KEY_SUBSONIC_USER, null).orEmpty()
        val label = prefs.getString(KEY_SUBSONIC_LABEL, null).orEmpty().ifBlank { "Personal server" }
        val hasSecret = !prefs.getString(KEY_SUBSONIC_SECRET, null).isNullOrBlank()
        return SubsonicServerConfig(
            serverUrl = url,
            username = user,
            displayName = label,
            isConfigured = url.isNotBlank() && user.isNotBlank() && hasSecret
        )
    }

    fun getSubsonicPassword(): String? {
        val encoded = prefs.getString(KEY_SUBSONIC_SECRET, null) ?: return null
        return runCatching { decrypt(encoded) }.getOrNull()
    }

    fun clearSubsonicCredentials() {
        prefs.edit()
            .remove(KEY_SUBSONIC_URL)
            .remove(KEY_SUBSONIC_USER)
            .remove(KEY_SUBSONIC_SECRET)
            .remove(KEY_SUBSONIC_LABEL)
            .apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > 2) { "Invalid encrypted payload" }
        val ivLen = combined[0].toInt() and 0xFF
        require(ivLen in 12..16 && combined.size > 1 + ivLen) { "Invalid IV" }
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        val plaintext = cipher.doFinal(ciphertext)
        return String(plaintext, StandardCharsets.UTF_8)
    }

    companion object {
        const val PREFS_NAME = "morph_secure_creds"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "morph_provider_secret_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private const val KEY_SUBSONIC_URL = "subsonic_url"
        private const val KEY_SUBSONIC_USER = "subsonic_user"
        private const val KEY_SUBSONIC_SECRET = "subsonic_secret"
        private const val KEY_SUBSONIC_LABEL = "subsonic_label"
    }
}
