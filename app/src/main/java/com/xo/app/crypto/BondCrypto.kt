package com.xo.app.crypto

import android.util.Base64
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BondCrypto {
    // SHA-256 hash of the hidden admin PIN (never stored as plaintext)
    private const val ADMIN_PIN_SHA256 = "bed5f88b80b40f6adf0d0c4c9a2195ba2e94f6a61a8527791e553bb9d61135b8"
    private val ADMIN_SALT = "xo_adm_s_v6".toByteArray(Charsets.UTF_8)
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128
    private const val SALT_BYTES = 16

    private val secureRandom = SecureRandom()
    private val keyCache = ConcurrentHashMap<String, SecretKeySpec>()
    private val adminDerivedKeyCache = ConcurrentHashMap<String, SecretKeySpec>()

    @Volatile
    private var activeProfileKey: SecretKeySpec? = null

    fun setActiveProfileKey(key: SecretKeySpec?) {
        activeProfileKey = key
    }

    fun getActiveProfileKey(): SecretKeySpec? = activeProfileKey

    fun clearMemoryCaches() {
        keyCache.clear()
        adminDerivedKeyCache.clear()
        activeProfileKey = null
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256RoomId(pin: String): String = sha256Hex(pin).take(16)

    fun isAdminPin(pin: String): Boolean = sha256Hex(pin) == ADMIN_PIN_SHA256

    private fun getAdminPinHash(): String = ADMIN_PIN_SHA256

    fun generateSaltB64(): String {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun deriveRoomKey(pin: String, saltB64: String): SecretKeySpec {
        val cacheKey = "$pin::$saltB64"
        keyCache[cacheKey]?.let { return it }
        synchronized(this) {
            keyCache[cacheKey]?.let { return it }
            val saltBytes = try {
                Base64.decode(saltB64, Base64.DEFAULT)
            } catch (_: Exception) {
                saltB64.toByteArray(Charsets.UTF_8)
            }
            val spec = PBEKeySpec(
                pin.trim().toCharArray(),
                saltBytes,
                ITERATIONS,
                KEY_LENGTH_BITS
            )
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val raw = factory.generateSecret(spec).encoded
            val key = SecretKeySpec(raw, "AES")
            keyCache[cacheKey] = key
            return key
        }
    }

    fun deriveAdminWrappingKey(): SecretKeySpec {
        val cacheKey = "admin_wrap_v6"
        adminDerivedKeyCache[cacheKey]?.let { return it }
        synchronized(this) {
            adminDerivedKeyCache[cacheKey]?.let { return it }
            val secretChars = getAdminPinHash().toCharArray()
            val spec = PBEKeySpec(secretChars, ADMIN_SALT, ITERATIONS, KEY_LENGTH_BITS)
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            val key = SecretKeySpec(raw, "AES")
            adminDerivedKeyCache[cacheKey] = key
            return key
        }
    }

    fun wrapRoomKeyForAdmin(roomKey: SecretKeySpec): JSONObject {
        val iv = ByteArray(GCM_IV_LENGTH)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveAdminWrappingKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(roomKey.encoded)
        return JSONObject().apply {
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ct", Base64.encodeToString(ct, Base64.NO_WRAP))
        }
    }

    fun unwrapRoomKeyForAdmin(adminKeyObj: JSONObject?): SecretKeySpec? {
        if (adminKeyObj == null) return null
        return try {
            val iv = Base64.decode(adminKeyObj.optString("iv", ""), Base64.DEFAULT)
            val ct = Base64.decode(adminKeyObj.optString("ct", ""), Base64.DEFAULT)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveAdminWrappingKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val rawKey = cipher.doFinal(ct)
            SecretKeySpec(rawKey, "AES")
        } catch (_: Exception) {
            null
        }
    }

    fun encryptJsonWithKey(payload: JSONObject, key: SecretKeySpec): JSONObject {
        val plaintext = payload.toString().toByteArray(Charsets.UTF_8)
        val iv = ByteArray(GCM_IV_LENGTH)
        secureRandom.nextBytes(iv)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)

        return JSONObject().apply {
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ct", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
        }
    }

    @Volatile
    var lastDecryptError: String? = null
        private set

    fun decryptJsonWithKey(encrypted: JSONObject?, key: SecretKeySpec): JSONObject? {
        if (encrypted == null) {
            lastDecryptError = "Encrypted payload is null"
            return null
        }
        return try {
            val ivB64 = encrypted.optString("iv", "")
            val ctB64 = encrypted.optString("ct", "")
            if (ivB64.isEmpty() || ctB64.isEmpty()) {
                lastDecryptError = "Missing iv or ct"
                return null
            }
            val iv = Base64.decode(ivB64, Base64.DEFAULT)
            val ct = Base64.decode(ctB64, Base64.DEFAULT)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(ct)
            val obj = JSONObject(String(plain, Charsets.UTF_8))
            lastDecryptError = null
            obj
        } catch (e: Exception) {
            lastDecryptError = "${e.javaClass.simpleName}: ${e.localizedMessage ?: "Decrypt failed"}"
            null
        }
    }

    // Legacy-compatible helpers using deterministic room salt fallback when salt not yet loaded
    fun getKeyForPin(pin: String): SecretKeySpec {
        val fallbackSalt = Base64.encodeToString(
            ("xo_room_salt_${sha256RoomId(pin)}").toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP
        )
        return deriveRoomKey(pin, fallbackSalt)
    }

    fun encryptJson(payload: JSONObject, pin: String): JSONObject =
        encryptJsonWithKey(payload, getKeyForPin(pin))

    fun decryptJson(encrypted: JSONObject?, pin: String): JSONObject? =
        decryptJsonWithKey(encrypted, getKeyForPin(pin))

    data class AccountKeyPair(
        val passwordHash: String,
        val profileKey: SecretKeySpec
    )

    fun deriveAccountKeys(password: String, saltB64: String): AccountKeyPair {
        val saltBytes = try {
            Base64.decode(saltB64, Base64.DEFAULT)
        } catch (_: Exception) {
            saltB64.toByteArray(Charsets.UTF_8)
        }
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val passChars = password.toCharArray()

        val authSalt = saltBytes + ":auth".toByteArray(Charsets.UTF_8)
        val authSpec = PBEKeySpec(passChars, authSalt, ITERATIONS, KEY_LENGTH_BITS)
        val authRaw = factory.generateSecret(authSpec).encoded
        val passwordHash = authRaw.joinToString("") { "%02x".format(it) }

        val profileSalt = saltBytes + ":profile".toByteArray(Charsets.UTF_8)
        val profileSpec = PBEKeySpec(passChars, profileSalt, ITERATIONS, KEY_LENGTH_BITS)
        val profileRaw = factory.generateSecret(profileSpec).encoded
        val profileKey = SecretKeySpec(profileRaw, "AES")

        return AccountKeyPair(passwordHash = passwordHash, profileKey = profileKey)
    }

    fun verifyPasswordHash(password: String, saltB64: String, expectedHashHex: String): Boolean {
        if (saltB64.isBlank() || expectedHashHex.isBlank()) return false
        return try {
            val derived = deriveAccountKeys(password, saltB64).passwordHash
            MessageDigest.isEqual(
                derived.toByteArray(Charsets.UTF_8),
                expectedHashHex.toByteArray(Charsets.UTF_8)
            )
        } catch (_: Exception) {
            false
        }
    }
}
