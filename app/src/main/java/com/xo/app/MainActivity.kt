package com.xo.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.firebase.messaging.FirebaseMessaging
import com.xo.app.crypto.BondCrypto
import com.xo.app.data.FirebaseRestClient
import com.xo.app.data.PreferencesStore
import com.xo.app.notifications.NotificationHelper
import com.xo.app.notifications.XoAlertService
import com.xo.app.security.SecurityGuard
import com.xo.app.ui.admin.StealthAdminScreen
import com.xo.app.ui.auth.AuthScreen
import com.xo.app.ui.chat.HiddenChatScreen
import com.xo.app.ui.games.GamesHomeScreen
import com.xo.app.ui.theme.XoTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class RootMode { GAMES, AUTH, ROOMS_LIST, SECRET_CHAT, STEALTH_ADMIN }

class MainActivity : ComponentActivity() {
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    @Volatile
    private var protectedViewerActive = false

    @Volatile
    private var activityPaused = false

    @Volatile
    private var callActiveFlag = false

    @Volatile
    private var backgroundedAtMs = 0L

    private var onAutoLockCallback: (() -> Unit)? = null

    override fun onPause() {
        super.onPause()
        activityPaused = true
        // Protect Recent Apps thumbnail from leaking chat or admin content
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
    }

    override fun onStop() {
        super.onStop()
        backgroundedAtMs = System.currentTimeMillis()
    }

