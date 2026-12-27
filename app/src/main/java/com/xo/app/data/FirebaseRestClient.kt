package com.xo.app.data

import com.xo.app.crypto.BondCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object FirebaseRestClient {
    const val DB_ENDPOINT = "https://shatwhme-default-rtdb.firebaseio.com"
    private const val TIMEOUT_MS = 10_000

    private fun encPath(s: String): String = URLEncoder.encode(s, "UTF-8")

    private suspend fun request(
        path: String,
        method: String = "GET",
        body: String? = null
    ): String? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("$DB_ENDPOINT/$path")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                useCaches = false
                setRequestProperty("Accept", "application/json")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(body) }
                }
            }
            val code = conn.responseCode
            if (code in 200..299) {
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun getLastActivity(): Long {
        val raw = request("public_chat/last_activity.json") ?: return 0L
        return try {
            val trimmed = raw.trim()
            if (trimmed == "null" || trimmed.isEmpty()) 0L
            else if (trimmed.startsWith("{")) {
                JSONObject(trimmed).optLong("time", JSONObject(trimmed).optLong("ts", 0L))
            } else {
                trimmed.toLongOrNull() ?: 0L
            }
        } catch (_: Exception) {
            0L
        }
    }

    suspend fun pingPresence(uid: String) {
        request("public_chat/presence/${encPath(uid)}.json", "PUT", System.currentTimeMillis().toString())
    }

    suspend fun pingReadReceipt(uid: String) {
        request("public_chat/reads/${encPath(uid)}.json", "PUT", System.currentTimeMillis().toString())
    }

    suspend fun setTyping(uid: String, isTyping: Boolean) {
        if (isTyping) {
            request("public_chat/typing/${encPath(uid)}.json", "PUT", System.currentTimeMillis().toString())
        } else {
            request("public_chat/typing/${encPath(uid)}.json", "DELETE")
        }
    }

    suspend fun upsertUser(uid: String, name: String, bio: String) {
        val plain = JSONObject().apply {
            put("name", name.take(40))
            put("bio", bio.take(120))
            put("lastSeen", System.currentTimeMillis())
        }
        val enc = BondCrypto.encryptJson(plain)
        request("public_chat/users/${encPath(uid)}.json", "PUT", enc.toString())
    }

    suspend fun fetchUsers(): Map<String, ChatUser> {
        val raw = request("public_chat/users.json") ?: return emptyMap()
        if (raw.trim() == "null") return emptyMap()
        val result = mutableMapOf<String, ChatUser>()
        try {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val uid = keys.next()
                val encObj = root.optJSONObject(uid) ?: continue
                val dec = BondCrypto.decryptJson(encObj) ?: continue
                result[uid] = ChatUser(
                    uid = uid,
                    name = dec.optString("name", "User"),
                    bio = dec.optString("bio", ""),
                    lastSeen = dec.optLong("lastSeen", 0L)
                )
            }
        } catch (_: Exception) {
        }
        return result
    }

    suspend fun fetchPresence(): Map<String, Long> {
        val raw = request("public_chat/presence.json") ?: return emptyMap()
        if (raw.trim() == "null") return emptyMap()
        val map = mutableMapOf<String, Long>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optLong(k, 0L)
            }
        } catch (_: Exception) {
        }
        return map
    }

    suspend fun fetchTyping(myUid: String): Set<String> {
        val raw = request("public_chat/typing.json") ?: return emptySet()
        if (raw.trim() == "null") return emptySet()
        val now = System.currentTimeMillis()
        val result = mutableSetOf<String>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (k == myUid) continue
                val ts = obj.optLong(k, 0L)
                if (now - ts < 8_000L) result.add(k)
            }
        } catch (_: Exception) {
        }
        return result
    }

    suspend fun fetchReads(): Map<String, Long> {
        val raw = request("public_chat/reads.json") ?: return emptyMap()
        if (raw.trim() == "null") return emptyMap()
        val map = mutableMapOf<String, Long>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optLong(k, 0L)
            }
        } catch (_: Exception) {
        }
        return map
    }

    suspend fun fetchPinned(): PinnedMessage? {
        val raw = request("public_chat/pinned.json") ?: return null
        if (raw.trim() == "null") return null
        return try {
            val obj = JSONObject(raw)
            PinnedMessage(
                fbKey = obj.optString("fbKey", ""),
                text = obj.optString("text", ""),
                from = obj.optString("from", "")
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun setPinned(pin: PinnedMessage?) {
        if (pin == null) {
            request("public_chat/pinned.json", "DELETE")
        } else {
            val obj = JSONObject().apply {
                put("fbKey", pin.fbKey)
                put("text", pin.text.take(200))
                put("from", pin.from)
            }
            request("public_chat/pinned.json", "PUT", obj.toString())
        }
    }

    suspend fun fetchMessages(): List<ChatMessage> {
        val raw = request("public_chat/messages.json") ?: return emptyList()
        if (raw.trim() == "null") return emptyList()
        val now = System.currentTimeMillis()
        val list = mutableListOf<ChatMessage>()
        try {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val fbKey = keys.next()
                val encObj = root.optJSONObject(fbKey) ?: continue
                val dec = BondCrypto.decryptJson(encObj) ?: continue

                val expiresAt = dec.optLong("expiresAt", 0L)
                if (expiresAt in 1..now) continue

                val reactions = mutableMapOf<String, String>()
                val rObj = encObj.optJSONObject("reactions") ?: dec.optJSONObject("reactions")
                if (rObj != null) {
                    val rKeys = rObj.keys()
                    while (rKeys.hasNext()) {
                        val rk = rKeys.next()
                        val rv = rObj.optString(rk, "")
                        if (rv.isNotEmpty()) reactions[rk] = rv
                    }
                }

                list.add(
                    ChatMessage(
                        fbKey = fbKey,
                        from = dec.optString("from", ""),
                        senderName = dec.optString("senderName", ""),
                        text = dec.optString("text", ""),
                        time = dec.optLong("time", 0L),
                        type = dec.optString("type", "text"),
                        mediaData = dec.optString("mediaData", "").ifEmpty {
                            dec.optString("image", "").ifEmpty { dec.optString("audio", "") }
                        }.ifEmpty { null },
                        replyToKey = dec.optString("replyToKey", "").ifEmpty { null },
                        replyToText = dec.optString("replyToText", "").ifEmpty { null },
                        edited = dec.optBoolean("edited", false),
                        expiresAt = expiresAt,
                        reactions = reactions,
                        audioDurationMs = dec.optLong("audioDurationMs", 0L)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list.sortedBy { it.time }
    }

    suspend fun sendMessage(msg: ChatMessage): Boolean {
        val plain = JSONObject().apply {
            put("from", msg.from)
            put("senderName", msg.senderName)
            put("text", msg.text)
            put("time", msg.time)
            put("type", msg.type)
            if (msg.mediaData != null) put("mediaData", msg.mediaData)
            if (msg.replyToKey != null) put("replyToKey", msg.replyToKey)
            if (msg.replyToText != null) put("replyToText", msg.replyToText)
            if (msg.edited) put("edited", true)
            if (msg.expiresAt > 0L) put("expiresAt", msg.expiresAt)
            if (msg.audioDurationMs > 0L) put("audioDurationMs", msg.audioDurationMs)
        }
        val enc = BondCrypto.encryptJson(plain)
        val res = request("public_chat/messages.json", "POST", enc.toString()) ?: return false
        val activity = JSONObject().apply {
            put("time", msg.time)
            put("from", msg.from)
        }
        request("public_chat/last_activity.json", "PUT", activity.toString())
        notifyWorker(msg.from, if (msg.type == "audio") "audio" else "msg")
        return res.isNotEmpty()
    }

    suspend fun saveFcmToken(uid: String, token: String) {
        if (uid.isBlank() || token.isBlank()) return
        request("public_chat/fcm_tokens/${encPath(uid)}.json", "PUT", JSONObject.quote(token))
    }

    suspend fun notifyWorker(fromId: String, kind: String) = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val payload = JSONObject().apply {
                put("fromId", fromId)
                put("kind", kind)
            }.toString()
            val url = URL("https://xo-notifyxo-notify.sa3d324.workers.dev")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8_000
                readTimeout = 8_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(payload) }
            }
            conn.responseCode
        } catch (_: Exception) {
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun editMessage(msg: ChatMessage, newText: String): Boolean {
        val plain = JSONObject().apply {
            put("from", msg.from)
            put("senderName", msg.senderName)
            put("text", newText)
            put("time", msg.time)
            put("type", msg.type)
            if (msg.mediaData != null) put("mediaData", msg.mediaData)
            if (msg.replyToKey != null) put("replyToKey", msg.replyToKey)
            if (msg.replyToText != null) put("replyToText", msg.replyToText)
            put("edited", true)
            if (msg.expiresAt > 0L) put("expiresAt", msg.expiresAt)
        }
        val enc = BondCrypto.encryptJson(plain)
        return request("public_chat/messages/${encPath(msg.fbKey)}.json", "PUT", enc.toString()) != null
    }

    suspend fun deleteMessage(fbKey: String): Boolean =
        request("public_chat/messages/${encPath(fbKey)}.json", "DELETE") != null

    suspend fun setReaction(fbKey: String, uid: String, emoji: String?) {
        val path = "public_chat/messages/${encPath(fbKey)}/reactions/${encPath(uid)}.json"
        if (emoji.isNullOrEmpty()) {
            request(path, "DELETE")
        } else {
            request(path, "PUT", JSONObject.quote(emoji))
        }
    }

    suspend fun fetchCallState(): JSONObject? {
        val raw = request("public_chat/call.json") ?: return null
        if (raw.trim() == "null") return null
        return try { JSONObject(raw) } catch (_: Exception) { null }
    }

    suspend fun startCallSignal(fromUid: String, fromName: String) {
        val obj = JSONObject().apply {
            put("from", fromUid)
            put("name", fromName)
            put("status", "ringing")
            put("time", System.currentTimeMillis())
        }
        request("public_chat/call.json", "PUT", obj.toString())
        notifyWorker(fromUid, "call")
    }

    suspend fun endCallSignal() {
        request("public_chat/call.json", "DELETE")
        request("public_chat/rtc.json", "DELETE")
    }
}
