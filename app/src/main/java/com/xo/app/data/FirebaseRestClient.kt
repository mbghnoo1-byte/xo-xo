package com.xo.app.data

import com.xo.app.crypto.BondCrypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.spec.SecretKeySpec

object FirebaseRestClient {
    const val DB_ENDPOINT = "https://shatwhme-default-rtdb.firebaseio.com"
    private const val TIMEOUT_MS = 12_000
    private const val NOTIFY_COOLDOWN_MS = 25_000L
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val decryptedMessageCache = ConcurrentHashMap<String, Pair<String, ChatMessage>>()
    private val lastNotifyByRoom = ConcurrentHashMap<String, Long>()

    @Volatile
    var lastError: String? = null
        private set

    @Volatile
    var lastHttpCode: Int = 0
        private set

    private fun encPath(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun roomBase(roomId: String): String = "rooms/${encPath(roomId)}"

    private suspend fun request(
        path: String,
        method: String = "GET",
        body: String? = null
    ): String? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("$DB_ENDPOINT/$path")
            conn = (url.openConnection() as HttpURLConnection).apply {
                if (method == "PATCH") {
                    try {
                        requestMethod = "PATCH"
                    } catch (_: java.net.ProtocolException) {
                        requestMethod = "POST"
                        setRequestProperty("X-HTTP-Method-Override", "PATCH")
                    }
                } else {
                    requestMethod = method
                }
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
            lastHttpCode = code
            if (code in 200..299) {
                lastError = null
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            } else {
                val errBody = try {
                    conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }?.take(120) ?: ""
                } catch (_: Exception) {
                    ""
                }
                lastError = "HTTP $code ${errBody.trim()}".trim()
                null
            }
        } catch (e: Exception) {
            lastHttpCode = -1
            lastError = "${e.javaClass.simpleName}: ${e.localizedMessage ?: "Network error"}"
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun getOrCreateRoomMeta(roomId: String, pin: String, myUid: String): RoomMeta? {
        val raw = request("${roomBase(roomId)}/meta.json")
            ?: return null // Network or HTTP error — NEVER generate/overwrite salt!

        val trimmed = raw.trim()
        if (trimmed != "null" && trimmed.isNotEmpty()) {
            return try {
                val obj = JSONObject(trimmed)
                val ownerId = obj.optString("ownerId", "")
                val salt = obj.optString("salt", "")
                val adminKey = obj.optJSONObject("adminKey")
                val nameEnc = obj.optJSONObject("nameEnc")
                val createdAt = obj.optLong("createdAt", 0L)
                if (salt.isBlank()) {
                    lastError = "Corrupt room metadata (missing salt)"
                    return null
                }
                if (adminKey == null) {
                    val key = BondCrypto.deriveRoomKey(pin, salt)
                    val wrapped = BondCrypto.wrapRoomKeyForAdmin(key)
                    request("${roomBase(roomId)}/meta/adminKey.json", "PUT", wrapped.toString())
                    RoomMeta(
                        ownerId = ownerId.ifBlank { myUid },
                        salt = salt,
                        adminKey = wrapped,
                        nameEnc = nameEnc,
                        createdAt = createdAt
                    )
                } else {
                    RoomMeta(
                        ownerId = ownerId,
                        salt = salt,
                        adminKey = adminKey,
                        nameEnc = nameEnc,
                        createdAt = createdAt
                    )
                }
            } catch (e: Exception) {
                lastError = "Invalid room meta JSON: ${e.localizedMessage ?: e.javaClass.simpleName}"
                null
            }
        }

        // Only reach here when Firebase explicitly returned HTTP 200 with body == "null"
        if (lastHttpCode != 200) {
            lastError = lastError ?: "HTTP $lastHttpCode"
            return null
        }

        val salt = BondCrypto.generateSaltB64()
        val roomKey = BondCrypto.deriveRoomKey(pin, salt)
        val adminKey = BondCrypto.wrapRoomKeyForAdmin(roomKey)
        val createdAt = System.currentTimeMillis()
        val metaObj = JSONObject().apply {
            put("ownerId", myUid)
            put("salt", salt)
            put("adminKey", adminKey)
            put("createdAt", createdAt)
        }
        val putRes = request("${roomBase(roomId)}/meta.json", "PUT", metaObj.toString())
            ?: return null
        if (putRes.isBlank()) return null
        return RoomMeta(
            ownerId = myUid,
            salt = salt,
            adminKey = adminKey,
            nameEnc = null,
            createdAt = createdAt
        )
    }

    enum class RoomActionStatus { SUCCESS, ALREADY_EXISTS, NOT_FOUND, BANNED, NETWORK_ERROR }

    data class RoomActionResult(
        val status: RoomActionStatus,
        val meta: RoomMeta? = null,
        val roomName: String = "",
        val error: String? = null
    )

    suspend fun createRoomWithMeta(
        roomId: String,
        pin: String,
        myUid: String,
        roomName: String
    ): RoomActionResult {
        val raw = request("${roomBase(roomId)}/meta.json")
            ?: return RoomActionResult(RoomActionStatus.NETWORK_ERROR, error = lastError ?: "Network error")
        val trimmed = raw.trim()
        if (trimmed != "null" && trimmed.isNotEmpty()) {
            return RoomActionResult(RoomActionStatus.ALREADY_EXISTS)
        }
        if (lastHttpCode != 200) {
            return RoomActionResult(RoomActionStatus.NETWORK_ERROR, error = lastError ?: "HTTP $lastHttpCode")
        }
        val salt = BondCrypto.generateSaltB64()
        val roomKey = BondCrypto.deriveRoomKey(pin, salt)
        val adminKey = BondCrypto.wrapRoomKeyForAdmin(roomKey)
        val nameEnc = BondCrypto.encryptJsonWithKey(JSONObject().apply { put("name", roomName.trim()) }, roomKey)
        val createdAt = System.currentTimeMillis()
        val metaObj = JSONObject().apply {
            put("ownerId", myUid)
            put("salt", salt)
            put("adminKey", adminKey)
            put("nameEnc", nameEnc)
            put("createdAt", createdAt)
        }
        val putRes = request("${roomBase(roomId)}/meta.json", "PUT", metaObj.toString())
            ?: return RoomActionResult(RoomActionStatus.NETWORK_ERROR, error = lastError ?: "Failed to create room")
        if (putRes.isBlank()) {
            return RoomActionResult(RoomActionStatus.NETWORK_ERROR, error = "Empty response")
        }
        return RoomActionResult(
            status = RoomActionStatus.SUCCESS,
            meta = RoomMeta(myUid, salt, adminKey, nameEnc, createdAt),
            roomName = roomName.trim()
        )
    }

    suspend fun joinRoomCheck(roomId: String, pin: String, myUid: String): RoomActionResult {
        val raw = request("${roomBase(roomId)}/meta.json")
            ?: return RoomActionResult(RoomActionStatus.NETWORK_ERROR, error = lastError ?: "Network error")
        val trimmed = raw.trim()
        if (trimmed == "null" || trimmed.isEmpty()) {
            return if (lastHttpCode == 200) {
                RoomActionResult(RoomActionStatus.NOT_FOUND)
            } else {
                RoomActionResult(RoomActionStatus.NETWORK_ERROR, error = lastError ?: "HTTP $lastHttpCode")
            }
        }
        val obj = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            return RoomActionResult(RoomActionStatus.NETWORK_ERROR, error = e.localizedMessage ?: "Invalid room meta")
        }
        val ownerId = obj.optString("ownerId", "")
        val salt = obj.optString("salt", "")
        val adminKey = obj.optJSONObject("adminKey")
        val nameEnc = obj.optJSONObject("nameEnc")
        val createdAt = obj.optLong("createdAt", 0L)
        if (salt.isBlank()) {
            return RoomActionResult(RoomActionStatus.NETWORK_ERROR, error = "Corrupt room metadata")
        }

        val bannedRaw = request("${roomBase(roomId)}/banned/${encPath(myUid)}.json")
        if (bannedRaw != null && bannedRaw.trim() == "true") {
            return RoomActionResult(RoomActionStatus.BANNED)
        }

        val roomKey = BondCrypto.deriveRoomKey(pin, salt)
        val decryptedName = if (nameEnc != null) {
            BondCrypto.decryptJsonWithKey(nameEnc, roomKey)?.optString("name", "")?.ifBlank { null }
        } else null

        if (adminKey == null) {
            val wrapped = BondCrypto.wrapRoomKeyForAdmin(roomKey)
            request("${roomBase(roomId)}/meta/adminKey.json", "PUT", wrapped.toString())
        }

        return RoomActionResult(
            status = RoomActionStatus.SUCCESS,
            meta = RoomMeta(ownerId, salt, adminKey, nameEnc, createdAt),
            roomName = decryptedName ?: ""
        )
    }

