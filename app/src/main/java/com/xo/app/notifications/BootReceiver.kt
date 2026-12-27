package com.xo.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.xo.app.data.PreferencesStore

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = PreferencesStore(context)
            NotificationHelper.schedulePeriodicCheck(context)
            if (prefs.fgServiceEnabled && prefs.alertsEnabled) {
                XoAlertService.start(context)
            }
        }
    }
}
