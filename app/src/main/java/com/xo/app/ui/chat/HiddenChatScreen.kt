package com.xo.app.ui.chat

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.xo.app.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenChatScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    onQuickHide: () -> Unit
) {
    BackHandler { onQuickHide() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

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

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var disappearSec by remember { mutableLongStateOf(prefs.disappearSeconds) }

    // Voice recording state
    var isRecording by remember { mutableStateOf(false) }
    var recordStartMs by remember { mutableLongStateOf(0L) }
    var recorderRef by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFileRef by remember { mutableStateOf<File?>(null) }

    // Voice playback state
    var playingKey by remember { mutableStateOf<String?>(null) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var playerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    val myUid = remember { prefs.uid }

    fun stopAudioPlayback() {
        try {
            playerRef?.stop()
            playerRef?.release()
        } catch (_: Exception) {
        }
        playerRef = null
        playingKey = null
    }

    DisposableEffect(Unit) {
        onDispose {
            stopAudioPlayback()
            try { recorderRef?.release() } catch (_: Exception) {}
        }
    }

    // Periodic Firebase sync
    LaunchedEffect(Unit) {
        FirebaseRestClient.upsertUser(myUid, prefs.username, prefs.bio)
        while (isActive) {
            FirebaseRestClient.pingPresence(myUid)
            FirebaseRestClient.pingReadReceipt(myUid)
            val msgs = FirebaseRestClient.fetchMessages()
            val u = FirebaseRestClient.fetchUsers()
            val p = FirebaseRestClient.fetchPresence()
            val t = FirebaseRestClient.fetchTyping(myUid)
            val r = FirebaseRestClient.fetchReads()
            val pin = FirebaseRestClient.fetchPinned()
            val call = FirebaseRestClient.fetchCallState()

            messages = msgs
            users = u
            presence = p
            typingUids = t
            reads = r
            pinned = pin
            incomingCall = call
            delay(2_500L)
        }
    }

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

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val b64 = withContext(Dispatchers.IO) {
                    try {
                        val stream = context.contentResolver.openInputStream(uri) ?: return@withContext null
                        val bmp = BitmapFactory.decodeStream(stream)
                        stream.close()
                        if (bmp == null) return@withContext null
                        val maxDim = 960
                        val scale = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height, 1f)
                        val scaled = if (scale < 1f) {
                            Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
                        } else bmp
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
                        "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    } catch (_: Exception) {
                        null
                    }
                }
                if (b64 != null) {
                    val now = System.currentTimeMillis()
                    FirebaseRestClient.sendMessage(
                        ChatMessage(
                            fbKey = "",
                            from = myUid,
                            senderName = prefs.username,
                            text = if (isArabic) "📷 صورة" else "📷 Photo",
                            time = now,
                            type = "image",
                            mediaData = b64,
                            expiresAt = if (disappearSec > 0) now + disappearSec * 1000L else 0L
                        )
                    )
                }
            }
        }
    }

    fun sendText() {
        val text = input.trim()
        if (text.isEmpty()) return
        input = ""
        val editTarget = editingMsg
        val replyTarget = replyTo
        editingMsg = null
        replyTo = null
        scope.launch {
            FirebaseRestClient.setTyping(myUid, false)
            if (editTarget != null) {
                FirebaseRestClient.editMessage(editTarget, text)
            } else {
                val now = System.currentTimeMillis()
                FirebaseRestClient.sendMessage(
                    ChatMessage(
                        fbKey = "",
                        from = myUid,
                        senderName = prefs.username,
                        text = text,
                        time = now,
                        type = "text",
                        replyToKey = replyTarget?.fbKey,
                        replyToText = replyTarget?.text?.take(80),
                        expiresAt = if (disappearSec > 0) now + disappearSec * 1000L else 0L
                    )
                )
                if (displayedMessages.isNotEmpty()) {
                    listState.animateScrollToItem(displayedMessages.size)
                }
            }
        }
    }

    fun toggleRecording() {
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
                rec.setAudioEncodingBitRate(64_000)
                rec.setAudioSamplingRate(22_050)
                rec.setOutputFile(file.absolutePath)
                rec.prepare()
                rec.start()
                recorderRef = rec
                recordFileRef = file
                recordStartMs = System.currentTimeMillis()
                isRecording = true
            } catch (_: Exception) {
                isRecording = false
            }
        } else {
            val file = recordFileRef
            val duration = System.currentTimeMillis() - recordStartMs
            isRecording = false
            try {
                recorderRef?.stop()
                recorderRef?.release()
            } catch (_: Exception) {
            }
            recorderRef = null
            if (file != null && file.exists() && duration > 400L) {
                scope.launch {
                    val b64 = withContext(Dispatchers.IO) {
                        "data:audio/mp4;base64," + Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                    }
                    file.delete()
                    val now = System.currentTimeMillis()
                    FirebaseRestClient.sendMessage(
                        ChatMessage(
                            fbKey = "",
                            from = myUid,
                            senderName = prefs.username,
                            text = if (isArabic) "🎤 بصمة صوتية" else "🎤 Voice note",
                            time = now,
                            type = "audio",
                            mediaData = b64,
                            audioDurationMs = duration,
                            expiresAt = if (disappearSec > 0) now + disappearSec * 1000L else 0L
                        )
                    )
                }
            }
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
            } ?: return@launch
            try {
                val mp = MediaPlayer().apply {
                    setDataSource(tmp.absolutePath)
                    prepare()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        playbackParams = playbackParams.setSpeed(playbackSpeed)
                    }
                    setOnCompletionListener { stopAudioPlayback() }
                    start()
                }
                playerRef = mp
                playingKey = msg.fbKey
            } catch (_: Exception) {
                stopAudioPlayback()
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

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.surface),
                title = {
                    Column {
                        Text(
                            if (isArabic) "المحادثة الآمنة" else "Secure Chat",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val subtitle = when {
                            typingUids.isNotEmpty() -> if (isArabic) "يكتب الآن..." else "typing..."
                            onlineCount > 0 -> if (isArabic) "متصل ($onlineCount)" else "Online ($onlineCount)"
                            else -> if (isArabic) "مشفّر E2EE" else "Encrypted E2EE"
                        }
                        Text(subtitle, color = palette.accent, fontSize = 12.sp)
                    }
                },
                actions = {
                    IconButton(onClick = { showSearch = !showSearch }) {
                        Icon(Icons.Default.Search, contentDescription = null, tint = Color.White)
                    }
                    IconButton(onClick = { showTimerDialog = true }) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = if (disappearSec > 0) palette.accent else Color.White)
                    }
                    IconButton(onClick = { showThemeDialog = true }) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = Color.White)
                    }
                    IconButton(onClick = {
                        scope.launch {
                            FirebaseRestClient.startCallSignal(myUid, prefs.username)
                        }
                    }) {
                        Icon(Icons.Default.Call, contentDescription = null, tint = Color.White)
                    }
                    IconButton(onClick = { exportBackup() }) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = Color.White)
                    }
                    IconButton(onClick = onQuickHide) {
                        Icon(Icons.Default.VisibilityOff, contentDescription = "Hide", tint = Color(0xFFF43F5E))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(palette.bg)
        ) {
            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(if (isArabic) "بحث في الرسائل..." else "Search messages...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            if (incomingCall != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF064E3B))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isArabic) "مكالمة صوتية نشطة" else "Voice call active",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { scope.launch { FirebaseRestClient.endCallSignal() } }) {
                        Text(if (isArabic) "إنهاء" else "End", color = Color(0xFFFCA5A5))
                    }
                }
            }

            pinned?.let { pin ->
                if (pin.text.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surface.copy(alpha = 0.9f))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.PushPin, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(pin.text, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { scope.launch { FirebaseRestClient.setPinned(null) } }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                items(displayedMessages, key = { it.fbKey }) { msg ->
                    val isMine = msg.from == myUid
                    val isRead = isMine && otherReadTs >= msg.time
                    MessageBubble(
                        msg = msg,
                        isMine = isMine,
                        isRead = isRead,
                        senderLabel = if (isMine) "" else (users[msg.from]?.name ?: msg.senderName),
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
                        onOpenImage = { viewingImageB64 = msg.mediaData },
                        onClick = { selectedMsg = msg }
                    )
                }
            }

            // Reply / Edit Banner
            if (replyTo != null || editingMsg != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editingMsg != null) (if (isArabic) "تعديل: ${editingMsg?.text}" else "Editing: ${editingMsg?.text}")
                        else (if (isArabic) "رد على: ${replyTo?.text}" else "Reply: ${replyTo?.text}"),
                        color = palette.accent,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { replyTo = null; editingMsg = null }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Composer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = { imagePicker.launch("image/*") }) {
                    Icon(Icons.Default.Image, contentDescription = null, tint = palette.accent)
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        scope.launch { FirebaseRestClient.setTyping(myUid, it.isNotBlank()) }
                    },
                    placeholder = { Text(if (isArabic) "اكتب رسالة..." else "Type a message...", fontSize = 14.sp) },
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    shape = RoundedCornerShape(22.dp)
                )
                if (input.isBlank()) {
                    IconButton(
                        onClick = { toggleRecording() },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isRecording) Color(0xFFF43F5E) else palette.accent.copy(alpha = 0.2f))
                    ) {
                        Icon(
                            if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = null,
                            tint = if (isRecording) Color.White else palette.accent
                        )
                    }
                } else {
                    IconButton(
                        onClick = { sendText() },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.accent)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = palette.bg)
                    }
                }
            }
        }
    }

    // Message Action Dialog (Reply, Edit, Pin, Delete, Reactions)
    selectedMsg?.let { msg ->
        val reactions = listOf("❤️", "😂", "👍", "🔥", "😮", "😢")
        AlertDialog(
            onDismissRequest = { selectedMsg = null },
            containerColor = palette.surface,
            title = {
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    reactions.forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 24.sp,
                            modifier = Modifier.clickable {
                                scope.launch { FirebaseRestClient.setReaction(msg.fbKey, myUid, emoji) }
                                selectedMsg = null
                            }
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { replyTo = msg; selectedMsg = null }) {
                        Text(if (isArabic) "رد" else "Reply", color = Color.White)
                    }
                    if (msg.from == myUid && msg.type == "text") {
                        TextButton(onClick = { editingMsg = msg; input = msg.text; selectedMsg = null }) {
                            Text(if (isArabic) "تعديل" else "Edit", color = Color.White)
                        }
                    }
                    TextButton(onClick = {
                        scope.launch {
                            FirebaseRestClient.setPinned(PinnedMessage(msg.fbKey, msg.text, msg.from))
                        }
                        selectedMsg = null
                    }) {
                        Text(if (isArabic) "تثبيت الرسالة" else "Pin Message", color = palette.accent)
                    }
                    if (msg.from == myUid) {
                        TextButton(onClick = {
                            scope.launch { FirebaseRestClient.deleteMessage(msg.fbKey) }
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

    // Full-screen Image Viewer
    viewingImageB64?.let { data ->
        val bmp = remember(data) {
            try {
                val raw = data.substringAfter("base64,", data)
                val bytes = Base64.decode(raw, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (_: Exception) {
                null
            }
        }
        Dialog(onDismissRequest = { viewingImageB64 = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
                    .clickable { viewingImageB64 = null }
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().padding(8.dp)
                    )
                }
            }
        }
    }

    // Theme Picker Dialog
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
                                .clickable {
                                    themeId = t.id
                                    prefs.chatThemeId = t.id
                                    showThemeDialog = false
                                }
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

    // Disappearing Messages Timer Dialog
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
                                .clickable {
                                    disappearSec = sec
                                    prefs.disappearSeconds = sec
                                    showTimerDialog = false
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(label, color = Color.White)
                            if (disappearSec == sec) Icon(Icons.Default.Check, contentDescription = null, tint = palette.accent)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
private fun MessageBubble(
    msg: ChatMessage,
    isMine: Boolean,
    isRead: Boolean,
    senderLabel: String,
    palette: ChatThemePalette,
    isPlaying: Boolean,
    playbackSpeed: Float,
    onToggleSpeed: () -> Unit,
    onPlayAudio: () -> Unit,
    onOpenImage: () -> Unit,
    onClick: () -> Unit
) {
    val timeStr = remember(msg.time) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.time))
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 290.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isMine) palette.myBubble else palette.otherBubble)
                .clickable { onClick() }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (senderLabel.isNotEmpty()) {
                    Text(senderLabel, color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                if (!msg.replyToText.isNullOrEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.25f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(msg.replyToText, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                when (msg.type) {
                    "image" -> {
                        val bmp = remember(msg.mediaData) {
                            try {
                                val raw = (msg.mediaData ?: "").substringAfter("base64,", "")
                                val bytes = Base64.decode(raw, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            } catch (_: Exception) {
                                null
                            }
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenImage() }
                            )
                        } else {
                            Text(msg.text, color = Color.White, fontSize = 14.sp)
                        }
                    }
                    "audio" -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(onClick = onPlayAudio, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                            }
                            Text(
                                "${(msg.audioDurationMs / 1000).coerceAtLeast(1)}s",
                                color = Color.White,
                                fontSize = 13.sp
                            )
                            TextButton(onClick = onToggleSpeed, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Text("${playbackSpeed}x", color = palette.accent, fontSize = 12.sp)
                            }
                        }
                    }
                    else -> Text(msg.text, color = Color.White, fontSize = 14.sp)
                }

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (msg.edited) Text("edited", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
                    Text(timeStr, color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
                    if (isMine) {
                        Icon(
                            if (isRead) Icons.Default.DoneAll else Icons.Default.Done,
                            contentDescription = null,
                            tint = if (isRead) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
        if (msg.reactions.isNotEmpty()) {
            Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                msg.reactions.values.distinct().forEach { e ->
                    Text(e, fontSize = 13.sp)
                }
            }
        }
    }
}
