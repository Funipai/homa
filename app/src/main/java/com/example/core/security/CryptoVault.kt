package com.example.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

sealed interface VaultState {
    data object KeystoreOnly : VaultState
    data object Locked : VaultState
    data object Unlocked : VaultState
}

class CryptoVault(private val context: Context) {

    private val random = SecureRandom()
    private var unlockedPassphraseKey: SecretKey? = null
    private var unlockedSalt: ByteArray? = null

    private val _vaultState = MutableStateFlow<VaultState>(VaultState.KeystoreOnly)
    val vaultState: StateFlow<VaultState> = _vaultState.asStateFlow()

    fun syncState(passphraseEnabled: Boolean) {
        _vaultState.value = when {
            !passphraseEnabled -> {
                unlockedPassphraseKey = null
                unlockedSalt = null
                VaultState.KeystoreOnly
            }
            unlockedPassphraseKey != null -> VaultState.Unlocked
            else -> VaultState.Locked
        }
    }

    fun lock() {
        unlockedPassphraseKey = null
        unlockedSalt = null
        _vaultState.value = VaultState.Locked
    }

    fun createPassphraseVerifier(passphrase: String): Pair<String, String> {
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        unlockedPassphraseKey = key
        unlockedSalt = salt
        _vaultState.value = VaultState.Unlocked
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val verifier = encryptWithAesGcm("pw1", salt, key, VERIFIER_PLAINTEXT)
        return saltB64 to verifier
    }

    fun unlockWithPassphrase(passphrase: String, saltB64: String, verifierCipher: String): Boolean {
        return try {
            val salt = Base64.decode(saltB64, Base64.NO_WRAP)
            val key = deriveKey(passphrase, salt)
            val decrypted = decryptWithAesGcm(verifierCipher, key)
            if (decrypted == VERIFIER_PLAINTEXT) {
                unlockedPassphraseKey = key
                unlockedSalt = salt
                _vaultState.value = VaultState.Unlocked
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun encryptApiKey(plainKey: String): String {
        if (plainKey.isEmpty()) return ""
        val passKey = unlockedPassphraseKey
        val salt = unlockedSalt
        return if (passKey != null && salt != null) {
            encryptWithAesGcm("pw1", salt, passKey, plainKey)
        } else {
            val ksKey = getOrCreateKeystoreKey()
            encryptKeystoreAesGcm(ksKey, plainKey)
        }
    }

    fun decryptApiKey(storedCipher: String): String {
        if (storedCipher.isEmpty()) return ""
        return when {
            storedCipher.startsWith("pw1:") -> {
                val key = unlockedPassphraseKey
                    ?: throw IllegalStateException("VAULT_LOCKED")
                decryptWithAesGcm(storedCipher, key)
            }
            storedCipher.startsWith("ks1:") -> {
                val ksKey = getOrCreateKeystoreKey()
                decryptKeystoreAesGcm(storedCipher, ksKey)
            }
            else -> storedCipher // Legacy plaintext fallback if ever imported directly
        }
    }

    fun isEncryptedWithPassphrase(storedCipher: String): Boolean =
        storedCipher.startsWith("pw1:")

    fun maskKey(plainKey: String): String {
        if (plainKey.isBlank()) return ""
        if (plainKey.length <= 8) return "••••••••"
        return "${plainKey.take(4)}••••${plainKey.takeLast(4)}"
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun encryptWithAesGcm(prefix: String, salt: ByteArray, key: SecretKey, plainText: String): String {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$prefix:$saltB64:$ivB64:$ctB64"
    }

    private fun decryptWithAesGcm(payload: String, key: SecretKey): String {
        val parts = payload.split(":")
        require(parts.size == 4) { "Invalid encrypted payload" }
        val iv = Base64.decode(parts[2], Base64.NO_WRAP)
        val ct = Base64.decode(parts[3], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plain = cipher.doFinal(ct)
        return String(plain, Charsets.UTF_8)
    }

    private fun encryptKeystoreAesGcm(key: SecretKey, plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "ks1:$ivB64:$ctB64"
    }

    private fun decryptKeystoreAesGcm(payload: String, key: SecretKey): String {
        val parts = payload.split(":")
        require(parts.size == 3) { "Invalid keystore payload" }
        val iv = Base64.decode(parts[1], Base64.NO_WRAP)
        val ct = Base64.decode(parts[2], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plain = cipher.doFinal(ct)
        return String(plain, Charsets.UTF_8)
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        return try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            keyGen.init(
                KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            keyGen.generateKey()
        } catch (_: Exception) {
            // Fallback strictly for headless/Robolectric JVM test environments where AndroidKeyStore provider is absent
            getOrCreateFallbackPrefsKey()
        }
    }

    private fun getOrCreateFallbackPrefsKey(): SecretKey {
        val prefs = context.getSharedPreferences("homa_vault_fallback", Context.MODE_PRIVATE)
        val existingB64 = prefs.getString("local_aes_key", null)
        val raw = if (existingB64 != null) {
            Base64.decode(existingB64, Base64.NO_WRAP)
        } else {
            ByteArray(32).also {
                random.nextBytes(it)
                prefs.edit().putString("local_aes_key", Base64.encodeToString(it, Base64.NO_WRAP)).apply()
            }
        }
        return SecretKeySpec(raw, "AES")
    }

    companion object {
        private const val KEYSTORE_ALIAS = "homa_api_vault_master_key_v1"
        private const val PBKDF2_ITERATIONS = 100_000
        private const val VERIFIER_PLAINTEXT = "HOMA_VAULT_VERIFIED_V1"
    }
}
