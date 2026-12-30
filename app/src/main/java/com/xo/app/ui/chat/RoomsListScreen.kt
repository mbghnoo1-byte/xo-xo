package com.xo.app.ui.chat

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.messaging.FirebaseMessaging
import com.xo.app.crypto.BondCrypto
import com.xo.app.data.FirebaseRestClient
import com.xo.app.data.PreferencesStore
import com.xo.app.data.SavedRoom
import com.xo.app.data.SavedRoomsStore
import com.xo.app.data.clearAllRoomLocalCaches
import com.xo.app.data.deleteRoomLocalCache
import com.xo.app.ui.theme.DesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RoomsListScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    onOpenRoom: (SavedRoom) -> Unit,
    onOpenStealthAdmin: () -> Unit,
    onPanicExit: () -> Unit,
    onLogout: () -> Unit = {}
) {
    BackHandler {
        BondCrypto.clearMemoryCaches()
        onPanicExit()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val myUid = remember { prefs.uid }

    var rooms by remember { mutableStateOf<List<SavedRoom>>(emptyList()) }
    var showAddSheet by remember { mutableStateOf(false) }
    var actionRoom by remember { mutableStateOf<SavedRoom?>(null) }
    var showDeleteConfirm by remember { mutableStateOf<SavedRoom?>(null) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    val bg = DesignTokens.ChatBg
    val surface = DesignTokens.ChatSurface
    val accent = DesignTokens.ChatAccent

    fun reloadRooms() {
        rooms = SavedRoomsStore.loadRooms(context)
    }

    fun syncRoomsToAccount() {
        val uname = prefs.loggedInUsername
        val pKey = BondCrypto.getActiveProfileKey()
        if (uname.isNotBlank() && pKey != null) {
            val currentRooms = SavedRoomsStore.loadRooms(context)
            scope.launch(Dispatchers.IO) {
                FirebaseRestClient.patchAccountSavedRooms(uname, pKey, currentRooms)
            }
        }
    }

    LaunchedEffect(Unit) {
        reloadRooms()
    }

    fun registerFcmForSavedRooms() {
        if (prefs.isStealthAdminMode) return
        val roomIds = SavedRoomsStore.loadRooms(context).map { it.roomId }.distinct()
        if (roomIds.isEmpty()) return
        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful && !prefs.isStealthAdminMode) {
                    val token = task.result
                    if (!token.isNullOrBlank()) {
                        scope.launch(Dispatchers.IO) {
                            for (roomId in roomIds) {
                                if (prefs.isStealthAdminMode) break
                                FirebaseRestClient.saveFcmToken(myUid, token, roomId)
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    Scaffold(
        containerColor = bg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(surface.copy(alpha = 0.96f))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF1D4ED8), accent))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = if (isArabic) "الغرف المشفرة" else "Encrypted Rooms",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (prefs.loggedInUsername.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = rememberRipple(bounded = true)
                                ) { showLogoutConfirm = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Logout,
                                contentDescription = if (isArabic) "تسجيل خروج" else "Logout",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444).copy(alpha = 0.16f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = rememberRipple(bounded = true)
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                BondCrypto.clearMemoryCaches()
                                onPanicExit()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ExitToApp,
                                contentDescription = null,
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isArabic) "خروج طارئ" else "Panic Exit",
                                color = Color(0xFFF87171),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                shape = CircleShape,
                containerColor = accent,
                contentColor = Color(0xFF061018),
                modifier = Modifier
                    .navigationBarsPadding()
                    .size(58.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(28.dp))
            }
        }
    ) { padding ->
        if (rooms.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.ChatBubbleOutline,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Text(
                        text = if (isArabic) "لا توجد غرف محفوظة بعد" else "No saved rooms yet",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isArabic) "اضغط على (+) لإنشاء غرفة جديدة أو الانضمام برمز سري" else "Tap (+) to create a room or join with a PIN",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = DesignTokens.SpaceMd, vertical = DesignTokens.SpaceSm),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.SpaceSm)
            ) {
                items(rooms, key = { it.roomId }) { room ->
                    val timeStr = remember(room.lastTimestamp) {
                        if (room.lastTimestamp <= 0L) ""
                        else SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(room.lastTimestamp))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItemPlacement()
                            .clip(DesignTokens.CardShape)
                            .background(surface)
                            .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, DesignTokens.CardShape)
                            .combinedClickable(
                                onClick = {
                                    prefs.currentRoomPin = room.secretPinOrKey
                                    registerFcmForSavedRooms()
                                    onOpenRoom(room)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    actionRoom = room
                                }
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AvatarCircle(
                            base64 = room.avatar,
                            name = room.name.ifBlank { "R" },
                            size = 48.dp,
                            accent = accent
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = room.name,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (room.isOwner) {
                                    Text("👑", fontSize = 13.sp)
                                }
                            }
                            Text(
                                text = room.lastMessage.ifBlank { if (isArabic) "اضغط لفتح المحادثة" else "Tap to open chat" },
                                color = Color(0xFF94A3B8),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (timeStr.isNotBlank()) {
                            Text(
                                text = timeStr,
                                color = Color(0xFF64748B),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        var mode by remember { mutableIntStateOf(0) } // 0 = create, 1 = join
        var roomNameInput by remember { mutableStateOf("") }
        var pinInput by remember { mutableStateOf("") }
        var loading by remember { mutableStateOf(false) }
        var errorText by remember { mutableStateOf("") }

        ModalBottomSheet(
            onDismissRequest = { if (!loading) showAddSheet = false },
            containerColor = surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        if (isArabic) "إنشاء غرفة جديدة" else "Create Room",
                        if (isArabic) "انضمام لغرفة" else "Join Room"
                    ).forEachIndexed { idx, label ->
                        val active = mode == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (active) accent.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable(enabled = !loading) {
                                    mode = idx
                                    errorText = ""
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) accent else Color(0xFF94A3B8),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                if (mode == 0) {
                    OutlinedTextField(
                        value = roomNameInput,
                        onValueChange = { if (it.length <= 40) roomNameInput = it },
                        label = { Text(if (isArabic) "اسم الغرفة" else "Room Name") },
                        singleLine = true,
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 20) pinInput = it },
                    label = { Text(if (isArabic) "الرمز السري / الباسورد (4+)" else "Password / PIN (4+)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorText.isNotBlank()) {
                    Text(errorText, color = Color(0xFFF87171), fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        val cleanPin = pinInput.trim()
                        if (cleanPin.length < 4) {
                            errorText = if (isArabic) "أدخل باسورد من 4 خانات على الأقل" else "Enter at least 4 characters"
                            return@Button
                        }
                        if (mode == 0) {
                            val cleanName = roomNameInput.trim()
                            if (cleanName.isBlank()) {
                                errorText = if (isArabic) "أدخل اسم الغرفة" else "Enter room name"
                                return@Button
                            }
                            if (BondCrypto.isAdminPin(cleanPin)) {
                                errorText = if (isArabic) "هذا الرمز محجوز ولا يمكن استخدامه" else "This PIN is reserved"
                                return@Button
                            }
                            loading = true
                            errorText = ""
                            scope.launch {
                                val roomId = BondCrypto.sha256RoomId(cleanPin)
                                val res = withContext(Dispatchers.IO) {
                                    FirebaseRestClient.createRoomWithMeta(roomId, cleanPin, myUid, cleanName)
                                }
                                loading = false
                                when (res.status) {
                                    FirebaseRestClient.RoomActionStatus.SUCCESS -> {
                                        val saved = SavedRoom(
                                            roomId = roomId,
                                            name = cleanName,
                                            ownerId = myUid,
                                            lastMessage = "",
                                            lastTimestamp = res.meta?.createdAt ?: System.currentTimeMillis(),
                                            isOwner = true,
                                            secretPinOrKey = cleanPin
                                        )
                                        SavedRoomsStore.upsertRoom(context, saved)
                                        syncRoomsToAccount()
                                        prefs.currentRoomPin = cleanPin
                                        registerFcmForSavedRooms()
                                        reloadRooms()
                                        showAddSheet = false
                                        onOpenRoom(saved)
                                    }
                                    FirebaseRestClient.RoomActionStatus.ALREADY_EXISTS -> {
                                        errorText = if (isArabic) "غرفة بهذا الرمز موجودة مسبقاً، استخدم الانضمام" else "Room already exists, use Join"
                                    }
                                    else -> {
                                        errorText = res.error ?: (if (isArabic) "خطأ بالشبكة" else "Network error")
                                    }
                                }
                            }
                        } else {
                            if (BondCrypto.isAdminPin(cleanPin)) {
                                showAddSheet = false
                                onOpenStealthAdmin()
                                return@Button
                            }
                            loading = true
                            errorText = ""
                            scope.launch {
                                val roomId = BondCrypto.sha256RoomId(cleanPin)
                                val res = withContext(Dispatchers.IO) {
                                    FirebaseRestClient.joinRoomCheck(roomId, cleanPin, myUid)
                                }
                                loading = false
                                when (res.status) {
                                    FirebaseRestClient.RoomActionStatus.SUCCESS -> {
                                        val ownerId = res.meta?.ownerId ?: ""
                                        val resolvedName = res.roomName.ifBlank { if (isArabic) "غرفة" else "Room" }
                                        val salt = res.meta?.salt ?: ""
                                        val fetchedAvatar = if (salt.isNotBlank()) {
                                            withContext(Dispatchers.IO) {
                                                val key = BondCrypto.deriveRoomKey(cleanPin, salt)
                                                FirebaseRestClient.fetchRoomAvatarWithKey(roomId, key)
                                            }
                                        } else null
                                        val saved = SavedRoom(
                                            roomId = roomId,
                                            name = resolvedName,
                                            ownerId = ownerId,
                                            lastMessage = "",
                                            lastTimestamp = System.currentTimeMillis(),
                                            isOwner = ownerId == myUid,
                                            secretPinOrKey = cleanPin,
                                            avatar = fetchedAvatar
                                        )
                                        SavedRoomsStore.upsertRoom(context, saved)
                                        syncRoomsToAccount()
                                        prefs.currentRoomPin = cleanPin
                                        registerFcmForSavedRooms()
                                        reloadRooms()
                                        showAddSheet = false
                                        onOpenRoom(saved)
                                    }
                                    FirebaseRestClient.RoomActionStatus.NOT_FOUND -> {
                                        errorText = if (isArabic) "الغرفة غير موجودة" else "Room not found"
                                    }
                                    FirebaseRestClient.RoomActionStatus.BANNED -> {
                                        errorText = if (isArabic) "أنت محظور من هذه الغرفة" else "You are banned from this room"
                                    }
                                    else -> {
                                        errorText = res.error ?: (if (isArabic) "خطأ بالشبكة" else "Network error")
                                    }
                                }
                            }
                        }
                    },
                    enabled = !loading,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF061018)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color(0xFF061018))
                    } else {
                        Text(
                            text = if (mode == 0) (if (isArabic) "إنشاء ودخول" else "Create & Enter") else (if (isArabic) "انضمام" else "Join"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    actionRoom?.let { target ->
        AlertDialog(
            onDismissRequest = { actionRoom = null },
            containerColor = surface,
            title = { Text(target.name, color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                actionRoom = null
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        FirebaseRestClient.removeFcmToken(myUid, target.roomId)
                                        deleteRoomLocalCache(context, target.roomId)
                                        SavedRoomsStore.removeRoom(context, target.roomId)
                                    }
                                    syncRoomsToAccount()
                                    reloadRooms()
                                    Toast.makeText(
                                        context,
                                        if (isArabic) "تمت مغادرة الغرفة" else "Left room",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, tint = Color(0xFFF59E0B))
                        Text(if (isArabic) "مغادرة الغرفة" else "Leave Room", color = Color.White, fontWeight = FontWeight.Medium)
                    }

                    if (target.isOwner) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    actionRoom = null
                                    showDeleteConfirm = target
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Color(0xFFEF4444))
                            Text(if (isArabic) "حذف الغرفة للجميع" else "Delete Room for Everyone", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionRoom = null }) {
                    Text(if (isArabic) "إغلاق" else "Close", color = accent)
                }
            }
        )
    }

    showDeleteConfirm?.let { target ->
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = null },
            containerColor = surface,
            title = { Text(if (isArabic) "حذف الغرفة نهائياً؟" else "Delete Room Permanently?", color = Color.White) },
            text = {
                Text(
                    if (isArabic) "سيتم حذف الغرفة وجميع رسائلها من السيرفر للجميع." else "This will delete the room and all messages for everyone.",
                    color = Color(0xFF94A3B8)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = null
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            FirebaseRestClient.deleteRoom(target.roomId)
                            deleteRoomLocalCache(context, target.roomId)
                            SavedRoomsStore.removeRoom(context, target.roomId)
                        }
                        syncRoomsToAccount()
                        reloadRooms()
                        Toast.makeText(
                            context,
                            if (isArabic) "تم حذف الغرفة للجميع" else "Room deleted",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) {
                    Text(if (isArabic) "حذف" else "Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = null }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", color = Color.Gray)
                }
            }
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = surface,
            title = { Text(if (isArabic) "تسجيل الخروج الآمن" else "Secure Logout", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isArabic) "سيتم مسح البيانات المحلية، الكاش، ومفاتيح التشفير من الذاكرة، وإزالة رمز الإشعارات من غرفك."
                    else "Local rooms, caches, and in-memory keys will be wiped, and FCM tokens removed from your rooms.",
                    color = Color(0xFF94A3B8)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutConfirm = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            val currentRooms = SavedRoomsStore.loadRooms(context)
                            for (r in currentRooms) {
                                FirebaseRestClient.removeFcmToken(myUid, r.roomId)
                            }
                            SavedRoomsStore.clearAll(context)
                            clearAllRoomLocalCaches(context)
                            prefs.clearAccountSession()
                            BondCrypto.clearMemoryCaches()
                        }
                        onLogout()
                    }
                }) {
                    Text(if (isArabic) "خروج" else "Logout", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", color = Color.Gray)
                }
            }
        )
    }
}
