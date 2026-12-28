package com.xo.app.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.xo.app.data.FirebaseRestClient
import com.xo.app.data.PreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class XoAlertService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(
            NotificationHelper.SERVICE_NOTIFICATION_ID,
            NotificationHelper.buildServiceNotification(this)
        )
        if (pollJob?.isActive != true) {
            pollJob = serviceScope.launch {
                val prefs = PreferencesStore(applicationContext)
                while (isActive && prefs.fgServiceEnabled) {
                    val lastActivity = FirebaseRestClient.getLastActivity(prefs.currentRoomId)
                    if (lastActivity > 0L) {
                        val prev = prefs.lastNotifiedActivity
                        if (prev == 0L) {
                            prefs.lastNotifiedActivity = lastActivity
                        } else if (lastActivity > prev) {
                            prefs.lastNotifiedActivity = lastActivity
                            NotificationHelper.showDisguisedAlert(applicationContext)
                        }
                    }
                    delay(12_000L)
                }
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        pollJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, XoAlertService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, XoAlertService::class.java))
        }
    }
}
