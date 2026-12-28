package com.xo.app.ui.admin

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xo.app.crypto.BondCrypto
import com.xo.app.data.AdminRoomSummary
import com.xo.app.data.ChatMessage
import com.xo.app.data.ChatUser
import com.xo.app.data.FirebaseRestClient
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StealthAdminScreen(
    isArabic: Boolean,
    onExit: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var rooms by remember { mutableStateOf<List<AdminRoomSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var statusMsg by remember { mutableStateOf("") }
    var selectedRoom by remember { mutableStateOf<AdminRoomSummary?>(null) }

    // Selected room stealth inspection state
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

    LaunchedEffect(Unit) { loadRooms() }

    val fmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }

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

        if (selectedRoom == null) {
            // Cleanup legacy public_chat bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            val ok = FirebaseRestClient.cleanupLegacyPublicChat()
                            statusMsg = if (ok) {
                                if (isArabic) "تم تنظيف بيانات public_chat القديمة" else "Legacy public_chat cleaned"
                            } else {
                                if (isArabic) "تعذر التنظيف" else "Cleanup failed"
                            }
                            loadRooms()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier.weight(1f)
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
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF38BDF8))
                }
            } else if (rooms.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (isArabic) "لا توجد غرف نشطة حالياً" else "No active rooms",
                        color = Color(0xFF94A3B8)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(rooms, key = { it.roomId }) { room ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF0F172A))
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                                .clickable { openRoomStealth(room) }
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    room.roomId,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    if (room.adminKey != null) "🔑 E2EE" else "⚠️",
                                    color = Color(0xFF34D399),
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${if (isArabic) "الرسائل" else "Msgs"}: ${room.messageCount}",
                                    color = Color(0xFF94A3B8), fontSize = 12.sp
                                )
                                Text(
                                    "${if (isArabic) "الأعضاء" else "Members"}: ${room.memberCount}",
                                    color = Color(0xFF94A3B8), fontSize = 12.sp
                                )
                                Text(
                                    if (room.lastActivity > 0L) fmt.format(Date(room.lastActivity)) else "-",
                                    color = Color(0xFF38BDF8), fontSize = 12.sp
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
                                        "image" -> if (isArabic) "[صورة]" else "[Image]"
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
        AlertDialog(
            onDismissRequest = { showMembersDialog = false },
            containerColor = Color(0xFF0F172A),
            title = { Text(if (isArabic) "أعضاء الغرفة" else "Room Members", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (roomUsers.isEmpty()) {
                        Text(if (isArabic) "لا يوجد أعضاء" else "No members", color = Color(0xFF94A3B8))
                    } else {
                        roomUsers.values.forEach { user ->
                            val isBanned = roomBanned.contains(user.uid)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        (if (user.uid == ownerId) "👑 " else "") + user.name,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        if (isBanned) (if (isArabic) "محظور" else "Banned") else user.uid,
                                        color = if (isBanned) Color(0xFFF43F5E) else Color(0xFF94A3B8),
                                        fontSize = 11.sp
                                    )
                                }
                                if (!isBanned) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            if (FirebaseRestClient.banUser(rid, user.uid)) {
                                                roomBanned = roomBanned + user.uid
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
