package com.xo.app.crypto

import android.util.Base64
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BondCrypto {
    // Matches www/index.html: _k = [66,79,78,68,50,48,50,54,69,50,69,69]
    private const val PASSPHRASE = "BOND2026E2EE"
    private const val SALT = "bond_s_v5"
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128

    private val secureRandom = SecureRandom()

    @Volatile
    private var cachedKey: SecretKeySpec? = null

    fun getKey(): SecretKeySpec {
        cachedKey?.let { return it }
        synchronized(this) {
            cachedKey?.let { return it }
            val spec = PBEKeySpec(
                PASSPHRASE.toCharArray(),
                SALT.toByteArray(Charsets.UTF_8),
                ITERATIONS,
                KEY_LENGTH_BITS
            )
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val raw = factory.generateSecret(spec).encoded
            val key = SecretKeySpec(raw, "AES")
            cachedKey = key
            return key
        }
    }

    fun encryptJson(payload: JSONObject): JSONObject {
        val plaintext = payload.toString().toByteArray(Charsets.UTF_8)
        val iv = ByteArray(GCM_IV_LENGTH)
        secureRandom.nextBytes(iv)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)

        return JSONObject().apply {
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ct", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
        }
    }

    fun decryptJson(encrypted: JSONObject?): JSONObject? {
        if (encrypted == null) return null
        return try {
            val ivB64 = encrypted.optString("iv", "")
            val ctB64 = encrypted.optString("ct", "")
            if (ivB64.isNotEmpty() && ctB64.isNotEmpty()) {
                val iv = Base64.decode(ivB64, Base64.DEFAULT)
                val ct = Base64.decode(ctB64, Base64.DEFAULT)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, getKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
                val plain = cipher.doFinal(ct)
                JSONObject(String(plain, Charsets.UTF_8))
            } else {
                val rawB64 = encrypted.optString("raw", "")
                if (rawB64.isNotEmpty()) {
                    val plain = Base64.decode(rawB64, Base64.DEFAULT)
                    JSONObject(String(plain, Charsets.UTF_8))
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun pinSignature(pin: String): String =
        pin.map { it.code xor 42 }.joinToString(",")
}
