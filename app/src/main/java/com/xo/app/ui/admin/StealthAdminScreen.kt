package com.xo.app.ui.admin

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import com.xo.app.data.AdminAccountSummary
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
    var accounts by remember { mutableStateOf<List<AdminAccountSummary>>(emptyList()) }
    var adminTab by remember { mutableIntStateOf(0) } // 0 = rooms, 1 = accounts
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
    var roomToDelete by remember { mutableStateOf<AdminRoomSummary?>(null) }
    var accountToDelete by remember { mutableStateOf<AdminAccountSummary?>(null) }
    var showClearChatConfirm by remember { mutableStateOf(false) }
    var showWipeStep1 by remember { mutableStateOf(false) }
    var pendingWipeMode by remember { mutableIntStateOf(0) } // 1 = accounts only, 2 = accounts + all rooms

    fun loadRooms() {
        scope.launch {
            loading = true
            rooms = FirebaseRestClient.fetchAllRooms()
            accounts = FirebaseRestClient.fetchAllAccounts()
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

    val filteredAccounts = remember(accounts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) accounts
        else accounts.filter {
            it.username.lowercase().contains(q) ||
                it.uid.lowercase().contains(q)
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
                        if (isArabic) "لوحة الإدارة المخفية (1)" else "Stealth Admin Panel (1)"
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
            // Search, Tabs & Mass Wipe bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(if (isArabic) "بحث في الغرف أو الحسابات..." else "Search rooms or accounts...", fontSize = 13.sp) },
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showWipeStep1 = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "المسح الشامل" else "Mass Wipe", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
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
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "تنظيف القديم" else "Clean Legacy", fontSize = 12.sp)
                    }
                }

                // Rooms / Accounts Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0F172A))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        if (isArabic) "الغرف (${rooms.size})" else "Rooms (${rooms.size})",
                        if (isArabic) "الحسابات (${accounts.size})" else "Accounts (${accounts.size})"
                    ).forEachIndexed { idx, label ->
                        val active = adminTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) Color(0xFF38BDF8).copy(alpha = 0.2f) else Color.Transparent)
                                .clickable { adminTab = idx }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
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
            } else if (adminTab == 0) {
                if (filteredRooms.isEmpty()) {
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
                                    Text(room.roomId, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            if (room.activeNow) (if (isArabic) "🟢 نشطة الآن" else "🟢 Active") else (if (room.adminKey != null) "🔑 E2EE" else "⚠️"),
                                            color = if (room.activeNow) Color(0xFF34D399) else Color(0xFF94A3B8),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFF43F5E).copy(alpha = 0.14f))
                                                .clickable { roomToDelete = room },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color(0xFFF43F5E), modifier = Modifier.size(16.dp))
                                        }
                                    }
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
                if (filteredAccounts.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (isArabic) "لا توجد حسابات مسجلة" else "No registered accounts",
                            color = Color(0xFF94A3B8)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(DesignTokens.SpaceLg),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.SpaceMd)
                    ) {
                        items(filteredAccounts, key = { it.username }) { acc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DesignTokens.CardShape)
                                    .background(Color(0xFF0F172A))
                                    .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, DesignTokens.CardShape)
                                    .padding(DesignTokens.SpaceLg),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("@${acc.username}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text("UID: ${acc.uid}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    Text(
                                        "${if (isArabic) "آخر دخول" else "Last login"}: ${if (acc.lastLoginAt > 0L) fmt.format(Date(acc.lastLoginAt)) else "-"}",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 10.sp
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFF43F5E).copy(alpha = 0.14f))
                                        .clickable { accountToDelete = acc },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Color(0xFFF43F5E), modifier = Modifier.size(18.dp))
                                }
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

    roomToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { roomToDelete = null },
            containerColor = Color(0xFF0F172A),
            title = { Text(if (isArabic) "حذف الغرفة" else "Delete Room", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isArabic) "هل تريد حذف الغرفة ${target.roomId} نهائياً؟" else "Permanently delete room ${target.roomId}?",
                    color = Color(0xFFCBD5E1)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val rid = target.roomId
                    roomToDelete = null
                    scope.launch {
                        if (FirebaseRestClient.deleteRoom(rid)) {
                            statusMsg = if (isArabic) "تم حذف الغرفة $rid" else "Deleted room $rid"
                            loadRooms()
                        }
                    }
                }) { Text(if (isArabic) "حذف" else "Delete", color = Color(0xFFF43F5E), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { roomToDelete = null }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    accountToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { accountToDelete = null },
            containerColor = Color(0xFF0F172A),
            title = { Text(if (isArabic) "حذف الحساب" else "Delete Account", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isArabic) "هل تريد حذف حساب @${target.username} نهائياً؟" else "Permanently delete account @${target.username}?",
                    color = Color(0xFFCBD5E1)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val uname = target.username
                    accountToDelete = null
                    scope.launch {
                        if (FirebaseRestClient.deleteAccount(uname)) {
                            statusMsg = if (isArabic) "تم حذف الحساب @$uname" else "Deleted @$uname"
                            loadRooms()
                        }
                    }
                }) { Text(if (isArabic) "حذف" else "Delete", color = Color(0xFFF43F5E), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { accountToDelete = null }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    if (showWipeStep1) {
        AlertDialog(
            onDismissRequest = { showWipeStep1 = false },
            containerColor = Color(0xFF0F172A),
            title = { Text(if (isArabic) "اختر نوع المسح الشامل" else "Choose Mass Wipe Mode", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .clickable {
                                showWipeStep1 = false
                                pendingWipeMode = 1
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            if (isArabic) "1. حذف الحسابات والبيانات فقط (مع الإبقاء على الغرف)"
                            else "1. Delete accounts & data only (keep rooms)",
                            color = Color(0xFFFBBF24),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            if (isArabic) "يحذف الحسابات العادية من accounts/ فقط مع الإبقاء على حجز اليوزر 1 والغرف."
                            else "Deletes normal accounts from accounts/ only; keeps rooms & user 1.",
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .clickable {
                                showWipeStep1 = false
                                pendingWipeMode = 2
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            if (isArabic) "2. حذف كل شيء (الحسابات + جميع الغرف نهائياً)"
                            else "2. Delete everything (accounts + all rooms permanently)",
                            color = Color(0xFFF87171),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            if (isArabic) "يمسح rooms/ و accounts/ العادية بالكامل مع الإبقاء على حجز اليوزر 1."
                            else "Wipes rooms/ and normal accounts/ completely; keeps user 1 reserved.",
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showWipeStep1 = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    if (pendingWipeMode != 0) {
        val wipeAll = pendingWipeMode == 2
        AlertDialog(
            onDismissRequest = { pendingWipeMode = 0 },
            containerColor = Color(0xFF0F172A),
            title = { Text(if (isArabic) "⚠️ تأكيد نهائي مزدوج" else "⚠️ Final Confirmation", color = Color(0xFFF43F5E), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (wipeAll) {
                        if (isArabic) "تحذير: سيتم حذف جميع الحسابات العادية وجميع الغرف والرسائل نهائياً دون إمكانية التراجع!"
                        else "Warning: All normal accounts, rooms, and messages will be permanently deleted!"
                    } else {
                        if (isArabic) "تحذير: سيتم حذف جميع الحسابات العادية نهائياً مع الإبقاء على الغرف وحجز اليوزر 1."
                        else "Warning: All normal accounts will be permanently deleted while keeping rooms and user 1."
                    },
                    color = Color(0xFFCBD5E1)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val mode = pendingWipeMode
                    pendingWipeMode = 0
                    scope.launch {
                        loading = true
                        val accOk = FirebaseRestClient.deleteAllNormalAccounts()
                        val roomsOk = if (mode == 2) FirebaseRestClient.deleteAllRooms() else true
                        statusMsg = if (accOk && roomsOk) {
                            if (mode == 2) {
                                if (isArabic) "تم مسح جميع الحسابات والغرف بنجاح" else "All accounts and rooms wiped"
                            } else {
                                if (isArabic) "تم مسح جميع الحسابات العادية مع الإبقاء على الغرف" else "All normal accounts wiped; rooms kept"
                            }
                        } else {
                            FirebaseRestClient.lastError ?: (if (isArabic) "حدث خطأ أثناء المسح" else "Wipe error")
                        }
                        loadRooms()
                    }
                }) {
                    Text(if (isArabic) "تنفيذ المسح" else "Execute Wipe", color = Color(0xFFF43F5E), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingWipeMode = 0 }) {
                    Text(if (isArabic) "تراجع" else "Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}
