package com.xo.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.xo.app.data.FirebaseRestClient
import com.xo.app.data.PreferencesStore

class XoAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = PreferencesStore(applicationContext)
        if (!prefs.alertsEnabled) return Result.success()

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
        return Result.success()
    }
}
