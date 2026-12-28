package com.xo.app.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.xo.app.data.FirebaseRestClient
import com.xo.app.data.PreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class XoFirebaseMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val prefs = PreferencesStore(applicationContext)
        if (!prefs.hasEnteredRoom) return
        val uid = prefs.uid
        serviceScope.launch {
            FirebaseRestClient.saveFcmToken(uid, token, prefs.currentRoomId)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val prefs = PreferencesStore(applicationContext)
        val fromId = message.data["fromId"] ?: ""
        if (fromId.isNotEmpty() && fromId == prefs.uid) return

        val kind = message.data["kind"] ?: "msg"
        NotificationHelper.showDisguisedAlert(applicationContext, kind)
    }
}