    override fun onResume() {
        super.onResume()
        activityPaused = false
        if (backgroundedAtMs > 0L) {
            val elapsed = System.currentTimeMillis() - backgroundedAtMs
            backgroundedAtMs = 0L
            if (elapsed > 60_000L && !callActiveFlag) {
                BondCrypto.clearMemoryCaches()
                onAutoLockCallback?.invoke()
            }
        }
        if (!protectedViewerActive) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val securityResult = SecurityGuard.verify(this)
        if (securityResult.compromised) {
            setContent {
                LaunchedEffect(Unit) {
                    delay(2000L)
                    finishAffinity()
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF060913))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ها لك تريد تسحب شي؟ 😂",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center
                    )
                }
            }
            return
        }

        val prefs = PreferencesStore(this)
        NotificationHelper.ensureChannels(this)
        NotificationHelper.schedulePeriodicCheck(this)
        if (prefs.alertsEnabled && prefs.fgServiceEnabled) {
            XoAlertService.start(this)
        }

        requestRuntimePermissions()
        syncFcmToken(prefs)

        setContent {
            var lang by remember { mutableStateOf(prefs.language) }
            var rootMode by remember { mutableStateOf(RootMode.GAMES) }
            var isStealthAdmin by remember { mutableStateOf(false) }
            var adminAllowScreenshots by remember { mutableStateOf(true) }
            var activeRoomName by remember { mutableStateOf("") }
            val isArabic = lang == "ar"

            DisposableEffect(Unit) {
                onAutoLockCallback = {
                    isStealthAdmin = false
                    rootMode = RootMode.GAMES
                }
                onDispose {
                    onAutoLockCallback = null
                }
            }

            fun applyFlagSecure(shouldSecure: Boolean) {
                if (shouldSecure) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else if (!activityPaused && !protectedViewerActive) {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(rootMode, isStealthAdmin, adminAllowScreenshots) {
                // Allow screenshots during active use of SECRET_CHAT and STEALTH_ADMIN;
                // Recent Apps is protected by onPause() and viewOnce is protected by HiddenChatScreen.
                if (rootMode == RootMode.STEALTH_ADMIN && !adminAllowScreenshots) {
                    applyFlagSecure(true)
                } else {
                    applyFlagSecure(false)
                }
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                XoTheme(isArabic = isArabic) {
                    AnimatedContent(
                        targetState = rootMode,
                        transitionSpec = {
                            val forward = targetState.ordinal >= initialState.ordinal
                            (slideInHorizontally(
                                animationSpec = tween(260, easing = FastOutSlowInEasing)
                            ) { fullWidth -> if (forward) fullWidth / 4 else -fullWidth / 4 } +
                                fadeIn(tween(240))) togetherWith
                                (slideOutHorizontally(
                                    animationSpec = tween(220, easing = FastOutSlowInEasing)
                                ) { fullWidth -> if (forward) -fullWidth / 4 else fullWidth / 4 } +
                                    fadeOut(tween(200)))
                        },
                        label = "rootTransition"
                    ) { mode ->
                        when (mode) {
                            RootMode.AUTH -> {
                                AuthScreen(
                                    prefs = prefs,
                                    isArabic = isArabic,
                                    onAuthSuccess = {
                                        isStealthAdmin = false
                                        rootMode = RootMode.ROOMS_LIST
                                    },
                                    onAdminLogin = {
                                        isStealthAdmin = true
                                        rootMode = RootMode.STEALTH_ADMIN
                                    },
                                    onBack = {
                                        isStealthAdmin = false
                                        rootMode = RootMode.GAMES
                                    }
                                )
                            }
                            RootMode.ROOMS_LIST -> {
                                com.xo.app.ui.chat.RoomsListScreen(
                                    prefs = prefs,
                                    isArabic = isArabic,
                                    onOpenRoom = { savedRoom ->
                                        isStealthAdmin = false
                                        activeRoomName = savedRoom.name
                                        rootMode = RootMode.SECRET_CHAT
                                    },
                                    onOpenStealthAdmin = {
                                        isStealthAdmin = true
                                        rootMode = RootMode.STEALTH_ADMIN
                                    },
                                    onPanicExit = {
                                        isStealthAdmin = false
                                        BondCrypto.clearMemoryCaches()
                                        rootMode = RootMode.GAMES
                                    },
                                    onLogout = {
                                        isStealthAdmin = false
                                        rootMode = RootMode.AUTH
                                    }
                                )
                            }
                            RootMode.SECRET_CHAT -> {
                                HiddenChatScreen(
                                    prefs = prefs,
                                    isArabic = isArabic,
                                    roomName = activeRoomName,
                                    isStealthAdmin = isStealthAdmin,
                                    onProtectedViewerChanged = { isOpen ->
                                        protectedViewerActive = isOpen
                                    },
                                    onCallActiveChanged = { active ->
                                        callActiveFlag = active
                                    },
                                    onQuickHide = {
                                        if (isStealthAdmin) {
                                            rootMode = RootMode.STEALTH_ADMIN
                                        } else {
                                            rootMode = RootMode.ROOMS_LIST
                                        }
                                    }
                                )
                            }
                            RootMode.STEALTH_ADMIN -> {
                                StealthAdminScreen(
                                    isArabic = isArabic,
                                    allowScreenshots = adminAllowScreenshots,
                                    onToggleAllowScreenshots = { allowed ->
                                        adminAllowScreenshots = allowed
                                        applyFlagSecure(!allowed)
                                    },
                                    onExit = {
                                        isStealthAdmin = false
                                        rootMode = RootMode.GAMES
                                    }
                                )
                            }
                            RootMode.GAMES -> {
                                GamesHomeScreen(
                                    prefs = prefs,
                                    isArabic = isArabic,
                                    onLanguageChanged = { newLang ->
                                        lang = newLang
                                        prefs.language = newLang
                                    },
                                    onUnlockSecretChat = {
                                        isStealthAdmin = false
                                        rootMode = if (prefs.loggedInUsername.isNotBlank()) {
                                            RootMode.ROOMS_LIST
                                        } else {
                                            RootMode.AUTH
                                        }
                                    },
                                    onUnlockAdminPanel = {
                                        isStealthAdmin = true
                                        rootMode = RootMode.STEALTH_ADMIN
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun syncFcmToken(prefs: PreferencesStore) {
        if (!prefs.hasEnteredRoom) return
        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val token = task.result
                    if (!token.isNullOrBlank()) {
                        val uid = prefs.uid
                        lifecycleScope.launch {
                            FirebaseRestClient.saveFcmToken(uid, token, prefs.currentRoomId)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun requestRuntimePermissions() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }
}
