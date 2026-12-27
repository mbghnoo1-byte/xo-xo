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

object NotificationHelper {
    const val CHANNEL_ID = "xo_game_alerts"
    const val SERVICE_CHANNEL_ID = "xo_game_sync"
    const val SERVICE_NOTIFICATION_ID = 7001
    private const val ALERT_NOTIFICATION_BASE_ID = 7100
    private const val WORK_NAME = "xo_periodic_alert_check"

    private val arPhrases = listOf(
        "تحدي جديد بانتظارك في XO! هل تقدر تفوز؟",
        "خصمك جاهز لجولة سريعة الآن.",
        "جولة جديدة متاحة — سجّل نقطتك القادمة!",
        "تحديث نتائج اللعبة: حافظ على سلسلتك!",
        "هل مستعد لكسر رقمك القياسي اليوم؟",
        "مباراة XO سريعة تنتظرك الآن."
    )

    private val enPhrases = listOf(
        "A new XO challenge is waiting! Ready to play?",
        "Your opponent is ready for a quick round.",
        "New match available — claim your next win!",
        "Game stats updated: keep your streak alive!",
        "Ready to beat your personal best today?",
        "A quick XO round is waiting for you."
    )

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val alertChannel = NotificationChannel(
                CHANNEL_ID,
                "تنبيهات اللعبة",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "تذكير بجولات XO وتحديات اللعبة"
                enableVibration(true)
            }
            val syncChannel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                "حالة اللعبة",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "إبقاء حالة اللعبة محدّثة"
                setShowBadge(false)
            }
            nm.createNotificationChannel(alertChannel)
            nm.createNotificationChannel(syncChannel)
        }
    }

    fun showDisguisedAlert(context: Context) {
        ensureChannels(context)
        val prefs = PreferencesStore(context)
        if (!prefs.alertsEnabled) return

        val pool = if (prefs.isArabic) arPhrases else enPhrases
        var idx = (prefs.lastPhraseIndex + 1 + (0 until (pool.size - 1)).random()) % pool.size
        if (idx == prefs.lastPhraseIndex) idx = (idx + 1) % pool.size
        prefs.lastPhraseIndex = idx
        val body = pool[idx]

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("XO")
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(ALERT_NOTIFICATION_BASE_ID, notif)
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
