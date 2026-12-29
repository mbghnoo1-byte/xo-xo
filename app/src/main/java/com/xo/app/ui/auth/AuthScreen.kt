package com.xo.app.ui.auth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xo.app.crypto.BondCrypto
import com.xo.app.data.FirebaseRestClient
import com.xo.app.data.PreferencesStore
import com.xo.app.data.SavedRoomsStore
import com.xo.app.ui.theme.DesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

private val USERNAME_REGEX = Regex("^[a-z0-9_]{3,20}$")

@Composable
fun AuthScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    onAuthSuccess: () -> Unit,
    onAdminLogin: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tabIndex by remember { mutableIntStateOf(0) } // 0 = login, 1 = register
    var usernameInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var displayNameInput by remember { mutableStateOf("") }
    var avatarBase64 by remember { mutableStateOf<String?>(null) }
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf("") }
    var lockRemainingSec by remember { mutableIntStateOf(((prefs.getAuthLockRemainingMs() + 999L) / 1000L).toInt()) }

    LaunchedEffect(lockRemainingSec) {
        if (lockRemainingSec > 0) {
            delay(1000L)
            lockRemainingSec = ((prefs.getAuthLockRemainingMs() + 999L) / 1000L).toInt()
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val compressed = compressAvatar160(context, uri)
                if (compressed != null) avatarBase64 = compressed
            }
        }
    }

    val bg = DesignTokens.ChatBg
    val surface = DesignTokens.ChatSurface
    val card = DesignTokens.ChatCard
    val accent = DesignTokens.ChatAccent

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(surface)
                        .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = rememberRipple(bounded = true)
                        ) { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Column {
                    Text(
                        text = if (isArabic) "الحساب المشفّر" else "Encrypted Account",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isArabic) "استعادة الغرف والصورة الشخصية بأمان" else "Safely restore your rooms & profile",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
            }

            // Card container
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(DesignTokens.CardShape)
                    .background(surface)
                    .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, DesignTokens.CardShape)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Two Tabs: Login / Create Account
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        if (isArabic) "تسجيل دخول" else "Login",
                        if (isArabic) "إنشاء حساب" else "Create Account"
                    ).forEachIndexed { idx, label ->
                        val active = tabIndex == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (active) accent.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable(enabled = !loading) {
                                    tabIndex = idx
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

                if (tabIndex == 1) {
                    // Optional Avatar Picker (160x160 JPEG 65%)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val previewBmp = remember(avatarBase64) {
                            avatarBase64?.let {
                                try {
                                    val bytes = Base64.decode(it, Base64.DEFAULT)
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                } catch (_: Exception) {
                                    null
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(0xFF1D4ED8), accent)))
                                .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                                .clickable(
                                    enabled = !loading,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = rememberRipple(bounded = true)
                                ) { avatarPicker.launch("image/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            if (previewBmp != null) {
                                Image(
                                    bitmap = previewBmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.AddAPhoto, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isArabic) "الصورة الشخصية (اختياري)" else "Profile Photo (Optional)",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isArabic) "تُحفظ مشفّرة بمفتاح حسابك" else "Stored encrypted with your account key",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                    }

                    OutlinedTextField(
                        value = displayNameInput,
                        onValueChange = { if (it.length <= 40) displayNameInput = it },
                        label = { Text(if (isArabic) "الاسم الظاهر (اختياري)" else "Display Name (Optional)") },
                        singleLine = true,
                        enabled = !loading,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = { if (it.length <= 20) usernameInput = it },
                    label = { Text(if (isArabic) "اليوزر (a-z, 0-9, _)" else "Username (a-z, 0-9, _)") },
                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, tint = accent) },
                    singleLine = true,
                    enabled = !loading,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { if (it.length <= 64) passwordInput = it },
                    label = { Text(if (isArabic) "كلمة المرور (6+ أحرف)" else "Password (6+ chars)") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = accent) },
                    trailingIcon = {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = rememberRipple(bounded = true)
                                ) { showPassword = !showPassword },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    enabled = !loading,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (lockRemainingSec > 0) {
                    Text(
                        text = if (isArabic) "تم قفل المحاولات مؤقتاً • انتظر ${lockRemainingSec}ث"
                        else "Locked temporarily • Wait ${lockRemainingSec}s",
                        color = Color(0xFFF59E0B),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (errorText.isNotBlank()) {
                    Text(
                        text = errorText,
                        color = Color(0xFFF87171),
                        fontSize = 12.sp
                    )
                }

                Button(
                    onClick = {
                        val remMs = prefs.getAuthLockRemainingMs()
                        if (remMs > 0L) {
                            lockRemainingSec = ((remMs + 999L) / 1000L).toInt()
                            return@Button
                        }

                        val normalized = usernameInput.trim().lowercase()
                        val pass = passwordInput

                        if (tabIndex == 1) {
                            // Registration
                            if (normalized == "1") {
                                errorText = if (isArabic) "هذا اليوزر محجوز ولا يمكن تسجيله" else "This username is reserved"
                                return@Button
                            }
                            if (!USERNAME_REGEX.matches(normalized)) {
                                errorText = if (isArabic) "اليوزر يجب أن يكون 3-20 حرفاً (a-z, 0-9, _ فقط بدون فراغات)"
                                else "Username must be 3-20 chars (a-z, 0-9, _ only)"
                                return@Button
                            }
                            if (pass.length < 6) {
                                errorText = if (isArabic) "كلمة المرور يجب أن تكون 6 أحرف على الأقل" else "Password must be at least 6 characters"
                                return@Button
                            }

                            loading = true
                            errorText = ""
                            val newUid = "u_" + UUID.randomUUID().toString().replace("-", "").take(12)
                            val displayName = displayNameInput.trim().ifBlank { normalized }
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    FirebaseRestClient.registerAccount(
                                        usernameNormalized = normalized,
                                        password = pass,
                                        uid = newUid,
                                        displayName = displayName,
                                        avatarBase64 = avatarBase64,
                                        savedRooms = emptyList()
                                    )
                                }
                                loading = false
                                when (res.status) {
                                    FirebaseRestClient.AccountAuthStatus.SUCCESS -> {
                                        prefs.resetAuthFailures()
                                        prefs.loggedInUsername = normalized
                                        prefs.uid = res.uid
                                        prefs.username = res.displayName
                                        prefs.avatar = res.avatar
                                        BondCrypto.setActiveProfileKey(res.profileKey)
                                        SavedRoomsStore.saveAll(context, res.savedRooms)
                                        onAuthSuccess()
                                    }
                                    FirebaseRestClient.AccountAuthStatus.ALREADY_EXISTS -> {
                                        errorText = if (isArabic) "هذا اليوزر مستخدم مسبقاً" else "Username already taken"
                                    }
                                    else -> {
                                        errorText = res.error ?: (if (isArabic) "خطأ بالشبكة" else "Network error")
                                    }
                                }
                            }
                        } else {
                            // Login
                            if (normalized == "1") {
                                if (BondCrypto.isAdminPin(pass)) {
                                    prefs.resetAuthFailures()
                                    onAdminLogin()
                                } else {
                                    val lockMs = prefs.recordAuthFailure()
                                    if (lockMs > 0L) {
                                        lockRemainingSec = ((lockMs + 999L) / 1000L).toInt()
                                    }
                                    errorText = if (isArabic) "بيانات الدخول غير صحيحة" else "Invalid credentials"
                                }
                                return@Button
                            }

                            if (!USERNAME_REGEX.matches(normalized)) {
                                errorText = if (isArabic) "اليوزر غير صالح (3-20 حرفاً a-z, 0-9, _)" else "Invalid username"
                                return@Button
                            }
                            if (pass.length < 6) {
                                errorText = if (isArabic) "كلمة المرور يجب أن تكون 6 أحرف على الأقل" else "Password must be at least 6 characters"
                                return@Button
                            }

                            loading = true
                            errorText = ""
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    FirebaseRestClient.loginAccount(normalized, pass)
                                }
                                loading = false
                                when (res.status) {
                                    FirebaseRestClient.AccountAuthStatus.SUCCESS -> {
                                        prefs.resetAuthFailures()
                                        prefs.loggedInUsername = normalized
                                        prefs.uid = res.uid
                                        prefs.username = res.displayName
                                        prefs.avatar = res.avatar
                                        BondCrypto.setActiveProfileKey(res.profileKey)
                                        SavedRoomsStore.saveAll(context, res.savedRooms)
                                        onAuthSuccess()
                                    }
                                    FirebaseRestClient.AccountAuthStatus.NOT_FOUND,
                                    FirebaseRestClient.AccountAuthStatus.WRONG_PASSWORD -> {
                                        val lockMs = prefs.recordAuthFailure()
                                        if (lockMs > 0L) {
                                            lockRemainingSec = ((lockMs + 999L) / 1000L).toInt()
                                        }
                                        errorText = if (isArabic) "اليوزر أو كلمة المرور غير صحيحة" else "Invalid username or password"
                                    }
                                    else -> {
                                        errorText = res.error ?: (if (isArabic) "خطأ بالشبكة" else "Network error")
                                    }
                                }
                            }
                        }
                    },
                    enabled = !loading && lockRemainingSec == 0,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF061018)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color(0xFF061018))
                    } else {
                        Text(
                            text = if (tabIndex == 0) (if (isArabic) "دخول" else "Login") else (if (isArabic) "إنشاء الحساب" else "Create Account"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Security note
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(DesignTokens.CardShape)
                    .background(card.copy(alpha = 0.65f))
                    .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, DesignTokens.CardShape)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Text(
                    text = if (isArabic) "كلمة المرور لا تُخزّن أبداً؛ تُشتق المفاتيح محلياً عبر PBKDF2-HMAC-SHA256."
                    else "Your password is never stored; keys are derived locally via PBKDF2-HMAC-SHA256.",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            }
        }
    }
}

suspend fun compressAvatar160(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    try {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
        val src = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return@withContext null
        val size = 160
        val minDim = minOf(src.width, src.height)
        val xOff = (src.width - minDim) / 2
        val yOff = (src.height - minDim) / 2
        val square = Bitmap.createBitmap(src, xOff, yOff, minDim, minDim)
        val scaled = Bitmap.createScaledBitmap(square, size, size, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 65, out)
        if (square != src) square.recycle()
        if (scaled != square) scaled.recycle()
        src.recycle()
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }
}