    suspend fun updateRoomNamePatch(roomId: String, nameEnc: JSONObject): Boolean {
        val body = JSONObject().apply {
            put("nameEnc", nameEnc)
        }.toString()
        return request("${roomBase(roomId)}/meta.json", "PATCH", body) != null
    }

    suspend fun putRoomAvatarEnc(roomId: String, avatarEnc: JSONObject): Boolean =
        request("${roomBase(roomId)}/avatarEnc.json", "PUT", avatarEnc.toString()) != null

    suspend fun fetchRoomAvatarWithKey(roomId: String, key: SecretKeySpec): String? {
        val raw = request("${roomBase(roomId)}/avatarEnc.json") ?: return null
        val trimmed = raw.trim()
        if (trimmed == "null" || trimmed.isEmpty()) return null
        return try {
            val encObj = JSONObject(trimmed)
            val dec = BondCrypto.decryptJsonWithKey(encObj, key) ?: return null
            dec.optString("avatar", "").ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchBannedUsers(roomId: String): Set<String> {
        val raw = request("${roomBase(roomId)}/banned.json") ?: return emptySet()
        if (raw.trim() == "null") return emptySet()
        val set = mutableSetOf<String>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (obj.optBoolean(k, true)) set.add(k)
            }
        } catch (_: Exception) {
        }
        return set
    }

