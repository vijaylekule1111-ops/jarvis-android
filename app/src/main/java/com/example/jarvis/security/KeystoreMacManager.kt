package com.example.jarvis.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory

/**
 * HMAC-SHA256 keys kept in Android Keystore.
 *
 * Critical keys are accepted only when Android reports hardware-backed storage.
 * Non-critical keys may use the Android Keystore software implementation when
 * hardware backing is unavailable. Keys are never exported to application code.
 *
 * This local KeyInfo check is a device capability signal, not remote certificate
 * attestation and not proof against a compromised OS or DMA-capable attacker.
 */
class KeystoreMacManager {
    data class KeyStatus(
        val alias: String,
        val hardwareBacked: Boolean,
        val critical: Boolean
    )

    fun createKey(alias: String, critical: Boolean): KeyStatus {
        require(alias.isNotBlank()) { "Key alias must not be blank." }
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)

        val generator = KeyGenerator.getInstance(HMAC_ALGORITHM, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            )
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
        )
        val key = generator.generateKey()
        val hardwareBacked = isHardwareBacked(key)

        if (critical && !hardwareBacked) {
            keyStore.deleteEntry(alias)
            throw SecurityException(
                "Hardware-backed Android Keystore is required for this critical MAC key."
            )
        }
        return KeyStatus(alias, hardwareBacked, critical)
    }

    fun computeMac(alias: String, data: ByteArray): ByteArray {
        require(data.size <= MAX_INPUT_BYTES) { "MAC input exceeds the 1 MiB limit." }
        val key = loadKey(alias)
        return Mac.getInstance(HMAC_ALGORITHM, ANDROID_KEYSTORE).run {
            init(key)
            doFinal(data)
        }
    }

    fun verifyMac(alias: String, data: ByteArray, expectedMac: ByteArray): Boolean {
        val actual = computeMac(alias, data)
        return MessageDigest.isEqual(actual, expectedMac)
    }

    fun deleteKey(alias: String) {
        KeyStore.getInstance(ANDROID_KEYSTORE).apply {
            load(null)
            if (containsAlias(alias)) deleteEntry(alias)
        }
    }

    private fun loadKey(alias: String): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(alias, null) as? SecretKey
            ?: throw IllegalStateException("MAC key '$alias' does not exist.")
    }

    @Suppress("DEPRECATION")
    private fun isHardwareBacked(key: SecretKey): Boolean {
        val factory = SecretKeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE)
        val keyInfo = factory.getKeySpec(key, KeyInfo::class.java)
        // Invoke the legacy Java method reflectively for SDK/Kotlin interop
        // compatibility. If the capability cannot be read, fail closed.
        return runCatching {
            KeyInfo::class.java.getMethod("isInsideSecureHardware").invoke(keyInfo) as Boolean
        }.getOrDefault(false)
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val HMAC_ALGORITHM = "HmacSHA256"
        const val MAX_INPUT_BYTES = 1024 * 1024
    }
}
