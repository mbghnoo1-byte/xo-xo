package com.xo.app.ui.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.xo.app.R
import com.xo.app.call.CallManager
import com.xo.app.call.CallState
import com.xo.app.crypto.BondCrypto
import com.xo.app.data.*
import com.xo.app.ui.components.AppleEmoji
import com.xo.app.ui.components.AppleEmojiMap
import com.xo.app.ui.components.AppleEmojiText
import com.xo.app.ui.theme.DesignTokens
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HiddenChatScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    roomName: String = "",
    isStealthAdmin: Boolean = false,
    onProtectedViewerChanged: (Boolean) -> Unit = {},
    onCallActiveChanged: (Boolean) -> Unit = {},
    onQuickHide: () -> Unit
) {
    BackHandler { onQuickHide() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val hazeState = remember { HazeState() }
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current

    val roomId = remember { prefs.currentRoomId }
    val roomPin = remember { prefs.currentRoomPin }
    val myUid = remember { prefs.uid }

    var themeId by remember { mutableStateOf(prefs.chatThemeId) }
    val palette = remember(themeId) { ChatThemePalette.fromId(themeId) }

    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var users by remember { mutableStateOf<Map<String, ChatUser>>(emptyMap()) }
    var presence by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var typingUids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var reads by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var pinned by remember { mutableStateOf<PinnedMessage?>(null) }
    var incomingCall by remember { mutableStateOf<JSONObject?>(null) }

    var input by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var viewingImageB64 by remember { mutableStateOf<String?>(null) }
    var viewingViewOnceMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var speakerOn by remember { mutableStateOf(false) }
    var micMuted by remember { mutableStateOf(false) }
    var callState by remember { mutableStateOf(CallState.IDLE) }
    var activeCallId by remember { mutableStateOf<String?>(null) }
    val dismissedCallIds = remember { mutableSetOf<String>() }
    val callActive = callState != CallState.IDLE
    val callConnected = callState == CallState.CONNECTED
    LaunchedEffect(callActive) {
        onCallActiveChanged(callActive)
    }
    DisposableEffect(Unit) {
        onDispose { onCallActiveChanged(false) }
    }
    var viewingProfile by remember { mutableStateOf<ChatUser?>(null) }

    var currentRoomName by remember(roomId) { mutableStateOf(roomName) }
    var roomAvatarB64 by remember(roomId) { mutableStateOf<String?>(null) }

    var roomError by remember { mutableStateOf<String?>(null) }
    var decryptFailCount by remember { mutableIntStateOf(0) }
    var lastDecryptErr by remember { mutableStateOf<String?>(null) }

    val callManager = remember(isArabic, isStealthAdmin) {
        CallManager(
            context = context,
            isArabic = isArabic,
            isStealthAdmin = isStealthAdmin,
            onError = { err ->
                scope.launch(Dispatchers.Main) {
                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                }
            },
            onStateChanged = { newState, newCallId ->
                scope.launch(Dispatchers.Main) {
                    callState = newState
                    activeCallId = if (newState == CallState.IDLE) null else newCallId
                    if (newState == CallState.IDLE) {
                        micMuted = false
                        speakerOn = false
                    }
                }
            }
        )
    }

    var showEmojiDrawer by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var showMyProfileDialog by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }
    var disappearSec by remember { mutableLongStateOf(prefs.disappearSeconds) }

    // Voice recording
    var isRecording by remember { mutableStateOf(false) }
    var recordStartMs by remember { mutableLongStateOf(0L) }
    var recordElapsedSec by remember { mutableIntStateOf(0) }
    var recorderRef by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFileRef by remember { mutableStateOf<File?>(null) }

    // Voice playback
    var playingKey by remember { mutableStateOf<String?>(null) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var playerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopAudioPlayback() {
        try {
            playerRef?.stop()
        } catch (_: Exception) {
        }
        try {
            playerRef?.release()
        } catch (_: Exception) {
        }
        playerRef = null
        playingKey = null
    }

    var roomKey by remember(roomId, roomPin) {
        mutableStateOf(com.xo.app.crypto.BondCrypto.getKeyForPin(roomPin))
    }
    var roomOwnerId by remember(roomId) { mutableStateOf("") }
    var roomSalt by remember(roomId) { mutableStateOf("") }
    var roomReady by remember(roomId) { mutableStateOf(false) }
    var bannedUids by remember(roomId) { mutableStateOf<Set<String>>(emptySet()) }

    suspend fun syncNow() {
        val banned = FirebaseRestClient.fetchBannedUsers(roomId)
        bannedUids = banned
        if (!isStealthAdmin && !prefs.isStealthAdminMode && banned.contains(myUid)) {
            withContext(Dispatchers.IO) {
                FirebaseRestClient.removeFcmToken(myUid, roomId)
                deleteRoomLocalCache(context, roomId)
                SavedRoomsStore.removeRoom(context, roomId)
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (isArabic) "تم إخراجك من الغرفة" else "You were removed from the room",
                    Toast.LENGTH_LONG
                ).show()
            }
            onQuickHide()
            return
        }
        if (!isStealthAdmin && !prefs.isStealthAdminMode) {
            FirebaseRestClient.pingPresence(myUid, roomId)
            FirebaseRestClient.pingReadReceipt(myUid, roomId)
        }
        if (!roomReady) {
            val meta = FirebaseRestClient.getOrCreateRoomMeta(roomId, roomPin, myUid)
            if (meta == null) {
                roomError = FirebaseRestClient.lastError ?: "Failed to load room metadata"
                return
            }
            roomOwnerId = meta.ownerId
            roomSalt = meta.salt
            roomKey = com.xo.app.crypto.BondCrypto.deriveRoomKey(roomPin, meta.salt)
            roomReady = true
        }
        val key = roomKey
        val fetchRes = FirebaseRestClient.fetchMessagesDetailedWithKey(roomId, key)
        if (fetchRes.error != null) {
            roomError = fetchRes.error
        } else {
            roomError = null
            val pendingOrFailed = messages.filter {
                it.sendStatus != SendStatus.SENT &&
                    fetchRes.messages.none { remote -> remote.fbKey == it.fbKey || (it.localId.isNotBlank() && remote.time == it.time && remote.from == it.from && remote.text == it.text) }
            }
            messages = fetchRes.messages + pendingOrFailed
            withContext(Dispatchers.IO) {
                ChatLocalCache.saveRoom(
                    context = context,
                    roomId = roomId,
                    messages = fetchRes.messages,
                    ownerId = roomOwnerId,
                    salt = roomSalt,
                    roomName = currentRoomName,
                    roomAvatar = roomAvatarB64
                )
                if (!isStealthAdmin && !prefs.isStealthAdminMode) {
                    val last = fetchRes.messages.lastOrNull()
                    if (last != null) {
                        val preview = when (last.type) {
                            "image" -> if (last.viewOnce) "📷 عرض مرة واحدة" else "📷 صورة"
                            "audio" -> "🎤 رسالة صوتية"
                            else -> last.text
                        }
                        SavedRoomsStore.updateLastMessage(
                            context = context,
                            roomId = roomId,
                            lastMessage = preview,
                            lastTimestamp = last.time,
                            ownerId = roomOwnerId,
                            myUid = myUid
                        )
                    }
                }
            }
        }
        decryptFailCount = fetchRes.decryptFailCount
        lastDecryptErr = fetchRes.lastDecryptError

        users = FirebaseRestClient.fetchUsersWithKey(roomId, key)
        if (!isStealthAdmin && !prefs.isStealthAdminMode) {
            presence = FirebaseRestClient.fetchPresence(roomId)
            typingUids = FirebaseRestClient.fetchTyping(myUid, roomId)
            reads = FirebaseRestClient.fetchReads(roomId)
        } else {
            presence = emptyMap()
            typingUids = emptySet()
            reads = emptyMap()
        }
        pinned = FirebaseRestClient.fetchPinnedWithKey(roomId, key)

        if (isStealthAdmin || prefs.isStealthAdminMode) {
            incomingCall = null
        } else {
            val fetchedCall = FirebaseRestClient.fetchCallState(roomId)
            if (fetchedCall == null) {
                incomingCall = null
                if (callActive) {
                    callManager.endCallImmediate(roomId, activeCallId, writeEndedToFirebase = false)
                }
            } else {
                val status = fetchedCall.optString("status", "")
                val rtcCallId = fetchedCall.optString("callId", "")
                val createdAt = fetchedCall.optLong("createdAt", fetchedCall.optLong("ts", 0L))
                val now = System.currentTimeMillis()
                when (status) {
                    "ended" -> {
                        incomingCall = null
                        if (callActive && (rtcCallId.isBlank() || rtcCallId == activeCallId)) {
                            callManager.endCallImmediate(roomId, rtcCallId.ifBlank { null }, writeEndedToFirebase = false)
                        }
                    }
                    "ringing" -> {
                        val isStale = createdAt <= 0L || (now - createdAt) > 30_000L
                        val isDismissed = rtcCallId.isNotBlank() && dismissedCallIds.contains(rtcCallId)
                        incomingCall = if (isStale || isDismissed) null else fetchedCall
                    }
                    else -> {
                        incomingCall = if (rtcCallId.isNotBlank() && dismissedCallIds.contains(rtcCallId)) null else fetchedCall
                    }
                }
            }
        }
    }

    var isForeground by remember { mutableStateOf(true) }
    val sseConnRef = remember { AtomicReference<HttpURLConnection?>(null) }

    DisposableEffect(lifecycleOwner, roomId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isForeground = true
                Lifecycle.Event.ON_PAUSE -> {
                    isForeground = false
                    sseConnRef.getAndSet(null)?.disconnect()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sseConnRef.getAndSet(null)?.disconnect()
            stopAudioPlayback()
            try { recorderRef?.release() } catch (_: Exception) {}
            callManager.dispose()
        }
    }

    LaunchedEffect(roomId) {
        // Register FCM token immediately for this room (never in Stealth Admin mode)
        if (!isStealthAdmin && !prefs.isStealthAdminMode) {
            try {
                com.google.firebase.messaging.FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    if (task.isSuccessful && !prefs.isStealthAdminMode) {
                        val token = task.result
                        if (!token.isNullOrBlank()) {
                            scope.launch(Dispatchers.IO) {
                                if (!prefs.isStealthAdminMode) {
                                    FirebaseRestClient.saveFcmToken(myUid, token, roomId)
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        val cached = withContext(Dispatchers.IO) { ChatLocalCache.loadRoom(context, roomId) }
        if (cached != null) {
            if (messages.isEmpty() && cached.messages.isNotEmpty()) {
                messages = cached.messages
            }
            if (currentRoomName.isBlank() && cached.roomName.isNotBlank()) {
                currentRoomName = cached.roomName
            }
            if (roomAvatarB64 == null && !cached.roomAvatar.isNullOrBlank()) {
                roomAvatarB64 = cached.roomAvatar
            }
            if (cached.salt.isNotBlank() && !roomReady) {
                roomOwnerId = cached.ownerId
                roomSalt = cached.salt
                roomKey = BondCrypto.deriveRoomKey(roomPin, cached.salt)
                roomReady = true
            }
        }
        val meta = FirebaseRestClient.getOrCreateRoomMeta(roomId, roomPin, myUid)
        if (meta == null) {
            val err = FirebaseRestClient.lastError ?: (if (isArabic) "تعذر الاتصال بالغرفة" else "Failed to connect to room")
            if (messages.isEmpty()) roomError = err
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
        } else {
            roomOwnerId = meta.ownerId
            roomSalt = meta.salt
            val derivedKey = BondCrypto.deriveRoomKey(roomPin, meta.salt)
            roomKey = derivedKey
            roomReady = true
            roomError = null

            // Decrypt room name from meta.nameEnc if available
            val decName = meta.nameEnc?.let {
                BondCrypto.decryptJsonWithKey(it, derivedKey)?.optString("name", "")?.trim()?.ifBlank { null }
            }
            if (!decName.isNullOrBlank()) {
                currentRoomName = decName
            }

            // Fetch encrypted room avatar once on room open (never inside syncNow())
            val fetchedAvatar = withContext(Dispatchers.IO) {
                FirebaseRestClient.fetchRoomAvatarWithKey(roomId, derivedKey)
            }
            if (!fetchedAvatar.isNullOrBlank()) {
                roomAvatarB64 = fetchedAvatar
            }
            if (!isStealthAdmin && !prefs.isStealthAdminMode) {
                withContext(Dispatchers.IO) {
                    SavedRoomsStore.updateRoomInfo(
                        context = context,
                        roomId = roomId,
                        name = currentRoomName.ifBlank { null },
                        avatar = roomAvatarB64,
                        ownerId = roomOwnerId,
                        myUid = myUid
                    )
                    ChatLocalCache.saveRoom(
                        context = context,
                        roomId = roomId,
                        messages = messages,
                        ownerId = roomOwnerId,
                        salt = roomSalt,
                        roomName = currentRoomName,
                        roomAvatar = roomAvatarB64
                    )
                }
            }

            val banned = FirebaseRestClient.fetchBannedUsers(roomId)
            bannedUids = banned
            if (!isStealthAdmin && !prefs.isStealthAdminMode && banned.contains(myUid)) {
                withContext(Dispatchers.IO) {
                    FirebaseRestClient.removeFcmToken(myUid, roomId)
                    deleteRoomLocalCache(context, roomId)
                    SavedRoomsStore.removeRoom(context, roomId)
                }
                Toast.makeText(
                    context,
                    if (isArabic) "تم إخراجك من الغرفة" else "You were removed from the room",
                    Toast.LENGTH_LONG
                ).show()
                onQuickHide()
                return@LaunchedEffect
            }
            if (!isStealthAdmin && !prefs.isStealthAdminMode) {
                FirebaseRestClient.upsertUserWithKey(myUid, prefs.username, prefs.bio, prefs.avatar, roomId, derivedKey)
            }
        }
        syncNow()
    }

    LaunchedEffect(roomId, isForeground) {
        if (!isForeground) {
            sseConnRef.getAndSet(null)?.disconnect()
            return@LaunchedEffect
        }

        // Lightweight Firebase RTDB SSE listener (auto-closes on ON_PAUSE & onDispose)
        val sseJob = launch(Dispatchers.IO) {
            var backoffMs = 2_000L
            while (isActive && isForeground) {
                var conn: HttpURLConnection? = null
                try {
                    val encodedRoom = URLEncoder.encode(roomId, "UTF-8")
                    val sseUrl = URL("${FirebaseRestClient.DB_ENDPOINT}/rooms/$encodedRoom/messages.json?orderBy=%22%24key%22&limitToLast=30")
                    conn = (sseUrl.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 10_000
                        readTimeout = 60_000
                        useCaches = false
                        setRequestProperty("Accept", "text/event-stream")
                    }
                    sseConnRef.set(conn)
                    if (conn.responseCode in 200..299) {
                        backoffMs = 2_000L
                        var lastEvent = ""
                        BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                            while (isActive && isForeground) {
                                val line = reader.readLine() ?: break
                                if (line.startsWith("event:")) {
                                    lastEvent = line.removePrefix("event:").trim()
                                } else if (line.startsWith("data:") && (lastEvent == "put" || lastEvent == "patch")) {
                                    val data = line.removePrefix("data:").trim()
                                    if (data.isNotEmpty() && data != "null") {
                                        this@LaunchedEffect.launch { syncNow() }
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    sseConnRef.compareAndSet(conn, null)
                    try { conn?.disconnect() } catch (_: Exception) {}
                }
                if (isActive && isForeground) {
                    delay(backoffMs)
                    backoffMs = when (backoffMs) {
                        2_000L -> 5_000L
                        else -> 10_000L
                    }
                }
            }
        }

        try {
            while (isActive && isForeground) {
                syncNow()
                delay(1_000L)
            }
        } finally {
            sseJob.cancel()
            sseConnRef.getAndSet(null)?.disconnect()
        }
    }

    val otherUsers = remember(users, myUid) { users.values.filter { it.uid != myUid } }
    val primaryPeer = otherUsers.firstOrNull()
    val onlineCount = remember(presence, myUid) {
        val now = System.currentTimeMillis()
        presence.count { (uid, ts) -> uid != myUid && (now - ts) < 30_000L }
    }
    val otherReadTs = remember(reads, myUid) {
        reads.filterKeys { it != myUid }.values.maxOrNull() ?: 0L
    }
    val displayedMessages = remember(messages, searchQuery) {
        if (searchQuery.isBlank()) messages
        else messages.filter { it.text.contains(searchQuery, ignoreCase = true) }
    }

    var showGallerySheet by remember { mutableStateOf(false) }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(
                context,
                if (isArabic) "يرجى منح صلاحية المايكروفون" else "Please grant microphone permission",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    suspend fun ensureRoomKeyReady(): javax.crypto.spec.SecretKeySpec? {
        if (!roomReady) {
            val meta = FirebaseRestClient.getOrCreateRoomMeta(roomId, roomPin, myUid)
                ?: return null
            roomOwnerId = meta.ownerId
            val derived = com.xo.app.crypto.BondCrypto.deriveRoomKey(roomPin, meta.salt)
            roomKey = derived
            roomReady = true
            roomError = null
            return derived
        }
        return roomKey
    }

    fun sendGalleryPhotos(uris: List<Uri>, viewOnce: Boolean, viewOnceSeconds: Int) {
        scope.launch {
            val key = ensureRoomKeyReady()
            if (key == null) {
                Toast.makeText(
                    context,
                    FirebaseRestClient.lastError ?: (if (isArabic) "تعذر تهيئة مفتاح الغرفة" else "Room key unavailable"),
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            var sentAny = false
            uris.forEach { uri ->
                val b64 = compressUriToBase64(context, uri, 960, 72)
                if (b64 != null) {
                    val now = System.currentTimeMillis()
                    val ok = FirebaseRestClient.sendMessageWithKey(
                        ChatMessage(
                            fbKey = "",
                            from = myUid,
                            senderName = prefs.username,
                            text = if (viewOnce) {
                                if (isArabic) "صورة — عرض مرة واحدة" else "Photo — View Once"
                            } else {
                                if (isArabic) "صورة" else "Photo"
                            },
                            time = now,
                            type = "image",
                            mediaData = b64,
                            expiresAt = if (disappearSec > 0) now + disappearSec * 1000L else 0L,
                            viewOnce = viewOnce,
                            viewOnceSeconds = viewOnceSeconds
                        ),
                        roomId,
                        key,
                        isStealthAdmin = isStealthAdmin || prefs.isStealthAdminMode
                    )
                    if (!ok) {
                        Toast.makeText(
                            context,
                            FirebaseRestClient.lastError ?: (if (isArabic) "فشل إرسال الصورة" else "Failed to send photo"),
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        sentAny = true
                    }
                }
            }
            if (sentAny) syncNow()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) sendGalleryPhotos(listOf(uri), false, 0)
    }

    fun retryMessage(failedMsg: ChatMessage) {
        val targetId = failedMsg.localId.ifBlank { failedMsg.fbKey }
        messages = messages.map {
            if ((it.localId.ifBlank { it.fbKey }) == targetId) it.copy(sendStatus = SendStatus.PENDING) else it
        }
        scope.launch {
            val key = ensureRoomKeyReady()
            val ok = if (key != null) {
                FirebaseRestClient.sendMessageWithKey(
                    failedMsg.copy(sendStatus = SendStatus.SENT),
                    roomId,
                    key,
                    isStealthAdmin = isStealthAdmin || prefs.isStealthAdminMode
                )
            } else false
            if (ok) {
                messages = messages.map {
                    if ((it.localId.ifBlank { it.fbKey }) == targetId) it.copy(sendStatus = SendStatus.SENT) else it
                }
                syncNow()
            } else {
                messages = messages.map {
                    if ((it.localId.ifBlank { it.fbKey }) == targetId) it.copy(sendStatus = SendStatus.FAILED) else it
                }
                Toast.makeText(
                    context,
                    FirebaseRestClient.lastError ?: (if (isArabic) "فشل إرسال الرسالة" else "Failed to send message"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun sendText() {
        val text = input.trim()
        if (text.isEmpty()) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val editTarget = editingMsg
        val replyTarget = replyTo

        if (editTarget != null) {
            input = ""
            editingMsg = null
            replyTo = null
            showEmojiDrawer = false
            scope.launch {
                val key = ensureRoomKeyReady()
                if (key == null) {
                    Toast.makeText(
                        context,
                        FirebaseRestClient.lastError ?: (if (isArabic) "تعذر الاتصال بالغرفة" else "Room connection error"),
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }
                if (!isStealthAdmin && !prefs.isStealthAdminMode) {
                    FirebaseRestClient.setTyping(myUid, false, roomId)
                }
                val ok = FirebaseRestClient.editMessageWithKey(editTarget, text, roomId, key)
                if (!ok) {
                    Toast.makeText(
                        context,
                        FirebaseRestClient.lastError ?: (if (isArabic) "فشل تعديل الرسالة" else "Failed to edit message"),
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    syncNow()
                }
            }
            return
        }

        val now = System.currentTimeMillis()
        val localKey = "local_${now}_${(1000..9999).random()}"
        val pendingMsg = ChatMessage(
            fbKey = localKey,
            localId = localKey,
            from = myUid,
            senderName = prefs.username,
            text = text,
            time = now,
            type = "text",
            replyToKey = replyTarget?.fbKey,
            replyToText = replyTarget?.text?.take(80),
            expiresAt = if (disappearSec > 0) now + disappearSec * 1000L else 0L,
            sendStatus = SendStatus.PENDING
        )

        // 0ms Optimistic UI: clear input & append message immediately
        input = ""
        replyTo = null
        showEmojiDrawer = false
        messages = messages + pendingMsg

        scope.launch {
            scope.launch {
                if (displayedMessages.isNotEmpty()) {
                    listState.animateScrollToItem(displayedMessages.size - 1)
                }
                if (!isStealthAdmin && !prefs.isStealthAdminMode) {
                    FirebaseRestClient.setTyping(myUid, false, roomId)
                }
            }
            val key = ensureRoomKeyReady()
            if (key == null) {
                messages = messages.map {
                    if (it.localId == localKey) it.copy(sendStatus = SendStatus.FAILED) else it
                }
                Toast.makeText(
                    context,
                    FirebaseRestClient.lastError ?: (if (isArabic) "تعذر الاتصال بالغرفة" else "Room connection error"),
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val ok = FirebaseRestClient.sendMessageWithKey(
                msg = pendingMsg.copy(sendStatus = SendStatus.SENT),
                roomId = roomId,
                key = key,
                isStealthAdmin = isStealthAdmin || prefs.isStealthAdminMode
            )
            if (!ok) {
                messages = messages.map {
                    if (it.localId == localKey) it.copy(sendStatus = SendStatus.FAILED) else it
                }
                Toast.makeText(
                    context,
                    FirebaseRestClient.lastError ?: (if (isArabic) "فشل إرسال الرسالة" else "Failed to send message"),
                    Toast.LENGTH_LONG
                ).show()
            } else {
                messages = messages.map {
                    if (it.localId == localKey) it.copy(sendStatus = SendStatus.SENT) else it
                }
                syncNow()
            }
        }
    }

    fun stopAndSendRecording() {
        val file = recordFileRef
        val duration = System.currentTimeMillis() - recordStartMs
        isRecording = false
        recordElapsedSec = 0
        val rec = recorderRef
        recorderRef = null
        recordFileRef = null
        if (rec == null) return

        var stopOk = false
        try {
            rec.stop()
            stopOk = true
        } catch (_: RuntimeException) {
            // Recording was too short or produced no audio frames
            stopOk = false
        } catch (e: IOException) {
            Toast.makeText(context, e.localizedMessage ?: "Audio stop error", Toast.LENGTH_SHORT).show()
            stopOk = false
        } finally {
            try {
                rec.release()
            } catch (_: Exception) {
            }
        }

        if (!stopOk || file == null || !file.exists() || duration < 1_000L || file.length() == 0L) {
            try { file?.delete() } catch (_: Exception) {}
            Toast.makeText(
                context,
                if (isArabic) "التسجيل قصير جداً" else "Recording too short",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        scope.launch {
            val key = ensureRoomKeyReady()
            if (key == null) {
                try { file.delete() } catch (_: Exception) {}
                Toast.makeText(
                    context,
                    FirebaseRestClient.lastError ?: (if (isArabic) "تعذر الاتصال بالغرفة" else "Room connection error"),
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val b64 = withContext(Dispatchers.IO) {
                try {
                    "data:audio/mp4;base64," + Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                } catch (_: Exception) {
                    null
                } finally {
                    try { file.delete() } catch (_: Exception) {}
                }
            }
            if (b64 == null) {
                Toast.makeText(
                    context,
                    if (isArabic) "تعذر قراءة الملف الصوتي" else "Failed to read audio file",
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }
            val now = System.currentTimeMillis()
            val audioMsg = ChatMessage(
                fbKey = "local_vn_$now",
                from = myUid,
                senderName = prefs.username,
                text = if (isArabic) "بصمة صوتية" else "Voice note",
                time = now,
                type = "audio",
                mediaData = b64,
                audioDurationMs = duration,
                expiresAt = if (disappearSec > 0) now + disappearSec * 1000L else 0L
            )
            val ok = FirebaseRestClient.sendMessageWithKey(
                audioMsg,
                roomId,
                key,
                isStealthAdmin = isStealthAdmin || prefs.isStealthAdminMode
            )
            if (!ok) {
                Toast.makeText(
                    context,
                    FirebaseRestClient.lastError ?: (if (isArabic) "فشل إرسال البصمة الصوتية" else "Failed to send voice note"),
                    Toast.LENGTH_LONG
                ).show()
            } else {
                messages = messages + audioMsg
                syncNow()
            }
        }
    }

    LaunchedEffect(isRecording) {
        if (!isRecording) {
            recordElapsedSec = 0
            return@LaunchedEffect
        }
        while (isActive && isRecording) {
            val elapsed = ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt()
            recordElapsedSec = elapsed
            if (elapsed >= 90) {
                stopAndSendRecording()
                break
            }
            delay(500L)
        }
    }

    fun toggleRecording() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!isRecording) {
            try {
                val file = File(context.cacheDir, "vn_${System.currentTimeMillis()}.m4a")
                val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
                rec.setAudioSource(MediaRecorder.AudioSource.MIC)
                rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                rec.setAudioChannels(1)
                rec.setAudioSamplingRate(44_100)
                rec.setAudioEncodingBitRate(64_000)
                rec.setOutputFile(file.absolutePath)
                rec.prepare()
                rec.start()
                recorderRef = rec
                recordFileRef = file
                recordStartMs = System.currentTimeMillis()
                recordElapsedSec = 0
                isRecording = true
            } catch (e: Exception) {
                isRecording = false
                try { recorderRef?.release() } catch (_: Exception) {}
                recorderRef = null
                Toast.makeText(
                    context,
                    e.localizedMessage ?: (if (isArabic) "تعذر بدء التسجيل" else "Failed to start recording"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            stopAndSendRecording()
        }
    }

    fun playAudio(msg: ChatMessage) {
        val data = msg.mediaData ?: return
        if (playingKey == msg.fbKey) {
            stopAudioPlayback()
            return
        }
        stopAudioPlayback()
        scope.launch {
            val tmp = withContext(Dispatchers.IO) {
                try {
                    val rawB64 = data.substringAfter("base64,", data)
                    val bytes = Base64.decode(rawB64, Base64.DEFAULT)
                    val f = File(context.cacheDir, "play_${msg.fbKey.hashCode()}.m4a")
                    FileOutputStream(f).use { it.write(bytes) }
                    f
                } catch (_: Exception) {
                    null
                }
            }
            if (tmp == null || !tmp.exists()) {
                Toast.makeText(
                    context,
                    if (isArabic) "تعذر فك تشفير الصوت" else "Failed to decode audio",
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }
            try {
                val mp = MediaPlayer().apply {
                    setDataSource(tmp.absolutePath)
                    setOnErrorListener { _, what, extra ->
                        stopAudioPlayback()
                        Toast.makeText(
                            context,
                            if (isArabic) "تعذر تشغيل البصمة ($what/$extra)" else "Audio playback error ($what/$extra)",
                            Toast.LENGTH_SHORT
                        ).show()
                        true
                    }
                    setOnCompletionListener { stopAudioPlayback() }
                    prepare()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        playbackParams = playbackParams.setSpeed(playbackSpeed)
                    }
                    start()
                }
                playerRef = mp
                playingKey = msg.fbKey
            } catch (e: Exception) {
                stopAudioPlayback()
                Toast.makeText(
                    context,
                    e.localizedMessage ?: (if (isArabic) "تعذر تشغيل البصمة الصوتية" else "Failed to play voice note"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun exportBackup() {
        val arr = JSONArray()
        messages.forEach { m ->
            arr.put(JSONObject().apply {
                put("from", m.from)
                put("name", m.senderName)
                put("text", m.text)
                put("time", m.time)
                put("type", m.type)
            })
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "XO Backup")
            putExtra(Intent.EXTRA_TEXT, arr.toString(2))
        }
        context.startActivity(Intent.createChooser(intent, if (isArabic) "تصدير نسخة احتياطية" else "Export Backup"))
    }

    // Main Root with Telegram Doodle Background, Haze Blur & Proper System/IME Insets
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Background + Messages Layer (Haze Source)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .haze(state = hazeState)
        ) {
            TelegramDoodleBackground()

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                val isImeVisible = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
                LaunchedEffect(displayedMessages.size, isImeVisible) {
                    if (displayedMessages.isNotEmpty() && (isImeVisible || displayedMessages.lastOrNull()?.from == myUid)) {
                        listState.animateScrollToItem(displayedMessages.size - 1)
                    }
                }
                if (displayedMessages.isEmpty()) {
                    EmptyChatCard(
                        isArabic = isArabic,
                        palette = palette,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = DesignTokens.SpaceMd),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.SpaceSm),
                        contentPadding = PaddingValues(
                            top = if (showSearch || incomingCall != null || (pinned?.text?.isNotEmpty() == true)) 124.dp else 70.dp,
                            bottom = if (showEmojiDrawer) 260.dp else 88.dp
                        )
                    ) {
                        itemsIndexed(
                            items = displayedMessages,
                            key = { _, it -> it.fbKey.ifBlank { it.localId } },
                            contentType = { _, it -> it.type }
                        ) { index, msg ->
                            val isMine = msg.from == myUid
                            val isRead = isMine && otherReadTs >= msg.time
                            val peer = users[msg.from]
                            val prevMsg = displayedMessages.getOrNull(index - 1)
                            val nextMsg = displayedMessages.getOrNull(index + 1)
                            val isFirstInGroup = prevMsg == null || prevMsg.from != msg.from
                            val isLastInGroup = nextMsg == null || nextMsg.from != msg.from
                            MessageBubble(
                                msg = msg,
                                isMine = isMine,
                                isRead = isRead,
                                isFirstInGroup = isFirstInGroup,
                                isLastInGroup = isLastInGroup,
                                senderLabel = if (isMine || !isFirstInGroup) "" else (peer?.name ?: msg.senderName),
                                senderAvatar = if (isMine) null else peer?.avatar,
                                palette = palette,
                                isPlaying = playingKey == msg.fbKey,
                                playbackSpeed = playbackSpeed,
                                onToggleSpeed = {
                                    playbackSpeed = when (playbackSpeed) {
                                        1.0f -> 1.5f
                                        1.5f -> 2.0f
                                        else -> 1.0f
                                    }
                                },
                                onPlayAudio = { playAudio(msg) },
                                onRetry = { retryMessage(msg) },
                                onOpenImage = {
                                    if (msg.viewOnce) {
                                        if (!msg.viewOnceOpened) viewingViewOnceMsg = msg
                                    } else {
                                        viewingImageB64 = msg.mediaData
                                    }
                                },
                                onAvatarClick = { if (peer != null) viewingProfile = peer },
                                onClick = { selectedMsg = msg },
                                modifier = Modifier.animateItemPlacement()
                            )
                        }
                    }
                }
            }
        }

        // === TOP FLOATING PILLS HEADER (Telegram Glass Style) ===
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
        ) {
            val headerBorderColor = Color.White.copy(alpha = 0.12f)
            val headerHazeStyle = HazeStyle(tint = palette.surface.copy(alpha = 0.76f), blurRadius = 20.dp)
            val headerRoomTitle = currentRoomName.ifBlank {
                primaryPeer?.name?.takeIf { it.isNotBlank() && it != "لاعب XO" && it != "XO Player" }
                    ?: (if (isArabic) "غرفة #${roomId.take(4)}" else "Room #${roomId.take(4)}")
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Circular quick-hide / back button
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .hazeChild(state = hazeState, style = headerHazeStyle)
                        .border(1.dp, headerBorderColor, CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = rememberRipple(bounded = true)
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onQuickHide()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Hide",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Center pill: Room Avatar + Room Name + Status
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .hazeChild(state = hazeState, style = headerHazeStyle)
                        .border(1.dp, headerBorderColor, RoundedCornerShape(22.dp))
                        .clickable { showMembersDialog = true }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AvatarCircle(
                        base64 = roomAvatarB64,
                        name = headerRoomTitle,
                        size = 30.dp,
                        accent = palette.accent
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headerRoomTitle,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when {
                            typingUids.isNotEmpty() -> if (isArabic) "يكتب الآن..." else "typing..."
                            onlineCount > 0 -> if (isArabic) "متصل ($onlineCount)" else "online ($onlineCount)"
                            else -> if (isArabic) "آخر ظهور كان قريباً" else "last seen recently"
                        }
                        Text(
                            text = subtitle,
                            color = if (onlineCount > 0 || typingUids.isNotEmpty()) palette.accent else Color(0xFF94A3B8),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Side pill: Call + More (3 dots) separated cleanly without clipping
                Box {
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .hazeChild(state = hazeState, style = headerHazeStyle)
                            .border(1.dp, headerBorderColor, RoundedCornerShape(22.dp))
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (!isStealthAdmin && !prefs.isStealthAdminMode) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = rememberRipple(bounded = true)
                                    ) {
                                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                                            != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            return@clickable
                                        }
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        micMuted = false
                                        callManager.setSpeaker(speakerOn)
                                        val callerName = prefs.username.takeIf {
                                            it.isNotBlank() && it != "لاعب XO" && it != "XO Player"
                                        } ?: headerRoomTitle
                                        callManager.startOutgoingCall(roomId, myUid, callerName)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Call,
                                    contentDescription = null,
                                    tint = if (callActive) Color(0xFF34D399) else Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = rememberRipple(bounded = true)
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showMenu = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.background(palette.surface)
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (isArabic) "بحث" else "Search", color = Color.White) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = palette.accent) },
                            onClick = { showSearch = !showSearch; showMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isArabic) "مزامنة" else "Sync", color = Color.White) },
                            leadingIcon = { Icon(Icons.Rounded.Sync, null, tint = palette.accent) },
                            onClick = { scope.launch { syncNow() }; showMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isArabic) "ثيم المحادثة" else "Chat Theme", color = Color.White) },
                            leadingIcon = { Icon(Icons.Rounded.Palette, null, tint = palette.accent) },
                            onClick = { showThemeDialog = true; showMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isArabic) "الرسائل المؤقتة" else "Disappearing", color = Color.White) },
                            leadingIcon = { Icon(Icons.Rounded.Timer, null, tint = palette.accent) },
                            onClick = { showTimerDialog = true; showMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isArabic) "ملفي الشخصي" else "My Profile", color = Color.White) },
                            leadingIcon = { Icon(Icons.Rounded.Person, null, tint = palette.accent) },
                            onClick = { showMyProfileDialog = true; showMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isArabic) "تصدير النسخة" else "Export Backup", color = Color.White) },
                            leadingIcon = { Icon(Icons.Rounded.Download, null, tint = palette.accent) },
                            onClick = { exportBackup(); showMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isArabic) "حذف الكل" else "Clear All", color = Color(0xFFF43F5E)) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null, tint = Color(0xFFF43F5E)) },
                            onClick = {
                                scope.launch {
                                    FirebaseRestClient.clearAllMessages(roomId)
                                    syncNow()
                                }
                                showMenu = false
                            }
                        )
                    }
                }
            }

            if (roomError != null || decryptFailCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF7F1D1D).copy(alpha = 0.92f))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildString {
                            if (roomError != null) append(roomError)
                            if (decryptFailCount > 0) {
                                if (isNotEmpty()) append(" • ")
                                append(
                                    if (isArabic) "تعذر فك تشفير $decryptFailCount رسالة"
                                    else "Failed to decrypt $decryptFailCount msg(s)"
                                )
                                if (!lastDecryptErr.isNullOrBlank()) append(" ($lastDecryptErr)")
                            }
                        },
                        color = Color.White,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = rememberRipple(bounded = true)
                            ) { scope.launch { syncNow() } },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }

            AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(if (isArabic) "بحث في الرسائل..." else "Search messages...") },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.surface.copy(alpha = 0.90f),
                        unfocusedContainerColor = palette.surface.copy(alpha = 0.85f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            if (!isStealthAdmin && (incomingCall != null || callActive)) {
                val callFrom = incomingCall?.optString("from", "") ?: ""
                val incomingCallId = incomingCall?.optString("callId", "") ?: ""
                val rawCallName = incomingCall?.optString("name", "")?.takeIf {
                    it.isNotBlank() && it != "لاعب XO" && it != "XO Player"
                }
                val peerCallName = primaryPeer?.name?.takeIf {
                    it.isNotBlank() && it != "لاعب XO" && it != "XO Player"
                }
                val callName = currentRoomName.ifBlank {
                    rawCallName ?: peerCallName ?: (if (isArabic) "مكالمة مشفرة" else "Encrypted Call")
                }
                val callStatus = incomingCall?.optString("status", "ringing") ?: "ringing"
                val isIncomingRinging = incomingCall != null && callStatus == "ringing" && callFrom != myUid && !callActive

                var callSeconds by remember(callConnected) { mutableIntStateOf(0) }
                LaunchedEffect(callConnected) {
                    if (callConnected) {
                        callSeconds = 0
                        while (isActive) {
                            delay(1000L)
                            callSeconds++
                        }
                    }
                }
                val timerText = String.format("%02d:%02d", callSeconds / 60, callSeconds % 60)
                val pulseTransition = rememberInfiniteTransition(label = "callPulse")
                val pulse1 by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.65f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1800, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "pulse1"
                )
                val pulseAlpha1 by pulseTransition.animateFloat(
                    initialValue = 0.42f,
                    targetValue = 0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1800, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "pulseAlpha1"
                )

                Dialog(
                    onDismissRequest = {},
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF07131A),
                                        Color(0xFF0B1F2A),
                                        Color(0xFF050A0F)
                                    )
                                )
                            )
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 32.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 24.dp)
                            ) {
                                Text(
                                    text = callName,
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        isIncomingRinging -> if (isArabic) "جاري الرنين..." else "Ringing..."
                                        callConnected -> if (isArabic) "متصل" else "Connected"
                                        else -> if (isArabic) "جاري الربط..." else "Connecting..."
                                    },
                                    color = if (callConnected) Color(0xFF34D399) else Color(0xFF94A3B8),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                if (callConnected) {
                                    Text(
                                        text = timerText,
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(220.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(130.dp)
                                        .graphicsLayer {
                                            scaleX = pulse1
                                            scaleY = pulse1
                                        }
                                        .clip(CircleShape)
                                        .background(Color(0xFF38BDF8).copy(alpha = pulseAlpha1))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(124.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF1D4ED8), Color(0xFF0EA5E9))
                                            )
                                        )
                                        .border(2.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = callName.take(1).uppercase(),
                                        color = Color.White,
                                        fontSize = 44.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isIncomingRinging) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFEF4444),
                                        modifier = Modifier
                                            .size(66.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                // 0ms immediate UI dismiss on Main Thread
                                                val targetId = activeCallId ?: incomingCallId.ifBlank { null }
                                                if (!targetId.isNullOrBlank()) dismissedCallIds.add(targetId)
                                                callState = CallState.IDLE
                                                activeCallId = null
                                                incomingCall = null
                                                micMuted = false
                                                speakerOn = false
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                callManager.endCallImmediate(roomId, targetId, writeEndedToFirebase = true)
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.CallEnd, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF22C55E),
                                        modifier = Modifier
                                            .size(66.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                                                    != PackageManager.PERMISSION_GRANTED
                                                ) {
                                                    audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                    return@clickable
                                                }
                                                micMuted = false
                                                callManager.setSpeaker(speakerOn)
                                                callManager.acceptIncomingCall(roomId, incomingCallId)
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (micMuted) Color.White else Color.White.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                micMuted = !micMuted
                                                callManager.setMuted(micMuted)
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                if (micMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                                contentDescription = null,
                                                tint = if (micMuted) Color(0xFF0F172A) else Color.White,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFEF4444),
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                // 0ms immediate UI dismiss on Main Thread
                                                val targetId = activeCallId ?: incomingCallId.ifBlank { null }
                                                if (!targetId.isNullOrBlank()) dismissedCallIds.add(targetId)
                                                callState = CallState.IDLE
                                                activeCallId = null
                                                incomingCall = null
                                                micMuted = false
                                                speakerOn = false
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                callManager.endCallImmediate(roomId, targetId, writeEndedToFirebase = true)
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.CallEnd, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                                        }
                                    }

                                    Surface(
                                        shape = CircleShape,
                                        color = if (speakerOn) Color.White else Color.White.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                speakerOn = !speakerOn
                                                callManager.setSpeaker(speakerOn)
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                if (speakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeDown,
                                                contentDescription = null,
                                                tint = if (speakerOn) Color(0xFF0F172A) else Color.White,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            pinned?.let { pin ->
                if (pin.text.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .hazeChild(
                                state = hazeState,
                                style = HazeStyle(tint = palette.surface.copy(alpha = 0.78f), blurRadius = 16.dp)
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.PushPin, null, tint = palette.accent, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            AppleEmojiText(pin.text, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (roomOwnerId.isNotBlank() && myUid == roomOwnerId && !isStealthAdmin) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = rememberRipple(bounded = true)
                                    ) { scope.launch { FirebaseRestClient.setPinnedWithKey(null, roomId, roomKey); syncNow() } },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Close, null, tint = Color.Gray, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }

        // === BOTTOM FLOATING COMPOSER & EMOJI DRAWER ===
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (isRecording) {
                val mins = recordElapsedSec / 60
                val secs = recordElapsedSec % 60
                val timeLabel = String.format(Locale.US, "%02d:%02d / 01:30", mins, secs)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF7F1D1D).copy(alpha = 0.92f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isArabic) "جاري التسجيل... $timeLabel" else "Recording... $timeLabel",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isArabic) "اضغط إيقاف للإرسال" else "Tap stop to send",
                        color = Color(0xFFFCA5A5),
                        fontSize = 11.sp
                    )
                }
            }

            if (replyTo != null || editingMsg != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .hazeChild(
                            state = hazeState,
                            style = HazeStyle(tint = palette.surface.copy(alpha = 0.85f), blurRadius = 18.dp)
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppleEmojiText(
                        text = if (editingMsg != null) (if (isArabic) "تعديل: ${editingMsg?.text}" else "Edit: ${editingMsg?.text}")
                        else (if (isArabic) "رد على: ${replyTo?.text}" else "Reply: ${replyTo?.text}"),
                        color = palette.accent,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = rememberRipple(bounded = true)
                            ) { replyTo = null; editingMsg = null },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, null, tint = Color.Gray, modifier = Modifier.size(15.dp))
                    }
                }
            }

            AnimatedVisibility(visible = showEmojiDrawer) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .hazeChild(
                            state = hazeState,
                            style = HazeStyle(tint = palette.surface.copy(alpha = 0.88f), blurRadius = 22.dp)
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(AppleEmojiMap.pickerEmojis) { em ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    input += em
                                }
                                .padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AppleEmoji(em, size = 28.dp)
                        }
                    }
                }
            }

            // Bottom Composer Pill (Telegram Glass Style — separated input pill + circular button)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .hazeChild(
                            state = hazeState,
                            style = HazeStyle(tint = palette.surface.copy(alpha = 0.78f), blurRadius = 20.dp)
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = rememberRipple(bounded = true)
                            ) { showEmojiDrawer = !showEmojiDrawer },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (showEmojiDrawer) Icons.Rounded.Keyboard else Icons.Rounded.Mood,
                            contentDescription = null,
                            tint = if (showEmojiDrawer) palette.accent else Color(0xFF94A3B8)
                        )
                    }
                    TextField(
                        value = input,
                        onValueChange = {
                            input = it
                            if (!isStealthAdmin && !prefs.isStealthAdminMode) {
                                scope.launch { FirebaseRestClient.setTyping(myUid, it.isNotBlank(), roomId) }
                            }
                        },
                        placeholder = { Text(if (isArabic) "الرسالة" else "Message", color = Color(0xFF94A3B8), fontSize = 14.sp) },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        maxLines = 3,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = rememberRipple(bounded = true)
                            ) { showGallerySheet = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = Color(0xFF94A3B8))
                    }
                }

                // Circular blue Mic / Send animated morph button (completely separate from input border)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .shadow(elevation = 4.dp, shape = CircleShape, clip = true)
                        .background(if (isRecording) Color(0xFFF43F5E) else palette.accent)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = rememberRipple(bounded = true)
                        ) {
                            if (input.isBlank()) toggleRecording() else sendText()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = if (input.isNotBlank()) "send" else if (isRecording) "stop" else "mic",
                        transitionSpec = {
                            (scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith
                                (scaleOut() + fadeOut())
                        },
                        label = "sendMicMorph"
                    ) { state ->
                        val icon = when (state) {
                            "send" -> Icons.AutoMirrored.Rounded.Send
                            "stop" -> Icons.Rounded.Stop
                            else -> Icons.Rounded.Mic
                        }
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = if (isRecording) Color.White else palette.bg,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }

    if (showGallerySheet) {
        InAppGallerySheet(
            isArabic = isArabic,
            accent = palette.accent,
            onDismiss = { showGallerySheet = false },
            onFallbackPicker = { imagePicker.launch("image/*") },
            onCameraClick = { imagePicker.launch("image/*") },
            onSendSelected = { uris, viewOnce, viewOnceSeconds ->
                sendGalleryPhotos(uris, viewOnce, viewOnceSeconds)
            }
        )
    }

    // Message Action Dialog (iOS Reactions + Reply/Edit/Pin/Delete)
    selectedMsg?.let { msg ->
        AlertDialog(
            onDismissRequest = { selectedMsg = null },
            containerColor = palette.surface,
            title = {
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    AppleEmojiMap.quickReactions.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch {
                                        FirebaseRestClient.setReaction(msg.fbKey, myUid, emoji, roomId)
                                        syncNow()
                                    }
                                    selectedMsg = null
                                }
                                .padding(4.dp)
                        ) {
                            AppleEmoji(emoji, size = 28.dp)
                        }
                    }
                }
            },
            text = {
                Column {
                    TextButton(onClick = { replyTo = msg; selectedMsg = null }) {
                        Text(if (isArabic) "رد" else "Reply", color = Color.White)
                    }
                    if (msg.from == myUid && msg.type == "text") {
                        TextButton(onClick = { editingMsg = msg; input = msg.text; selectedMsg = null }) {
                            Text(if (isArabic) "تعديل" else "Edit", color = Color.White)
                        }
                    }
                    if (roomOwnerId.isNotBlank() && myUid == roomOwnerId && !isStealthAdmin) {
                        TextButton(onClick = {
                            scope.launch {
                                FirebaseRestClient.setPinnedWithKey(PinnedMessage(msg.fbKey, msg.text, msg.from), roomId, roomKey)
                                syncNow()
                            }
                            selectedMsg = null
                        }) {
                            Text(if (isArabic) "تثبيت الرسالة" else "Pin Message", color = palette.accent)
                        }
                    }
                    if (msg.from == myUid) {
                        TextButton(onClick = {
                            scope.launch { FirebaseRestClient.deleteMessage(msg.fbKey, roomId); syncNow() }
                            selectedMsg = null
                        }) {
                            Text(if (isArabic) "حذف" else "Delete", color = Color(0xFFF43F5E))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMsg = null }) {
                    Text(if (isArabic) "إغلاق" else "Close", color = Color.Gray)
                }
            }
        )
    }

    // My Profile Dialog (Avatar + Name + Bio)
    if (showMyProfileDialog) {
        var nameInput by remember { mutableStateOf(prefs.username) }
        var bioInput by remember { mutableStateOf(prefs.bio) }
        var avatarData by remember { mutableStateOf(prefs.avatar) }

        val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                scope.launch {
                    val b64 = compressUriToBase64(context, uri, 160, 65)
                    if (b64 != null) avatarData = b64
                }
            }
        }

        AlertDialog(
            onDismissRequest = { showMyProfileDialog = false },
            containerColor = palette.surface,
            title = { Text(if (isArabic) "ملفي الشخصي" else "My Profile", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.clip(CircleShape).clickable { avatarPicker.launch("image/*") }) {
                        AvatarCircle(base64 = avatarData, name = nameInput, size = 80.dp, accent = palette.accent)
                    }
                    Text(if (isArabic) "اضغط لتغيير الصورة" else "Tap to change avatar", color = palette.accent, fontSize = 11.sp)
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { if (it.length <= 40) nameInput = it },
                        label = { Text(if (isArabic) "الاسم" else "Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bioInput,
                        onValueChange = { if (it.length <= 120) bioInput = it },
                        label = { Text(if (isArabic) "النبذة" else "Bio") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    prefs.username = nameInput.ifBlank { "XO Player" }
                    prefs.bio = bioInput
                    prefs.avatar = avatarData
                    scope.launch {
                        FirebaseRestClient.upsertUserWithKey(myUid, prefs.username, prefs.bio, prefs.avatar, roomId, roomKey)
                        val uname = prefs.loggedInUsername
                        val pKey = BondCrypto.getActiveProfileKey()
                        if (uname.isNotBlank() && pKey != null) {
                            FirebaseRestClient.patchAccountProfile(uname, pKey, prefs.username, prefs.avatar)
                        }
                        syncNow()
                    }
                    showMyProfileDialog = false
                }) {
                    Text(if (isArabic) "حفظ" else "Save", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showMyProfileDialog = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", color = Color.Gray)
                }
            }
        )
    }

    // Room Members BottomSheet (Telegram Dark style + Owner Controls)
    if (showMembersDialog) {
        val isOwner = myUid == roomOwnerId && !isStealthAdmin
        var confirmDeleteRoom by remember { mutableStateOf(false) }
        var showEditRoomDialog by remember { mutableStateOf(false) }
        val displayRoomName = currentRoomName.ifBlank { if (isArabic) "غرفة مشفرة" else "Encrypted Room" }

        ModalBottomSheet(
            onDismissRequest = { showMembersDialog = false },
            containerColor = palette.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AvatarCircle(
                            base64 = roomAvatarB64,
                            name = displayRoomName,
                            size = 44.dp,
                            accent = palette.accent
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayRoomName,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isArabic) "${users.size} أعضاء" else "${users.size} members",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        }
                    }
                    if (isOwner) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.accent.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showEditRoomDialog = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = if (isArabic) "تعديل الغرفة" else "Edit Room",
                                        color = palette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFEF4444).copy(alpha = 0.16f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { confirmDeleteRoom = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                    Text(
                                        text = if (isArabic) "حذف" else "Delete",
                                        color = Color(0xFFEF4444),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                if (showEditRoomDialog && isOwner) {
                    var editName by remember { mutableStateOf(currentRoomName) }
                    var editAvatar by remember { mutableStateOf(roomAvatarB64) }
                    var savingRoom by remember { mutableStateOf(false) }

                    val roomAvatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
                        if (uri != null) {
                            scope.launch {
                                val thumb = compressUriToBase64(context, uri, 160, 65)
                                if (thumb != null) editAvatar = thumb
                            }
                        }
                    }

                    AlertDialog(
                        onDismissRequest = { if (!savingRoom) showEditRoomDialog = false },
                        containerColor = palette.surface,
                        title = {
                            Text(
                                if (isArabic) "تعديل الغرفة" else "Edit Room",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(enabled = !savingRoom) { roomAvatarPicker.launch("image/*") }
                                ) {
                                    AvatarCircle(
                                        base64 = editAvatar,
                                        name = editName.ifBlank { displayRoomName },
                                        size = 76.dp,
                                        accent = palette.accent
                                    )
                                }
                                Text(
                                    if (isArabic) "اضغط لتغيير صورة الغرفة" else "Tap to change room photo",
                                    color = palette.accent,
                                    fontSize = 11.sp
                                )
                                OutlinedTextField(
                                    value = editName,
                                    onValueChange = { if (it.length <= 40) editName = it },
                                    label = { Text(if (isArabic) "اسم الغرفة (حتى 40 حرفاً)" else "Room Name (max 40)") },
                                    singleLine = true,
                                    enabled = !savingRoom,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(
                                enabled = !savingRoom,
                                onClick = {
                                    if (isStealthAdmin || myUid != roomOwnerId) return@TextButton
                                    val cleanName = editName.trim()
                                    if (cleanName.isBlank() || cleanName.length > 40) {
                                        Toast.makeText(
                                            context,
                                            if (isArabic) "أدخل اسماً صالحاً (1-40 حرفاً)" else "Enter a valid name (1-40 chars)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        return@TextButton
                                    }
                                    savingRoom = true
                                    scope.launch {
                                        val key = ensureRoomKeyReady()
                                        if (key == null) {
                                            savingRoom = false
                                            Toast.makeText(
                                                context,
                                                if (isArabic) "تعذر تهيئة مفتاح الغرفة" else "Room key unavailable",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            return@launch
                                        }
                                        val nameEnc = BondCrypto.encryptJsonWithKey(
                                            JSONObject().apply { put("name", cleanName) },
                                            key
                                        )
                                        val nameOk = withContext(Dispatchers.IO) {
                                            FirebaseRestClient.updateRoomNamePatch(roomId, nameEnc)
                                        }
                                        var avatarOk = true
                                        val newAvatar = editAvatar
                                        if (!newAvatar.isNullOrBlank() && newAvatar != roomAvatarB64) {
                                            val avatarEnc = BondCrypto.encryptJsonWithKey(
                                                JSONObject().apply { put("avatar", newAvatar) },
                                                key
                                            )
                                            avatarOk = withContext(Dispatchers.IO) {
                                                FirebaseRestClient.putRoomAvatarEnc(roomId, avatarEnc)
                                            }
                                        }
                                        if (nameOk && avatarOk) {
                                            currentRoomName = cleanName
                                            roomAvatarB64 = newAvatar
                                            withContext(Dispatchers.IO) {
                                                SavedRoomsStore.updateRoomInfo(
                                                    context = context,
                                                    roomId = roomId,
                                                    name = cleanName,
                                                    avatar = newAvatar,
                                                    ownerId = roomOwnerId,
                                                    myUid = myUid
                                                )
                                                ChatLocalCache.saveRoom(
                                                    context = context,
                                                    roomId = roomId,
                                                    messages = messages,
                                                    ownerId = roomOwnerId,
                                                    salt = roomSalt,
                                                    roomName = cleanName,
                                                    roomAvatar = newAvatar
                                                )
                                            }
                                            showEditRoomDialog = false
                                        } else {
                                            Toast.makeText(
                                                context,
                                                FirebaseRestClient.lastError ?: (if (isArabic) "فشل تحديث الغرفة" else "Failed to update room"),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                        savingRoom = false
                                    }
                                }
                            ) {
                                Text(if (isArabic) "حفظ" else "Save", color = palette.accent, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(enabled = !savingRoom, onClick = { showEditRoomDialog = false }) {
                                Text(if (isArabic) "إلغاء" else "Cancel", color = Color.Gray)
                            }
                        }
                    )
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    users.values.forEach { u ->
                        val isOnline = (System.currentTimeMillis() - (presence[u.uid] ?: 0L)) < 30_000L
                        val memberIsOwner = u.uid == roomOwnerId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showMembersDialog = false; viewingProfile = u }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AvatarCircle(u.avatar, u.name, 40.dp, palette.accent)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(u.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    if (memberIsOwner) Text("👑", fontSize = 13.sp)
                                }
                                if (u.bio.isNotBlank()) {
                                    Text(u.bio, color = Color(0xFF94A3B8), fontSize = 11.sp, maxLines = 1)
                                }
                            }
                            if (isOnline) {
                                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF34D399)))
                            }
                            if (isOwner && u.uid != myUid) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFEF4444).copy(alpha = 0.18f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    FirebaseRestClient.kickAndBanUser(roomId, u.uid)
                                                }
                                                syncNow()
                                                Toast.makeText(
                                                    context,
                                                    if (isArabic) "تم طرد وحظر ${u.name}" else "Kicked & banned ${u.name}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                ) {
                                    Text(
                                        text = if (isArabic) "طرد / حظر" else "Kick / Ban",
                                        color = Color(0xFFF87171),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (isOwner && bannedUids.isNotEmpty()) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Text(
                        text = if (isArabic) "المحظورون (${bannedUids.size})" else "Banned (${bannedUids.size})",
                        color = Color(0xFFF87171),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        bannedUids.forEach { bUid ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.04f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = users[bUid]?.name ?: bUid,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 13.sp
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = palette.accent.copy(alpha = 0.18f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    FirebaseRestClient.unbanUser(roomId, bUid)
                                                }
                                                syncNow()
                                            }
                                        }
                                ) {
                                    Text(
                                        text = if (isArabic) "فك الحظر" else "Unban",
                                        color = palette.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }

        if (confirmDeleteRoom) {
            AlertDialog(
                onDismissRequest = { confirmDeleteRoom = false },
                containerColor = palette.surface,
                title = { Text(if (isArabic) "حذف الغرفة للجميع؟" else "Delete Room for Everyone?", color = Color.White) },
                text = {
                    Text(
                        if (isArabic) "سيتم حذف الغرفة وجميع رسائلها نهائياً." else "This will permanently delete the room and all messages.",
                        color = Color(0xFF94A3B8)
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDeleteRoom = false
                        showMembersDialog = false
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                FirebaseRestClient.deleteRoom(roomId)
                                deleteRoomLocalCache(context, roomId)
                                SavedRoomsStore.removeRoom(context, roomId)
                            }
                            onQuickHide()
                        }
                    }) {
                        Text(if (isArabic) "حذف" else "Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteRoom = false }) {
                        Text(if (isArabic) "إلغاء" else "Cancel", color = Color.Gray)
                    }
                }
            )
        }
    }

    // Peer Profile Card Dialog
    viewingProfile?.let { u ->
        val isOnline = (System.currentTimeMillis() - (presence[u.uid] ?: 0L)) < 30_000L
        AlertDialog(
            onDismissRequest = { viewingProfile = null },
            containerColor = palette.surface,
            title = {},
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AvatarCircle(u.avatar, u.name, 88.dp, palette.accent)
                    Text(u.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (isOnline) (if (isArabic) "متصل الآن" else "Online now") else (if (isArabic) "آخر ظهور كان قريباً" else "Last seen recently"),
                        color = if (isOnline) Color(0xFF34D399) else Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                    if (u.bio.isNotBlank()) {
                        Text(u.bio, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingProfile = null }) {
                    Text(if (isArabic) "إغلاق" else "Close", color = palette.accent)
                }
            }
        )
    }

    // Full-screen Image Viewer
    viewingViewOnceMsg?.let { voMsg ->
        var remainingSec by remember(voMsg.fbKey) { mutableIntStateOf(voMsg.viewOnceSeconds) }
        fun closeAndLock() {
            val target = viewingViewOnceMsg ?: return
            viewingViewOnceMsg = null
            scope.launch {
                FirebaseRestClient.markViewOnceOpened(target, roomId, roomKey)
                syncNow()
            }
        }
        if (voMsg.viewOnceSeconds > 0) {
            LaunchedEffect(voMsg.fbKey) {
                while (remainingSec > 0) {
                    delay(1000L)
                    remainingSec -= 1
                }
                closeAndLock()
            }
        }
        Dialog(onDismissRequest = { closeAndLock() }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.95f))
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { closeAndLock() },
                contentAlignment = Alignment.Center
            ) {
                val bmp = remember(voMsg.mediaData) { decodeBase64Bitmap(voMsg.mediaData) }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(16.dp)
                    )
                }
                if (voMsg.viewOnceSeconds > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(20.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.7f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("${remainingSec}s", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }
    }

    viewingImageB64?.let { data ->
        val bmp = remember(data) { decodeBase64Bitmap(data) }
        Dialog(onDismissRequest = { viewingImageB64 = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black)
                    .clickable { viewingImageB64 = null }
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp)
                            .clip(CircleShape)
                            .clickable {
                                scope.launch(Dispatchers.IO) {
                                    val saved = saveImageToPicturesXo(context, bmp)
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(
                                            context,
                                            if (saved) (if (isArabic) "تم الحفظ" else "Saved")
                                            else (if (isArabic) "فشل الحفظ" else "Save failed"),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (isArabic) "حفظ في المعرض" else "Save to Gallery",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    // Theme Picker
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            containerColor = palette.surface,
            title = { Text(if (isArabic) "ثيم الدردشة" else "Chat Theme", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChatThemePalette.entries.forEach { t ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(t.bg)
                                .clickable { themeId = t.id; prefs.chatThemeId = t.id; showThemeDialog = false }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(t.accent))
                            Spacer(Modifier.width(10.dp))
                            Text(if (isArabic) t.labelAr else t.labelEn, color = Color.White)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    // Disappearing Messages Timer
    if (showTimerDialog) {
        val opts = listOf(0L to "Off", 30L to "30s", 300L to "5m", 3600L to "1h", 86400L to "24h")
        AlertDialog(
            onDismissRequest = { showTimerDialog = false },
            containerColor = palette.surface,
            title = { Text(if (isArabic) "الرسائل المؤقتة" else "Disappearing Messages", color = Color.White) },
            text = {
                Column {
                    opts.forEach { (sec, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                            .clickable { disappearSec = sec; prefs.disappearSeconds = sec; showTimerDialog = false }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(label, color = Color.White)
                            if (disappearSec == sec) Icon(Icons.Rounded.Check, null, tint = palette.accent)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
private fun EmptyChatCard(
    isArabic: Boolean,
    palette: ChatThemePalette,
    modifier: Modifier = Modifier
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.Asset("empty_chat_lottie.json"))
    Column(
        modifier = modifier
            .padding(horizontal = 32.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(palette.surface.copy(alpha = 0.82f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(26.dp))
            .padding(horizontal = 28.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (composition != null) {
            LottieAnimation(
                composition = composition,
                iterations = LottieConstants.IterateForever,
                modifier = Modifier.size(64.dp)
            )
        } else {
            AppleEmoji("✨", size = 36.dp)
        }
        Text(
            if (isArabic) "ما من رسائل هنا بعد..." else "No messages here yet...",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )
        Text(
            if (isArabic) "أرسل رسالة أو صورة لبدء المحادثة المشفّرة" else "Send a message or photo to start chatting",
            color = Color(0xFF94A3B8),
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TelegramDoodleBackground() {
    val tilePainter = painterResource(id = R.drawable.bg_telegram_doodle)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val tileSize = tilePainter.intrinsicSize
        val w = if (tileSize.width > 0f) tileSize.width else 180.dp.toPx()
        val h = if (tileSize.height > 0f) tileSize.height else 180.dp.toPx()
        var y = 0f
        while (y < size.height) {
            var x = 0f
            while (x < size.width) {
                translate(left = x, top = y) {
                    with(tilePainter) {
                        draw(size = androidx.compose.ui.geometry.Size(w, h))
                    }
                }
                x += w
            }
            y += h
        }
    }
}

@Composable
internal fun AvatarCircle(base64: String?, name: String, size: Dp, accent: Color) {
    val bmp = remember(base64) { if (!base64.isNullOrBlank()) decodeBase64Bitmap(base64) else null }
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(1.dp, accent.copy(alpha = 0.55f), CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(accent.copy(0.38f), Color(0xFF4F46E5).copy(0.38f)))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = name.trim().take(1).uppercase().ifEmpty { "X" },
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp
            )
        }
    }
}

@Composable
private fun MessageBubble(
    msg: ChatMessage,
    isMine: Boolean,
    isRead: Boolean,
    isFirstInGroup: Boolean = true,
    isLastInGroup: Boolean = true,
    senderLabel: String,
    senderAvatar: String?,
    palette: ChatThemePalette,
    isArabic: Boolean = true,
    isPlaying: Boolean,
    playbackSpeed: Float,
    onToggleSpeed: () -> Unit,
    onPlayAudio: () -> Unit,
    onRetry: () -> Unit = {},
    onOpenImage: () -> Unit,
    onAvatarClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeStr = remember(msg.time) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.time)) }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val bubbleShape = remember(isMine, isRtl, isFirstInGroup, isLastInGroup) {
        val outer = DesignTokens.RadiusBubble
        val tight = DesignTokens.RadiusBubbleTight
        val senderTop = if (isFirstInGroup) outer else tight
        val senderBottom = tight
        val isRightSide = if (isRtl) !isMine else isMine
        if (isRightSide) {
            RoundedCornerShape(
                topStart = outer,
                topEnd = senderTop,
                bottomStart = outer,
                bottomEnd = senderBottom
            )
        } else {
            RoundedCornerShape(
                topStart = senderTop,
                topEnd = outer,
                bottomStart = senderBottom,
                bottomEnd = outer
            )
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMine) {
            if (isLastInGroup) {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onAvatarClick)
                ) {
                    AvatarCircle(senderAvatar, senderLabel, 28.dp, palette.accent)
                }
            } else {
                Spacer(modifier = Modifier.width(34.dp))
            }
        }
        Column(horizontalAlignment = if (isMine) Alignment.End else Alignment.Start) {
            val bubbleBg = if (isMine) {
                Brush.horizontalGradient(listOf(palette.myBubble, palette.myBubbleEnd))
            } else {
                Brush.horizontalGradient(listOf(palette.otherBubble, palette.otherBubble))
            }
            Box(
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .clip(bubbleShape)
                    .background(bubbleBg)
                    .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, bubbleShape)
                    .clickable(onClick = onClick)
                    .padding(horizontal = DesignTokens.SpaceMd, vertical = DesignTokens.SpaceSm)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.SpaceXs)) {
                    if (senderLabel.isNotEmpty()) {
                        Text(senderLabel, color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    if (!msg.replyToText.isNullOrEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DesignTokens.RadiusSm))
                                .background(Color.Black.copy(alpha = 0.25f))
                                .padding(horizontal = DesignTokens.SpaceSm, vertical = DesignTokens.SpaceXs)
                        ) {
                            AppleEmojiText(
                                text = msg.replyToText,
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    when (msg.type) {
                        "image" -> {
                            if (msg.viewOnce) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(DesignTokens.RadiusMd))
                                        .background(Color.Black.copy(alpha = 0.25f))
                                        .clickable(enabled = !msg.viewOnceOpened, onClick = onOpenImage)
                                        .padding(horizontal = DesignTokens.SpaceMd, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.SpaceSm)
                                ) {
                                    Icon(
                                        if (msg.viewOnceOpened) Icons.Rounded.Lock else Icons.Rounded.VisibilityOff,
                                        contentDescription = null,
                                        tint = if (msg.viewOnceOpened) Color(0xFF94A3B8) else palette.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        if (msg.viewOnceOpened) {
                                            if (isArabic) "تم عرض الصورة" else "Photo opened"
                                        } else {
                                            val suffix = if (msg.viewOnceSeconds > 0) " (${msg.viewOnceSeconds}s)" else ""
                                            (if (isArabic) "صورة — عرض مرة واحدة" else "Photo — View Once") + suffix
                                        },
                                        color = if (msg.viewOnceOpened) Color(0xFF94A3B8) else Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            } else {
                                val bmp = remember(msg.mediaData) { decodeBase64Bitmap(msg.mediaData) }
                                if (bmp != null) {
                                    var imageVisible by remember(msg.fbKey, msg.localId) { mutableStateOf(false) }
                                    LaunchedEffect(bmp) { imageVisible = true }
                                    val imageAlpha by animateFloatAsState(
                                        targetValue = if (imageVisible) 1f else 0f,
                                        animationSpec = tween(240),
                                        label = "chatImageFade"
                                    )
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(175.dp)
                                            .clip(RoundedCornerShape(DesignTokens.RadiusMd))
                                            .graphicsLayer { alpha = imageAlpha }
                                            .clickable(onClick = onOpenImage)
                                    )
                                } else {
                                    AppleEmojiText(msg.text, color = Color.White, fontSize = 14.sp)
                                }
                            }
                        }
                        "audio" -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = rememberRipple(bounded = true)
                                        ) { onPlayAudio() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text("${(msg.audioDurationMs / 1000).coerceAtLeast(1)}s", color = Color.White, fontSize = 13.sp)
                                TextButton(onClick = onToggleSpeed, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                    Text("${playbackSpeed}x", color = palette.accent, fontSize = 12.sp)
                                }
                            }
                        }
                        else -> AppleEmojiText(msg.text, color = Color.White, fontSize = 14.sp)
                    }

                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (msg.edited) Text("edited", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
                        Text(timeStr, color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
                        if (isMine) {
                            when (msg.sendStatus) {
                                SendStatus.PENDING -> Icon(
                                    Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.65f),
                                    modifier = Modifier.size(13.dp)
                                )
                                SendStatus.FAILED -> Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = Color(0xFFF87171),
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clip(CircleShape)
                                        .clickable { onRetry() }
                                )
                                SendStatus.SENT -> Icon(
                                    if (isRead) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                                    contentDescription = null,
                                    tint = if (isRead) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (msg.reactions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface.copy(alpha = 0.85f))
                        .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    msg.reactions.values.distinct().forEach { e ->
                        AppleEmoji(e, size = 16.dp)
                    }
                }
            }
        }
    }
}

private fun decodeBase64Bitmap(data: String?): Bitmap? {
    if (data.isNullOrBlank()) return null
    return try {
        val raw = data.substringAfter("base64,", data)
        val bytes = Base64.decode(raw, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    }
}

private suspend fun compressUriToBase64(
    context: android.content.Context,
    uri: Uri,
    maxDim: Int,
    quality: Int
): String? = withContext(Dispatchers.IO) {
    try {
        val stream = context.contentResolver.openInputStream(uri) ?: return@withContext null
        val bmp = BitmapFactory.decodeStream(stream)
        stream.close()
        if (bmp == null) return@withContext null
        val scale = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height, 1f)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
        } else bmp
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }
}


private fun saveImageToPicturesXo(context: android.content.Context, bitmap: Bitmap): Boolean {
    return try {
        val filename = "XO_${System.currentTimeMillis()}.jpg"
        val resolver = context.contentResolver
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/XO")
                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        } ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        true
    } catch (_: Exception) {
        false
    }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
