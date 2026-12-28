package com.xo.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.firebase.messaging.FirebaseMessaging
import com.xo.app.data.FirebaseRestClient
import com.xo.app.data.PreferencesStore
import com.xo.app.notifications.NotificationHelper
import com.xo.app.notifications.XoAlertService
import com.xo.app.ui.chat.HiddenChatScreen
import com.xo.app.ui.games.GamesHomeScreen
import com.xo.app.ui.theme.XoTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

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
            var inSecretChat by remember { mutableStateOf(false) }
            val isArabic = lang == "ar"

            CompositionLocalProvider(
                LocalLayoutDirection provides if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                XoTheme(isArabic = isArabic) {
                    AnimatedContent(
                        targetState = inSecretChat,
                        transitionSpec = {
                            (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                                scaleIn(initialScale = 0.96f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))) togetherWith
                                fadeOut(spring(stiffness = Spring.StiffnessMedium))
                        },
                        label = "rootTransition"
                    ) { secret ->
                        if (secret) {
                            HiddenChatScreen(
                                prefs = prefs,
                                isArabic = isArabic,
                                onQuickHide = { inSecretChat = false }
                            )
                        } else {
                            GamesHomeScreen(
                                prefs = prefs,
                                isArabic = isArabic,
                                onLanguageChanged = { newLang ->
                                    lang = newLang
                                    prefs.language = newLang
                                },
                                onUnlockSecretChat = { inSecretChat = true }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun syncFcmToken(prefs: PreferencesStore) {
        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val token = task.result
                    if (!token.isNullOrBlank()) {
                        val uid = prefs.uid
                        lifecycleScope.launch {
                            FirebaseRestClient.saveFcmToken(uid, token)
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
