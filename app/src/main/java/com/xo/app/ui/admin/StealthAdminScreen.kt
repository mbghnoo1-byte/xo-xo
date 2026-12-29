package com.xo.app.ui.admin

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xo.app.crypto.BondCrypto
import com.xo.app.data.AdminRoomSummary
import com.xo.app.data.ChatMessage
import com.xo.app.data.ChatUser
import com.xo.app.data.FirebaseRestClient
import com.xo.app.ui.theme.DesignTokens
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StealthAdminScreen(
    isArabic: Boolean,
    allowScreenshots: Boolean = false,
    onToggleAllowScreenshots: (Boolean) -> Unit = {},
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rooms by remember { mutableStateOf<List<AdminRoomSummary>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var statusMsg by remember { mutableStateOf("") }
    var selectedRoom by remember { mutableStateOf<AdminRoomSummary?>(null) }

    var roomMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var roomUsers by remember { mutableStateOf<Map<String, ChatUser>>(emptyMap()) }
    var roomBanned by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loadingRoom by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }
    var showDeleteRoomConfirm by remember { mutableStateOf(false) }
    var showClearChatConfirm by remember { mutableStateOf(false) }

    fun loadRooms() {
        scope.launch {
            loading = true
            rooms = FirebaseRestClient.fetchAllRooms()
            loading = false
        }
    }

    fun openRoomStealth(room: AdminRoomSummary) {
        selectedRoom = room
        loadingRoom = true
        scope.launch {
            val key = BondCrypto.unwrapRoomKeyForAdmin(room.adminKey)
            if (key != null) {
                roomMessages = FirebaseRestClient.fetchMessagesWithKey(room.roomId, key)
                roomUsers = FirebaseRestClient.fetchUsersWithKey(room.roomId, key)
            } else {
                roomMessages = emptyList()
                roomUsers = emptyMap()
            }
            roomBanned = FirebaseRestClient.fetchBannedUsers(room.roomId)
            loadingRoom = false
        }
    }

    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    fun exportRoomChat(room: AdminRoomSummary, msgs: List<ChatMessage>) {
        val sb = StringBuilder()
        sb.append("Room: ${room.roomId}\n")
        sb.append("Owner: ${room.ownerName.ifBlank { room.ownerId }}\n")
        sb.append("Messages: ${msgs.size}\n")
        sb.append("=".repeat(32)).append("\n\n")
        msgs.forEach { m ->
            val timeStr = if (m.time > 0L) fmt.format(Date(m.time)) else "-"
            val sender = m.senderName.ifBlank { m.from }
            val content = when (m.type) {
                "image" -> if (m.viewOnce) "[View-Once Photo]" else "[Photo]"
                "audio" -> "[Voice Note ${m.audioDurationMs / 1000}s]"
                else -> m.text
            }
            sb.append("[$timeStr] $sender: $content\n")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "XO Export - ${room.roomId}")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, if (isArabic) "تصدير المحادثة" else "Export Chat"))
    }

    LaunchedEffect(Unit) { loadRooms() }

    BackHandler {
        if (selectedRoom != null) {
            selectedRoom = null
        } else {
            onExit()
        }
    }

    val filteredRooms = remember(rooms, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) rooms
        else rooms.filter {
            it.roomId.lowercase().contains(q) ||
                it.ownerId.lowercase().contains(q) ||
                it.ownerName.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060913))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (selectedRoom != null) selectedRoom = null else onExit()
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (selectedRoom == null) {
                        if (isArabic) "لوحة الإدارة المخفية" else "Stealth Admin Panel"
                    } else {
                        "🕵️ ${selectedRoom!!.roomId}"
                    },
                    color = Color(0xFF38BDF8),
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (isArabic) "وضع تخفي كامل • بدون أثر أو إشعارات" else "Full stealth • no presence or alerts",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            }
            if (selectedRoom == null) {
                IconButton(onClick = { loadRooms() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color(0xFF38BDF8))
                }
            } else {
                IconButton(onClick = { exportRoomChat(selectedRoom!!, roomMessages) }) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null, tint = Color(0xFF34D399))
                }
                IconButton(onClick = { showMembersDialog = true }) {
                    Icon(Icons.Rounded.Group, contentDescription = null, tint = Color(0xFF38BDF8))
                }
                IconButton(onClick = { showClearChatConfirm = true }) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = Color(0xFFF59E0B))
                }
                IconButton(onClick = { showDeleteRoomConfirm = true }) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Color(0xFFF43F5E))
                }
            }
        }

        // Screenshot permission toggle (Admin only, default OFF/secure)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0B1220))
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (allowScreenshots) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (allowScreenshots) Color(0xFFF59E0B) else Color(0xFF34D399),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    if (isArabic) "السماح بتصوير الشاشة" else "Allow screenshots",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Switch(
                checked = allowScreenshots,
                onCheckedChange = onToggleAllowScreenshots
            )
        }

        if (selectedRoom == null) {
            // Search & Cleanup bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(if (isArabic) "بحث بالمعرّف أو اسم المنشئ..." else "Search by room ID or owner...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Color(0xFF38BDF8)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                Button(
                    onClick = {
                        scope.launch {
                            val ok = FirebaseRestClient.cleanupLegacyPublicChat()
                            statusMsg = if (ok) {
                                if (isArabic) "تم تنظيف بيانات public_chat القديمة" else "Legacy public_chat cleaned"
                            } else {
                                FirebaseRestClient.lastError ?: (if (isArabic) "تعذر التنظيف" else "Cleanup failed")
                            }
                            loadRooms()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isArabic) "تنظيف الغرف القديمة" else "Clean Legacy Data", fontSize = 12.sp)
                }
            }

            if (statusMsg.isNotEmpty()) {
                Text(
                    statusMsg,
                    color = Color(0xFF34D399),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF38BDF8))
                }
            } else if (filteredRooms.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (isArabic) "لا توجد غرف مطابقة" else "No matching rooms",
                        color = Color(0xFF94A3B8)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(DesignTokens.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.SpaceMd)
                ) {
                    items(filteredRooms, key = { it.roomId }) { room ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(DesignTokens.CardShape)
                                .background(Color(0xFF0F172A))
                                .border(
                                    DesignTokens.SubtleBorderWidth,
                                    if (room.activeNow) Color(0xFF34D399).copy(alpha = 0.4f) else DesignTokens.SubtleBorderColor,
                                    DesignTokens.CardShape
                                )
                                .clickable { openRoomStealth(room) }
                                .padding(DesignTokens.SpaceLg),
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.SpaceSm)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(room.roomId, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(
                                    if (room.activeNow) (if (isArabic) "🟢 نشطة الآن" else "🟢 Active") else (if (room.adminKey != null) "🔑 E2EE" else "⚠️"),
                                    color = if (room.activeNow) Color(0xFF34D399) else Color(0xFF94A3B8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                "${if (isArabic) "المنشئ" else "Owner"}: ${room.ownerName.ifBlank { "-" }} (${room.ownerId.ifBlank { "-" }})",
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("💬 ${room.messageCount}", color = Color(0xFF94A3B8), fontSize = 12.sp)
                                Text("🖼️ ${room.imageCount}", color = Color(0xFF94A3B8), fontSize = 12.sp)
                                Text("🎙️ ${room.audioCount}", color = Color(0xFF94A3B8), fontSize = 12.sp)
                                Text("👥 ${room.memberCount}", color = Color(0xFF94A3B8), fontSize = 12.sp)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${if (isArabic) "إنشاء" else "Created"}: ${if (room.createdAt > 0L) fmt.format(Date(room.createdAt)) else "-"}",
                                    color = Color(0xFF64748B), fontSize = 10.sp
                                )
                                Text(
                                    "${if (isArabic) "آخر نشاط" else "Last"}: ${if (room.lastActivity > 0L) fmt.format(Date(room.lastActivity)) else "-"}",
                                    color = Color(0xFF38BDF8), fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Stealth room message viewer
            if (loadingRoom) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF38BDF8))
                }
            } else if (roomMessages.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (isArabic) "لا توجد رسائل قابلة لفك التشفير" else "No decryptable messages",
                        color = Color(0xFF94A3B8)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(roomMessages, key = { it.fbKey }) { msg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF17212B))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${msg.senderName.ifBlank { msg.from }} • ${if (msg.time > 0L) fmt.format(Date(msg.time)) else ""}",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    when (msg.type) {
                                        "image" -> if (msg.viewOnce) {
                                            if (isArabic) "[صورة عرض مرة واحدة]" else "[View-Once Photo]"
                                        } else {
                                            if (isArabic) "[صورة]" else "[Image]"
                                        }
                                        "audio" -> if (isArabic) "[بصمة صوتية ${msg.audioDurationMs / 1000}ث]" else "[Audio ${msg.audioDurationMs / 1000}s]"
                                        else -> msg.text
                                    },
                                    color = Color.White,
                                    fontSize = 14.sp
                                )
                            }
                            IconButton(onClick = {
                                val rid = selectedRoom?.roomId ?: return@IconButton
                                scope.launch {
                                    if (FirebaseRestClient.deleteMessage(msg.fbKey, rid)) {
                                        roomMessages = roomMessages.filterNot { it.fbKey == msg.fbKey }
                                    }
                                }
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color(0xFFF43F5E), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMembersDialog && selectedRoom != null) {
        val rid = selectedRoom!!.roomId
        val ownerId = selectedRoom!!.ownerId
        val allUids = (roomUsers.keys + roomBanned).distinct()
        AlertDialog(
            onDismissRequest = { showMembersDialog = false },
            containerColor = Color(0xFF0F172A),
            title = { Text(if (isArabic) "الأعضاء والمحظورين" else "Members & Banned", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (allUids.isEmpty()) {
                        Text(if (isArabic) "لا يوجد أعضاء" else "No members", color = Color(0xFF94A3B8))
                    } else {
                        allUids.forEach { uid ->
                            val user = roomUsers[uid]
                            val isBanned = roomBanned.contains(uid)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        (if (uid == ownerId) "👑 " else "") + (user?.name ?: uid),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        if (isBanned) (if (isArabic) "محظور" else "Banned") else uid,
                                        color = if (isBanned) Color(0xFFF43F5E) else Color(0xFF94A3B8),
                                        fontSize = 11.sp
                                    )
                                }
                                if (isBanned) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            if (FirebaseRestClient.unbanUser(rid, uid)) {
                                                roomBanned = roomBanned - uid
                                            }
                                        }
                                    }) {
                                        Text(if (isArabic) "فك الحظر" else "Unban", color = Color(0xFF34D399), fontSize = 12.sp)
                                    }
                                } else {
                                    TextButton(onClick = {
                                        scope.launch {
                                            if (FirebaseRestClient.banUser(rid, uid)) {
                                                roomBanned = roomBanned + uid
                                            }
                                        }
                                    }) {
                                        Text(if (isArabic) "طرد/حظر" else "Ban", color = Color(0xFFF43F5E), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMembersDialog = false }) {
                    Text(if (isArabic) "إغلاق" else "Close", color = Color(0xFF38BDF8))
                }
            }
        )
    }

    if (showClearChatConfirm && selectedRoom != null) {
        val rid = selectedRoom!!.roomId
        AlertDialog(
            onDismissRequest = { showClearChatConfirm = false },
            containerColor = Color(0xFF0F172A),
            title = { Text(if (isArabic) "مسح المحادثة" else "Clear Chat", color = Color.White) },
            text = { Text(if (isArabic) "سيتم حذف جميع رسائل هذه الغرفة نهائياً." else "All messages in this room will be permanently deleted.", color = Color(0xFFCBD5E1)) },
            confirmButton = {
                TextButton(onClick = {
                    showClearChatConfirm = false
                    scope.launch {
                        if (FirebaseRestClient.clearAllMessages(rid)) roomMessages = emptyList()
                    }
                }) { Text(if (isArabic) "تأكيد" else "Confirm", color = Color(0xFFF43F5E)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatConfirm = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    if (showDeleteRoomConfirm && selectedRoom != null) {
        val rid = selectedRoom!!.roomId
        AlertDialog(
            onDismissRequest = { showDeleteRoomConfirm = false },
            containerColor = Color(0xFF0F172A),
            title = { Text(if (isArabic) "حذف الغرفة نهائياً" else "Delete Room", color = Color.White) },
            text = { Text(if (isArabic) "هل أنت متأكد من حذف الغرفة بالكامل؟" else "Are you sure you want to permanently delete this room?", color = Color(0xFFCBD5E1)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteRoomConfirm = false
                    scope.launch {
                        if (FirebaseRestClient.deleteRoom(rid)) {
                            selectedRoom = null
                            loadRooms()
                        }
                    }
                }) { Text(if (isArabic) "حذف" else "Delete", color = Color(0xFFF43F5E)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteRoomConfirm = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}
