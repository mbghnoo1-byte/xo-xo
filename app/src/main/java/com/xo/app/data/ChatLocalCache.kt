package com.xo.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class CachedRoomSnapshot(
    val messages: List<ChatMessage> = emptyList(),
    val ownerId: String = "",
    val salt: String = "",
    val createdAt: Long = 0L,
    val roomName: String = "",
    val roomAvatar: String? = null
)

object ChatLocalCache {
    private const val MAX_CACHED_MESSAGES = 200

    private fun cacheFile(context: Context, roomId: String): File {
        val safeId = roomId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(context.filesDir, "xo_room_cache_$safeId.json")
    }

    fun loadRoom(context: Context, roomId: String): CachedRoomSnapshot? {
        if (roomId.isBlank()) return null
        return try {
            val file = cacheFile(context, roomId)
            if (!file.exists()) return null
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return null
            val root = JSONObject(raw)
            val now = System.currentTimeMillis()
            val arr = root.optJSONArray("messages") ?: JSONArray()
            val msgs = ArrayList<ChatMessage>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val expiresAt = o.optLong("expiresAt", 0L)
                if (expiresAt in 1..now) continue
                val reactions = mutableMapOf<String, String>()
                val rObj = o.optJSONObject("reactions")
                if (rObj != null) {
                    val rKeys = rObj.keys()
                    while (rKeys.hasNext()) {
                        val rk = rKeys.next()
                        val rv = rObj.optString(rk, "")
                        if (rv.isNotEmpty()) reactions[rk] = rv
                    }
                }
                msgs.add(
                    ChatMessage(
                        fbKey = o.optString("fbKey", ""),
                        from = o.optString("from", ""),
                        senderName = o.optString("senderName", ""),
                        text = o.optString("text", ""),
                        time = o.optLong("time", 0L),
                        type = o.optString("type", "text"),
                        mediaData = o.optString("mediaData", "").ifEmpty { null },
                        replyToKey = o.optString("replyToKey", "").ifEmpty { null },
                        replyToText = o.optString("replyToText", "").ifEmpty { null },
                        edited = o.optBoolean("edited", false),
                        expiresAt = expiresAt,
                        reactions = reactions,
                        audioDurationMs = o.optLong("audioDurationMs", 0L),
                        viewOnce = o.optBoolean("viewOnce", false),
                        viewOnceSeconds = o.optInt("viewOnceSeconds", 0),
                        viewOnceOpened = o.optBoolean("viewOnceOpened", false),
                        localId = o.optString("localId", ""),
                        sendStatus = SendStatus.SENT
                    )
                )
            }
            CachedRoomSnapshot(
                messages = msgs,
                ownerId = root.optString("ownerId", ""),
                salt = root.optString("salt", ""),
                createdAt = root.optLong("createdAt", 0L),
                roomName = root.optString("roomName", ""),
                roomAvatar = root.optString("roomAvatar", "").ifBlank { null }
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveRoom(
        context: Context,
        roomId: String,
        messages: List<ChatMessage>,
        ownerId: String = "",
        salt: String = "",
        createdAt: Long = 0L,
        roomName: String = "",
        roomAvatar: String? = null
    ) {
        if (roomId.isBlank()) return
        try {
            val prev = if (roomName.isBlank() || roomAvatar == null) loadRoom(context, roomId) else null
            val effectiveName = roomName.ifBlank { prev?.roomName ?: "" }
            val effectiveAvatar = roomAvatar ?: prev?.roomAvatar

            val arr = JSONArray()
            val toSave = messages
                .filter { it.sendStatus == SendStatus.SENT && it.fbKey.isNotBlank() }
                .takeLast(MAX_CACHED_MESSAGES)
            for (m in toSave) {
                val o = JSONObject().apply {
                    put("fbKey", m.fbKey)
                    put("from", m.from)
                    put("senderName", m.senderName)
                    put("text", m.text)
                    put("time", m.time)
                    put("type", m.type)
                    if (m.mediaData != null && !m.viewOnce) put("mediaData", m.mediaData)
                    if (m.replyToKey != null) put("replyToKey", m.replyToKey)
                    if (m.replyToText != null) put("replyToText", m.replyToText)
                    if (m.edited) put("edited", true)
                    if (m.expiresAt > 0L) put("expiresAt", m.expiresAt)
                    if (m.audioDurationMs > 0L) put("audioDurationMs", m.audioDurationMs)
                    if (m.viewOnce) put("viewOnce", true)
                    if (m.viewOnceSeconds > 0) put("viewOnceSeconds", m.viewOnceSeconds)
                    if (m.viewOnceOpened) put("viewOnceOpened", true)
                    if (m.localId.isNotBlank()) put("localId", m.localId)
                    if (m.reactions.isNotEmpty()) {
                        val rObj = JSONObject()
                        m.reactions.forEach { (k, v) -> rObj.put(k, v) }
                        put("reactions", rObj)
                    }
                }
                arr.put(o)
            }
            val root = JSONObject().apply {
                put("ownerId", ownerId)
                put("salt", salt)
                put("createdAt", createdAt)
                if (effectiveName.isNotBlank()) put("roomName", effectiveName)
                if (!effectiveAvatar.isNullOrBlank()) put("roomAvatar", effectiveAvatar)
                put("messages", arr)
            }
            cacheFile(context, roomId).writeText(root.toString(), Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }
}

fun deleteRoomLocalCache(context: Context, roomId: String) {
    if (roomId.isBlank()) return
    try {
        val safeId = roomId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        File(context.filesDir, "xo_room_cache_$safeId.json").delete()
    } catch (_: Exception) {
    }
}

fun clearAllRoomLocalCaches(context: Context) {
    try {
        context.filesDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("xo_room_cache_") && file.name.endsWith(".json")) {
                file.delete()
            }
        }
    } catch (_: Exception) {
    }
}
