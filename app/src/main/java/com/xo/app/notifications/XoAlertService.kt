package com.xo.app.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder

class XoAlertService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopForeground(true)
        stopSelf(startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopForeground(true)
        super.onDestroy()
    }

    companion object {
        fun stop(context: Context) {
            context.stopService(Intent(context, XoAlertService::class.java))
        }
    }
}