    suspend fun banUser(roomId: String, uid: String): Boolean {
        request("${roomBase(roomId)}/presence/${encPath(uid)}.json", "DELETE")
        request("${roomBase(roomId)}/typing/${encPath(uid)}.json", "DELETE")
        request("${roomBase(roomId)}/fcm_tokens/${encPath(uid)}.json", "DELETE")
        return request("${roomBase(roomId)}/banned/${encPath(uid)}.json", "PUT", "true") != null
    }

    suspend fun kickAndBanUser(roomId: String, targetUid: String): Boolean = banUser(roomId, targetUid)

    suspend fun unbanUser(roomId: String, uid: String): Boolean =
        request("${roomBase(roomId)}/banned/${encPath(uid)}.json", "DELETE") != null

    suspend fun removeFcmToken(uid: String, roomId: String): Boolean {
        if (uid.isBlank() || roomId.isBlank()) return false
        return request("${roomBase(roomId)}/fcm_tokens/${encPath(uid)}.json", "DELETE") != null
    }

    suspend fun deleteRoom(roomId: String): Boolean =
        request("${roomBase(roomId)}.json", "DELETE") != null

    suspend fun cleanupLegacyPublicChat(): Boolean =
        request("public_chat.json", "DELETE") != null

    suspend fun fetchAllRooms(): List<AdminRoomSummary> {
        val raw = request("rooms.json") ?: return emptyList()
        if (raw.trim() == "null") return emptyList()
        val now = System.currentTimeMillis()
        val list = mutableListOf<AdminRoomSummary>()
        try {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val roomId = keys.next()
                val roomObj = root.optJSONObject(roomId) ?: continue
                val msgsObj = roomObj.optJSONObject("messages")
                val msgCount = msgsObj?.length() ?: 0
                val memberCount = roomObj.optJSONObject("users")?.length() ?: 0
                val lastActObj = roomObj.optJSONObject("last_activity")
                val lastActivity = lastActObj?.optLong("time", 0L)
                    ?: roomObj.optLong("last_activity", 0L)
                val meta = roomObj.optJSONObject("meta")
                val ownerId = meta?.optString("ownerId", "") ?: ""
                val createdAt = meta?.optLong("createdAt", 0L) ?: 0L
                val adminKey = meta?.optJSONObject("adminKey")

                var imageCount = 0
                var audioCount = 0
                var ownerName = ""
                val unwrappedKey = BondCrypto.unwrapRoomKeyForAdmin(adminKey)
                if (unwrappedKey != null && msgsObj != null) {
                    val mKeys = msgsObj.keys()
                    while (mKeys.hasNext()) {
                        val mk = mKeys.next()
                        val enc = msgsObj.optJSONObject(mk) ?: continue
                        val dec = BondCrypto.decryptJsonWithKey(enc, unwrappedKey) ?: continue
                        when (dec.optString("type", "text")) {
                            "image" -> imageCount++
                            "audio" -> audioCount++
                        }
                    }
                }
                if (unwrappedKey != null && ownerId.isNotBlank()) {
                    val ownerEnc = roomObj.optJSONObject("users")?.optJSONObject(ownerId)
                    val ownerDec = BondCrypto.decryptJsonWithKey(ownerEnc, unwrappedKey)
                    ownerName = ownerDec?.optString("name", "") ?: ""
                }

                var activeNow = false
                val presObj = roomObj.optJSONObject("presence")
                if (presObj != null) {
                    val pKeys = presObj.keys()
                    while (pKeys.hasNext()) {
                        val pk = pKeys.next()
                        if (now - presObj.optLong(pk, 0L) < 45_000L) {
                            activeNow = true
                            break
                        }
                    }
                }

                list.add(
                    AdminRoomSummary(
                        roomId = roomId,
                        messageCount = msgCount,
                        imageCount = imageCount,
                        audioCount = audioCount,
                        memberCount = memberCount,
                        lastActivity = lastActivity,
                        createdAt = createdAt,
                        ownerId = ownerId,
                        ownerName = ownerName,
                        activeNow = activeNow,
                        adminKey = adminKey
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list.sortedByDescending { it.lastActivity }
    }

    suspend fun getLastActivity(roomId: String): Long {
        if (roomId.isBlank()) return 0L
        val raw = request("${roomBase(roomId)}/last_activity.json") ?: return 0L
        return try {
            val trimmed = raw.trim()
            if (trimmed == "null" || trimmed.isEmpty()) 0L
            else if (trimmed.startsWith("{")) {
                JSONObject(trimmed).optLong("time", JSONObject(trimmed).optLong("ts", 0L))
            } else trimmed.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    suspend fun pingPresence(uid: String, roomId: String) {
        if (roomId.isBlank()) return
        request("${roomBase(roomId)}/presence/${encPath(uid)}.json", "PUT", System.currentTimeMillis().toString())
    }

    suspend fun pingReadReceipt(uid: String, roomId: String) {
        if (roomId.isBlank()) return
        request("${roomBase(roomId)}/reads/${encPath(uid)}.json", "PUT", System.currentTimeMillis().toString())
    }

    suspend fun setTyping(uid: String, isTyping: Boolean, roomId: String) {
        if (roomId.isBlank()) return
        val path = "${roomBase(roomId)}/typing/${encPath(uid)}.json"
        if (isTyping) request(path, "PUT", System.currentTimeMillis().toString())
        else request(path, "DELETE")
    }

    suspend fun upsertUserWithKey(
        uid: String,
        name: String,
        bio: String,
        avatar: String?,
        roomId: String,
        key: SecretKeySpec
    ) {
        val plain = JSONObject().apply {
            put("name", name.take(40))
            put("bio", bio.take(120))
            if (!avatar.isNullOrBlank()) put("avatar", avatar)
            put("lastSeen", System.currentTimeMillis())
        }
        val enc = BondCrypto.encryptJsonWithKey(plain, key)
        request("${roomBase(roomId)}/users/${encPath(uid)}.json", "PUT", enc.toString())
    }

    suspend fun fetchUsersWithKey(roomId: String, key: SecretKeySpec): Map<String, ChatUser> {
        val raw = request("${roomBase(roomId)}/users.json") ?: return emptyMap()
        if (raw.trim() == "null") return emptyMap()
        val result = mutableMapOf<String, ChatUser>()
        try {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val uid = keys.next()
                val encObj = root.optJSONObject(uid) ?: continue
                val dec = BondCrypto.decryptJsonWithKey(encObj, key) ?: continue
                result[uid] = ChatUser(
                    uid = uid,
                    name = dec.optString("name", "User"),
                    bio = dec.optString("bio", ""),
                    avatar = dec.optString("avatar", "").ifBlank { null },
                    lastSeen = dec.optLong("lastSeen", 0L)
                )
            }
        } catch (_: Exception) {
        }
        return result
    }

    suspend fun fetchPresence(roomId: String): Map<String, Long> {
        val raw = request("${roomBase(roomId)}/presence.json") ?: return emptyMap()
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

    suspend fun fetchTyping(myUid: String, roomId: String): Set<String> {
        val raw = request("${roomBase(roomId)}/typing.json") ?: return emptySet()
        if (raw.trim() == "null") return emptySet()
        val now = System.currentTimeMillis()
        val result = mutableSetOf<String>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (k == myUid) continue
                if (now - obj.optLong(k, 0L) < 8_000L) result.add(k)
            }
        } catch (_: Exception) {
        }
        return result
    }

    suspend fun fetchReads(roomId: String): Map<String, Long> {
        val raw = request("${roomBase(roomId)}/reads.json") ?: return emptyMap()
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

    suspend fun fetchPinnedWithKey(roomId: String, key: SecretKeySpec): PinnedMessage? {
        val raw = request("${roomBase(roomId)}/pinned.json") ?: return null
        if (raw.trim() == "null") return null
        return try {
            val obj = JSONObject(raw)
            val fbKey = obj.optString("fbKey", "")
            val from = obj.optString("from", "")
            val textEnc = obj.optJSONObject("textEnc")
            val text = if (textEnc != null) {
                BondCrypto.decryptJsonWithKey(textEnc, key)?.optString("text", "") ?: ""
            } else {
                obj.optString("text", "")
            }
            if (text.isBlank()) null else PinnedMessage(fbKey, text, from)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun setPinnedWithKey(pin: PinnedMessage?, roomId: String, key: SecretKeySpec): Boolean {
        val path = "${roomBase(roomId)}/pinned.json"
        return if (pin == null) {
            request(path, "DELETE") != null
        } else {
            val textEnc = BondCrypto.encryptJsonWithKey(
                JSONObject().apply { put("text", pin.text.take(200)) },
                key
            )
            val obj = JSONObject().apply {
                put("fbKey", pin.fbKey)
                put("from", pin.from)
                put("textEnc", textEnc)
            }
            request(path, "PUT", obj.toString()) != null
        }
    }

    suspend fun fetchMessagesWithKey(roomId: String, key: SecretKeySpec): List<ChatMessage> =
        fetchMessagesDetailedWithKey(roomId, key).messages

    suspend fun fetchMessagesDetailedWithKey(roomId: String, key: SecretKeySpec): MessagesFetchResult {
        val raw = request("${roomBase(roomId)}/messages.json")
            ?: return MessagesFetchResult(
                messages = emptyList(),
                error = lastError ?: "Failed to fetch messages (HTTP $lastHttpCode)"
            )
        if (raw.trim() == "null") {
            return MessagesFetchResult(messages = emptyList(), error = null)
        }
        val now = System.currentTimeMillis()
        val list = mutableListOf<ChatMessage>()
        var decryptFails = 0
        var lastDecErr: String? = null
        try {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val fbKey = keys.next()
                val encObj = root.optJSONObject(fbKey) ?: continue
                val cacheKey = "$roomId::$fbKey"
                val rObj = encObj.optJSONObject("reactions")
                val voOpenedFlag = encObj.optBoolean("voOpened", false)
                val signature = "${encObj.optString("iv", "")}:${encObj.optString("ct", "")}:$voOpenedFlag:${rObj?.toString() ?: ""}"
                val cached = decryptedMessageCache[cacheKey]
                if (cached != null && cached.first == signature) {
                    val msg = cached.second
                    if (msg.expiresAt in 1..now) continue
                    list.add(msg)
                    continue
                }

                val dec = BondCrypto.decryptJsonWithKey(encObj, key)
                if (dec == null) {
                    decryptFails++
                    lastDecErr = BondCrypto.lastDecryptError
                    continue
                }

                val expiresAt = dec.optLong("expiresAt", 0L)
                if (expiresAt in 1..now) continue

                val reactions = mutableMapOf<String, String>()
                val effectiveRObj = rObj ?: dec.optJSONObject("reactions")
                if (effectiveRObj != null) {
                    val rKeys = effectiveRObj.keys()
                    while (rKeys.hasNext()) {
                        val rk = rKeys.next()
                        val rv = effectiveRObj.optString(rk, "")
                        if (rv.isNotEmpty()) reactions[rk] = rv
                    }
                }

                val viewOnceOpened = voOpenedFlag || dec.optBoolean("viewOnceOpened", false)
                val msg = ChatMessage(
                    fbKey = fbKey,
                    from = dec.optString("from", ""),
                    senderName = dec.optString("senderName", ""),
                    text = dec.optString("text", ""),
                    time = dec.optLong("time", 0L),
                    type = dec.optString("type", "text"),
                    mediaData = if (viewOnceOpened) null else dec.optString("mediaData", "").ifEmpty {
                        dec.optString("image", "").ifEmpty { dec.optString("audio", "") }
                    }.ifEmpty { null },
                    replyToKey = dec.optString("replyToKey", "").ifEmpty { null },
                    replyToText = dec.optString("replyToText", "").ifEmpty { null },
                    edited = dec.optBoolean("edited", false),
                    expiresAt = expiresAt,
                    reactions = reactions,
                    audioDurationMs = dec.optLong("audioDurationMs", 0L),
                    viewOnce = dec.optBoolean("viewOnce", false),
                    viewOnceSeconds = dec.optInt("viewOnceSeconds", 0),
                    viewOnceOpened = viewOnceOpened
                )
                decryptedMessageCache[cacheKey] = signature to msg
                list.add(msg)
            }
        } catch (e: Exception) {
            lastError = "Parse messages error: ${e.localizedMessage ?: e.javaClass.simpleName}"
            return MessagesFetchResult(
                messages = list.sortedBy { it.time },
                error = lastError,
                decryptFailCount = decryptFails,
                lastDecryptError = lastDecErr
            )
        }
        return MessagesFetchResult(
            messages = list.sortedBy { it.time },
            error = null,
            decryptFailCount = decryptFails,
            lastDecryptError = lastDecErr
        )
    }

    suspend fun sendMessageWithKey(
        msg: ChatMessage,
        roomId: String,
        key: SecretKeySpec,
        isStealthAdmin: Boolean = false
    ): Boolean {
        return try {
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
                if (msg.viewOnce) put("viewOnce", true)
                if (msg.viewOnceSeconds > 0) put("viewOnceSeconds", msg.viewOnceSeconds)
                if (msg.viewOnceOpened) put("viewOnceOpened", true)
            }
            val enc = BondCrypto.encryptJsonWithKey(plain, key)
            val res = request("${roomBase(roomId)}/messages.json", "POST", enc.toString()) ?: return false
            if (res.isEmpty()) return false
            backgroundScope.launch {
                val activity = JSONObject().apply {
                    put("time", msg.time)
                    put("from", msg.from)
                }
                request("${roomBase(roomId)}/last_activity.json", "PUT", activity.toString())
                if (!isStealthAdmin) {
                    notifyWorker(msg.from, if (msg.type == "audio") "audio" else "msg", roomId)
                }
            }
            true
        } catch (e: Exception) {
            lastError = e.localizedMessage ?: e.javaClass.simpleName
            false
        }
    }

    suspend fun markViewOnceOpened(msg: ChatMessage, roomId: String, key: SecretKeySpec): Boolean {
        return try {
            val plain = JSONObject().apply {
                put("from", msg.from)
                put("senderName", msg.senderName)
                put("text", msg.text)
                put("time", msg.time)
                put("type", msg.type)
                put("viewOnce", true)
                put("viewOnceSeconds", msg.viewOnceSeconds)
                put("viewOnceOpened", true)
            }
            val enc = BondCrypto.encryptJsonWithKey(plain, key).apply {
                put("voOpened", true)
            }
            request("${roomBase(roomId)}/messages/${encPath(msg.fbKey)}.json", "PUT", enc.toString()) != null
        } catch (e: Exception) {
            lastError = e.localizedMessage ?: e.javaClass.simpleName
            false
        }
    }

    suspend fun saveFcmToken(uid: String, token: String, roomId: String) {
        if (uid.isBlank() || token.isBlank() || roomId.isBlank()) return
        request("${roomBase(roomId)}/fcm_tokens/${encPath(uid)}.json", "PUT", JSONObject.quote(token))
    }

    suspend fun notifyWorker(fromId: String, kind: String, roomId: String = "") = withContext(Dispatchers.IO) {
        if (fromId.isBlank() || roomId.isBlank()) return@withContext
        val throttleKey = roomId
        val now = System.currentTimeMillis()
        val last = lastNotifyByRoom[throttleKey] ?: 0L
        if (now - last < NOTIFY_COOLDOWN_MS) return@withContext

        var conn: HttpURLConnection? = null
        try {
            val payload = JSONObject().apply {
                put("fromId", fromId)
                put("kind", kind)
                if (roomId.isNotBlank()) put("roomId", roomId)
            }.toString()
            val url = URL("https://xo-notifyxo-notify.sa3d324.workers.dev")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 4_000
                readTimeout = 4_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(payload) }
            }
            val code = conn.responseCode
            if (code in 200..299) {
                lastNotifyByRoom[throttleKey] = System.currentTimeMillis()
            }
        } catch (_: Exception) {
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun editMessageWithKey(msg: ChatMessage, newText: String, roomId: String, key: SecretKeySpec): Boolean {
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
        val enc = BondCrypto.encryptJsonWithKey(plain, key)
        return request("${roomBase(roomId)}/messages/${encPath(msg.fbKey)}.json", "PUT", enc.toString()) != null
    }

    suspend fun deleteMessage(fbKey: String, roomId: String): Boolean =
        request("${roomBase(roomId)}/messages/${encPath(fbKey)}.json", "DELETE") != null

    suspend fun clearAllMessages(roomId: String): Boolean {
        request("${roomBase(roomId)}/pinned.json", "DELETE")
        return request("${roomBase(roomId)}/messages.json", "DELETE") != null
    }

    suspend fun setReaction(fbKey: String, uid: String, emoji: String?, roomId: String) {
        val path = "${roomBase(roomId)}/messages/${encPath(fbKey)}/reactions/${encPath(uid)}.json"
        if (emoji.isNullOrEmpty()) request(path, "DELETE")
        else request(path, "PUT", JSONObject.quote(emoji))
    }

    suspend fun fetchCallState(roomId: String): JSONObject? {
        val rtc = fetchRtcState(roomId)
        if (rtc != null && rtc.optString("callId", "").isNotBlank()) return rtc
        val raw = request("${roomBase(roomId)}/call.json") ?: return null
        if (raw.trim() == "null") return null
        return try { JSONObject(raw) } catch (_: Exception) { null }
    }

    suspend fun fetchRtcState(roomId: String): JSONObject? {
        val raw = request("${roomBase(roomId)}/rtc.json") ?: return null
        if (raw.trim() == "null") return null
        return try { JSONObject(raw) } catch (_: Exception) { null }
    }

    suspend fun putRtcCallStart(
        roomId: String,
        callId: String,
        fromUid: String,
        fromName: String,
        offer: JSONObject
    ): Boolean {
        val now = System.currentTimeMillis()
        val rtcObj = JSONObject().apply {
            put("callId", callId)
            put("from", fromUid)
            put("name", fromName)
            put("status", "ringing")
            put("createdAt", now)
            put("endedAt", 0L)
            put("offer", offer)
        }
        val ok = request("${roomBase(roomId)}/rtc.json", "PUT", rtcObj.toString()) != null
        if (ok) {
            val callObj = JSONObject().apply {
                put("callId", callId)
                put("from", fromUid)
                put("name", fromName)
                put("status", "ringing")
                put("createdAt", now)
                put("ts", now)
                put("time", now)
            }
            request("${roomBase(roomId)}/call.json", "PUT", callObj.toString())
            notifyWorker(fromUid, "call", roomId)
        }
        return ok
    }

    suspend fun patchRtcAccepted(roomId: String, callId: String, answer: JSONObject): Boolean {
        val rtcPatch = JSONObject().apply {
            put("callId", callId)
            put("status", "accepted")
            put("answer", answer)
        }
        val ok = request("${roomBase(roomId)}/rtc.json", "PATCH", rtcPatch.toString()) != null
        if (ok) {
            val callPatch = JSONObject().apply {
                put("status", "accepted")
            }
            request("${roomBase(roomId)}/call.json", "PATCH", callPatch.toString())
        }
        return ok
    }

    suspend fun patchRtcEnded(roomId: String, callId: String? = null): Boolean {
        val now = System.currentTimeMillis()
        val rtcPatch = JSONObject().apply {
            if (!callId.isNullOrBlank()) put("callId", callId)
            put("status", "ended")
            put("endedAt", now)
        }
        val ok = request("${roomBase(roomId)}/rtc.json", "PATCH", rtcPatch.toString()) != null
        val callPatch = JSONObject().apply {
            put("status", "ended")
            put("endedAt", now)
        }
        request("${roomBase(roomId)}/call.json", "PATCH", callPatch.toString())
        return ok
    }

    suspend fun startCallSignal(fromUid: String, fromName: String, roomId: String): Boolean {
        val now = System.currentTimeMillis()
        val obj = JSONObject().apply {
            put("from", fromUid)
            put("name", fromName)
            put("status", "ringing")
            put("createdAt", now)
            put("ts", now)
            put("time", now)
        }
        val ok = request("${roomBase(roomId)}/call.json", "PUT", obj.toString()) != null
        if (ok) notifyWorker(fromUid, "call", roomId)
        return ok
    }

    suspend fun updateCallStatus(roomId: String, status: String) {
        request("${roomBase(roomId)}/call/status.json", "PUT", JSONObject.quote(status))
    }

    suspend fun endCallSignal(roomId: String) {
        patchRtcEnded(roomId, null)
    }

    suspend fun putRtcOffer(roomId: String, offer: JSONObject): Boolean =
        request("${roomBase(roomId)}/rtc/offer.json", "PUT", offer.toString()) != null

    suspend fun getRtcOffer(roomId: String): JSONObject? {
        val raw = request("${roomBase(roomId)}/rtc/offer.json") ?: return null
        if (raw.trim() == "null") return null
        return try { JSONObject(raw) } catch (_: Exception) { null }
    }

    suspend fun putRtcAnswer(roomId: String, answer: JSONObject): Boolean =
        request("${roomBase(roomId)}/rtc/answer.json", "PUT", answer.toString()) != null

    suspend fun getRtcAnswer(roomId: String): JSONObject? {
        val raw = request("${roomBase(roomId)}/rtc/answer.json") ?: return null
        if (raw.trim() == "null") return null
        return try { JSONObject(raw) } catch (_: Exception) { null }
    }

    suspend fun pushRtcCandidate(roomId: String, isCaller: Boolean, candidate: JSONObject): Boolean {
        val node = if (isCaller) "callerCandidates" else "calleeCandidates"
        return request("${roomBase(roomId)}/rtc/$node.json", "POST", candidate.toString()) != null
    }

    suspend fun fetchRtcCandidates(roomId: String, fromCaller: Boolean): Map<String, JSONObject> {
        val node = if (fromCaller) "callerCandidates" else "calleeCandidates"
        val raw = request("${roomBase(roomId)}/rtc/$node.json") ?: return emptyMap()
        if (raw.trim() == "null") return emptyMap()
        val result = mutableMapOf<String, JSONObject>()
        try {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                root.optJSONObject(k)?.let { result[k] = it }
            }
        } catch (_: Exception) {
        }
        return result
    }

    // === Encrypted Account System (accounts/{usernameNormalized}.json) ===

    enum class AccountAuthStatus { SUCCESS, ALREADY_EXISTS, NOT_FOUND, WRONG_PASSWORD, NETWORK_ERROR }

    data class AccountAuthResult(
        val status: AccountAuthStatus,
        val uid: String = "",
        val displayName: String = "",
        val avatar: String? = null,
        val savedRooms: List<SavedRoom> = emptyList(),
        val profileKey: SecretKeySpec? = null,
        val error: String? = null
    )

    private fun serializeSavedRooms(rooms: List<SavedRoom>): JSONObject {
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
        return JSONObject().apply { put("rooms", arr) }
    }

    private fun deserializeSavedRooms(obj: JSONObject?): List<SavedRoom> {
        if (obj == null) return emptyList()
        val arr = obj.optJSONArray("rooms") ?: return emptyList()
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
        return list.sortedByDescending { it.lastTimestamp }
    }

    suspend fun registerAccount(
        usernameNormalized: String,
        password: String,
        uid: String,
        displayName: String,
        avatarBase64: String? = null,
        savedRooms: List<SavedRoom> = emptyList()
    ): AccountAuthResult {
        val checkRaw = request("accounts/${encPath(usernameNormalized)}.json")
            ?: return AccountAuthResult(AccountAuthStatus.NETWORK_ERROR, error = lastError ?: "Network error")
        val trimmed = checkRaw.trim()
        if (lastHttpCode != 200) {
            return AccountAuthResult(AccountAuthStatus.NETWORK_ERROR, error = lastError ?: "HTTP $lastHttpCode")
        }
        if (trimmed != "null" && trimmed.isNotEmpty()) {
            return AccountAuthResult(AccountAuthStatus.ALREADY_EXISTS)
        }

        val salt = BondCrypto.generateSaltB64()
        val keys = BondCrypto.deriveAccountKeys(password, salt)
        val now = System.currentTimeMillis()
        val displayNameEnc = BondCrypto.encryptJsonWithKey(
            JSONObject().apply { put("name", displayName.trim().take(40)) },
            keys.profileKey
        )
        val savedRoomsEnc = BondCrypto.encryptJsonWithKey(serializeSavedRooms(savedRooms), keys.profileKey)
        val payload = JSONObject().apply {
            put("uid", uid)
            put("salt", salt)
            put("passwordHash", keys.passwordHash)
            put("createdAt", now)
            put("lastLoginAt", now)
            put("displayNameEnc", displayNameEnc)
            if (!avatarBase64.isNullOrBlank()) {
                val avatarEnc = BondCrypto.encryptJsonWithKey(
                    JSONObject().apply { put("avatar", avatarBase64) },
                    keys.profileKey
                )
                put("avatarEnc", avatarEnc)
            }
            put("savedRoomsEnc", savedRoomsEnc)
        }
        val putRes = request("accounts/${encPath(usernameNormalized)}.json", "PUT", payload.toString())
            ?: return AccountAuthResult(AccountAuthStatus.NETWORK_ERROR, error = lastError ?: "Failed to create account")
        if (putRes.isBlank()) {
            return AccountAuthResult(AccountAuthStatus.NETWORK_ERROR, error = "Empty response")
        }
        return AccountAuthResult(
            status = AccountAuthStatus.SUCCESS,
            uid = uid,
            displayName = displayName.trim().take(40),
            avatar = avatarBase64,
            savedRooms = savedRooms,
            profileKey = keys.profileKey
        )
    }

    suspend fun loginAccount(usernameNormalized: String, password: String): AccountAuthResult {
        val raw = request("accounts/${encPath(usernameNormalized)}.json")
            ?: return AccountAuthResult(AccountAuthStatus.NETWORK_ERROR, error = lastError ?: "Network error")
        val trimmed = raw.trim()
        if (lastHttpCode != 200) {
            return AccountAuthResult(AccountAuthStatus.NETWORK_ERROR, error = lastError ?: "HTTP $lastHttpCode")
        }
        if (trimmed == "null" || trimmed.isEmpty()) {
            return AccountAuthResult(AccountAuthStatus.NOT_FOUND)
        }
        return try {
            val obj = JSONObject(trimmed)
            val uid = obj.optString("uid", "")
            val salt = obj.optString("salt", "")
            val passwordHash = obj.optString("passwordHash", "")
            if (uid.isBlank() || salt.isBlank() || passwordHash.isBlank()) {
                return AccountAuthResult(AccountAuthStatus.NETWORK_ERROR, error = "Corrupt account data")
            }
            if (!BondCrypto.verifyPasswordHash(password, salt, passwordHash)) {
                return AccountAuthResult(AccountAuthStatus.WRONG_PASSWORD)
            }
            val keys = BondCrypto.deriveAccountKeys(password, salt)
            val displayName = BondCrypto.decryptJsonWithKey(obj.optJSONObject("displayNameEnc"), keys.profileKey)
                ?.optString("name", "")?.ifBlank { usernameNormalized } ?: usernameNormalized
            val avatar = obj.optJSONObject("avatarEnc")?.let {
                BondCrypto.decryptJsonWithKey(it, keys.profileKey)?.optString("avatar", "")?.ifBlank { null }
            }
            val rooms = deserializeSavedRooms(
                BondCrypto.decryptJsonWithKey(obj.optJSONObject("savedRoomsEnc"), keys.profileKey)
            )
            val patchObj = JSONObject().apply { put("lastLoginAt", System.currentTimeMillis()) }
            request("accounts/${encPath(usernameNormalized)}.json", "PATCH", patchObj.toString())

            AccountAuthResult(
                status = AccountAuthStatus.SUCCESS,
                uid = uid,
                displayName = displayName,
                avatar = avatar,
                savedRooms = rooms,
                profileKey = keys.profileKey
            )
        } catch (e: Exception) {
            AccountAuthResult(AccountAuthStatus.NETWORK_ERROR, error = e.localizedMessage ?: "Parse error")
        }
    }

    suspend fun patchAccountProfile(
        usernameNormalized: String,
        profileKey: SecretKeySpec,
        displayName: String,
        avatarBase64: String?
    ): Boolean {
        if (usernameNormalized.isBlank() || usernameNormalized == "1") return false
        val displayNameEnc = BondCrypto.encryptJsonWithKey(
            JSONObject().apply { put("name", displayName.trim().take(40)) },
            profileKey
        )
        val body = JSONObject().apply {
            put("displayNameEnc", displayNameEnc)
            if (!avatarBase64.isNullOrBlank()) {
                val avatarEnc = BondCrypto.encryptJsonWithKey(
                    JSONObject().apply { put("avatar", avatarBase64) },
                    profileKey
                )
                put("avatarEnc", avatarEnc)
            } else {
                put("avatarEnc", JSONObject.NULL)
            }
        }.toString()
        return request("accounts/${encPath(usernameNormalized)}.json", "PATCH", body) != null
    }

    suspend fun patchAccountSavedRooms(
        usernameNormalized: String,
        profileKey: SecretKeySpec,
        rooms: List<SavedRoom>
    ): Boolean {
        if (usernameNormalized.isBlank() || usernameNormalized == "1") return false
        val savedRoomsEnc = BondCrypto.encryptJsonWithKey(serializeSavedRooms(rooms), profileKey)
        val body = JSONObject().apply {
            put("savedRoomsEnc", savedRoomsEnc)
        }.toString()
        return request("accounts/${encPath(usernameNormalized)}.json", "PATCH", body) != null
    }

    // === Admin User '1' Account & Wipe Controls ===

    suspend fun fetchAllAccounts(): List<AdminAccountSummary> {
        val raw = request("accounts.json") ?: return emptyList()
        if (raw.trim() == "null" || raw.isBlank()) return emptyList()
        val list = mutableListOf<AdminAccountSummary>()
        try {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val uname = keys.next()
                if (uname == "1") continue
                val obj = root.optJSONObject(uname) ?: continue
                list.add(
                    AdminAccountSummary(
                        username = uname,
                        uid = obj.optString("uid", ""),
                        createdAt = obj.optLong("createdAt", 0L),
                        lastLoginAt = obj.optLong("lastLoginAt", 0L)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list.sortedByDescending { it.lastLoginAt }
    }

    suspend fun deleteAccount(usernameNormalized: String): Boolean {
        if (usernameNormalized == "1") return false
        return request("accounts/${encPath(usernameNormalized)}.json", "DELETE") != null
    }

    suspend fun deleteAllNormalAccounts(): Boolean {
        val accounts = fetchAllAccounts()
        var allOk = true
        for (acc in accounts) {
            if (acc.username != "1") {
                if (!deleteAccount(acc.username)) allOk = false
            }
        }
        return allOk
    }

    suspend fun deleteAllRooms(): Boolean =
        request("rooms.json", "DELETE") != null
}
