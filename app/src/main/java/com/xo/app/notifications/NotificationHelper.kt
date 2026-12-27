package com.xo.app.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.xo.app.MainActivity
import com.xo.app.R
import com.xo.app.data.PreferencesStore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

object NotificationHelper {
    const val CHANNEL_ID = "xo_game_alerts"
    const val CHANNEL_NAME = "XO Alerts"
    const val SERVICE_CHANNEL_ID = "xo_game_sync"
    const val SERVICE_NOTIFICATION_ID = 7001
    private const val WORK_NAME = "xo_periodic_alert_check"
    private val notifCounter = AtomicInteger((System.currentTimeMillis() and 0x7FFF).toInt())

    private val arMsgPairs = listOf(
        "XO • جولة جديدة" to "تحدي جديد بانتظارك! هل تقدر تفوز؟",
        "تحديث اللعبة" to "خصمك جاهز لجولة سريعة الآن.",
        "لوحة الصدارة" to "سجّل نقطتك القادمة وحافظ على سلسلتك!",
        "تحدي اليوم" to "هل مستعد لكسر رقمك القياسي اليوم؟",
        "مباراة سريعة" to "دورك متاح الآن — ابدأ اللعب.",
        "XO Challenge" to "منافس جديد ينتظرك في الجولة القادمة.",
        "سلسلة الانتصارات" to "لا تفوّت فرصتك لرفع ترتيبك الآن!",
        "تذكير XO" to "طاولة اللعب جاهزة لجولة جديدة."
    )

    private val enMsgPairs = listOf(
        "XO • New Round" to "A new challenge awaits! Can you win?",
        "Game Update" to "Your opponent is ready for a quick match.",
        "Leaderboard" to "Claim your next point and keep your streak!",
        "Daily Challenge" to "Ready to beat your personal best today?",
        "Quick Match" to "It's your turn — jump back in.",
        "XO Arena" to "A fresh round is waiting for you now.",
        "Win Streak" to "Don't lose your momentum — play a round!",
        "XO Reminder" to "The board is set for your next move."
    )

    private val arAudioPairs = listOf(
        "XO • مؤثرات جديدة" to "تم فتح حزمة صوتية جديدة للعبة.",
        "تحديث التحدي" to "مكافأة الجولة جاهزة للاستماع.",
        "صالة XO" to "إشارة جولة سريعة بانتظارك الآن.",
        "تحدي صوتي" to "منافسك أرسل حركة سريعة في الجولة.",
        "موسم XO" to "مستوى جديد متاح لك الآن."
    )

    private val enAudioPairs = listOf(
        "XO • Audio Pack" to "A new game sound reward is unlocked.",
        "Round Bonus" to "Your round highlight is ready to play.",
        "XO Lounge" to "A quick match cue is waiting for you.",
        "Speed Round" to "Your opponent made a fast move.",
        "XO Season" to "A new level preview is available now."
    )

    private val arCallPairs = listOf(
        "XO • دعوة مباشرة" to "لاعب يدعوك لمباراة فورية الآن!",
        "مواجهة الآن" to "الخصم متصل وينتظرك في الحلبة.",
        "جولة حاسمة" to "ادخل الآن لبدء التحدي المباشر!",
        "تحدي سريع" to "مباراة مباشرة مفتوحة — لا تتأخر."
    )

    private val enCallPairs = listOf(
        "XO • Live Invite" to "A player invited you to a live match!",
        "Head-to-Head" to "Your opponent is online in the arena.",
        "Final Round" to "Join now to start the live challenge!",
        "Instant Match" to "A live board is open — jump in now."
    )

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val alertChannel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "XO game alerts and round reminders"
                enableVibration(true)
            }
            val syncChannel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                "XO Sync",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keep XO game status updated"
                setShowBadge(false)
            }
            nm.createNotificationChannel(alertChannel)
            nm.createNotificationChannel(syncChannel)
        }
    }

    private fun nextNonRepeatingPair(
        context: Context,
        kind: String,
        pool: List<Pair<String, String>>
    ): Pair<String, String> {
        val sp = context.getSharedPreferences("xo_notif_bag", Context.MODE_PRIVATE)
        val lastIdx = sp.getInt("last_$kind", -1)
        val candidates = pool.indices.filter { it != lastIdx }
        val chosen = if (candidates.isNotEmpty()) candidates.random() else 0
        sp.edit().putInt("last_$kind", chosen).apply()
        return pool[chosen]
    }

    fun showDisguisedAlert(context: Context, kind: String = "msg") {
        ensureChannels(context)
        val prefs = PreferencesStore(context)
        if (!prefs.alertsEnabled) return

        val pool = when (kind) {
            "audio" -> if (prefs.isArabic) arAudioPairs else enAudioPairs
            "call" -> if (prefs.isArabic) arCallPairs else enCallPairs
            else -> if (prefs.isArabic) arMsgPairs else enMsgPairs
        }
        val (title, body) = nextNonRepeatingPair(context, kind, pool)

        // Always open the app on the disguised XO game screen, never the hidden chat
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_xo_game_only", true)
        }
        val uniqueId = notifCounter.incrementAndGet()
        val pi = PendingIntent.getActivity(
            context,
            uniqueId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(uniqueId, notif)
    }

    fun buildServiceNotification(context: Context): Notification {
        ensureChannels(context)
        val prefs = PreferencesStore(context)
        val text = if (prefs.isArabic) "تحديثات اللعبة مفعّلة" else "Game updates active"
        val intent = Intent(context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("XO")
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build()
    }

    fun schedulePeriodicCheck(context: Context) {
        val prefs = PreferencesStore(context)
        val wm = WorkManager.getInstance(context)
        if (!prefs.alertsEnabled) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<XoAlertWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
