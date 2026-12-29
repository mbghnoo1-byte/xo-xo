package com.xo.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SavedRoomsStore {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "xo_saved_rooms_aes_key_v1"
    private const val FILE_NAME = "xo_saved_rooms.enc"
    private const val GCM_TAG_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun encryptString(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return JSONObject().apply {
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ct", Base64.encodeToString(ct, Base64.NO_WRAP))
        }.toString()
    }

    private fun decryptString(raw: String): String? {
        return try {
            val obj = JSONObject(raw)
            val iv = Base64.decode(obj.getString("iv"), Base64.NO_WRAP)
            val ct = Base64.decode(obj.getString("ct"), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun loadRooms(context: Context): List<SavedRoom> {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return emptyList()
        return try {
            val enc = file.readText(Charsets.UTF_8)
            if (enc.isBlank()) return emptyList()
            val jsonStr = decryptString(enc) ?: return emptyList()
            val arr = JSONArray(jsonStr)
            val list = ArrayList<SavedRoom>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val roomId = o.optString("roomId", "")
                if (roomId.isBlank()) continue
                list.add(
                    SavedRoom(
                        roomId = roomId,
                        name = o.optString("name", "غرفة"),
                        ownerId = o.optString("ownerId", ""),
                        lastMessage = o.optString("lastMessage", ""),
                        lastTimestamp = o.optLong("lastTimestamp", 0L),
                        isOwner = o.optBoolean("isOwner", false),
                        secretPinOrKey = o.optString("secretPinOrKey", ""),
                        avatar = o.optString("avatar", "").ifBlank { null }
                    )
                )
            }
            list.sortedByDescending { it.lastTimestamp }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun saveAll(context: Context, rooms: List<SavedRoom>) {
        try {
            val arr = JSONArray()
            rooms.forEach { r ->
                arr.put(JSONObject().apply {
                    put("roomId", r.roomId)
                    put("name", r.name)
                    put("ownerId", r.ownerId)
                    put("lastMessage", r.lastMessage)
                    put("lastTimestamp", r.lastTimestamp)
                    put("isOwner", r.isOwner)
                    put("secretPinOrKey", r.secretPinOrKey)
                    if (!r.avatar.isNullOrBlank()) put("avatar", r.avatar)
                })
            }
            val encrypted = encryptString(arr.toString())
            File(context.filesDir, FILE_NAME).writeText(encrypted, Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun upsertRoom(context: Context, room: SavedRoom) {
        val current = loadRooms(context).toMutableList()
        val idx = current.indexOfFirst { it.roomId == room.roomId }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = room.copy(
                lastMessage = room.lastMessage.ifBlank { prev.lastMessage },
                lastTimestamp = maxOf(room.lastTimestamp, prev.lastTimestamp),
                secretPinOrKey = room.secretPinOrKey.ifBlank { prev.secretPinOrKey },
                avatar = room.avatar ?: prev.avatar
            )
        } else {
            current.add(0, room)
        }
        saveAll(context, current)
    }

    @Synchronized
    fun updateRoomInfo(
        context: Context,
        roomId: String,
        name: String? = null,
        avatar: String? = null,
        ownerId: String? = null,
        myUid: String? = null
    ) {
        val current = loadRooms(context).toMutableList()
        val idx = current.indexOfFirst { it.roomId == roomId }
        if (idx < 0) return
        val prev = current[idx]
        val resolvedOwner = ownerId?.ifBlank { null } ?: prev.ownerId
        val resolvedIsOwner = if (myUid != null && resolvedOwner.isNotBlank()) resolvedOwner == myUid else prev.isOwner
        current[idx] = prev.copy(
            name = name?.trim()?.takeIf { it.isNotBlank() } ?: prev.name,
            avatar = avatar ?: prev.avatar,
            ownerId = resolvedOwner,
            isOwner = resolvedIsOwner
        )
        saveAll(context, current)
    }

    @Synchronized
    fun updateLastMessage(
        context: Context,
        roomId: String,
        lastMessage: String,
        lastTimestamp: Long,
        ownerId: String? = null,
        myUid: String? = null
    ) {
        val current = loadRooms(context).toMutableList()
        val idx = current.indexOfFirst { it.roomId == roomId }
        if (idx < 0) return
        val prev = current[idx]
        val resolvedOwner = ownerId?.ifBlank { null } ?: prev.ownerId
        val resolvedIsOwner = if (myUid != null && resolvedOwner.isNotBlank()) resolvedOwner == myUid else prev.isOwner
        current[idx] = prev.copy(
            ownerId = resolvedOwner,
            isOwner = resolvedIsOwner,
            lastMessage = lastMessage,
            lastTimestamp = maxOf(lastTimestamp, prev.lastTimestamp)
        )
        saveAll(context, current)
    }

    @Synchronized
    fun removeRoom(context: Context, roomId: String) {
        val current = loadRooms(context).filterNot { it.roomId == roomId }
        saveAll(context, current)
    }

    @Synchronized
    fun clearAll(context: Context) {
        try {
            File(context.filesDir, FILE_NAME).delete()
        } catch (_: Exception) {
        }
    }
}
