package com.xo.app.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.xo.app.data.FirebaseRestClient
import com.xo.app.data.PreferencesStore
import com.xo.app.data.SavedRoomsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class XoFirebaseMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val prefs = PreferencesStore(applicationContext)
        if (prefs.isStealthAdminMode) return
        val roomIds = SavedRoomsStore.loadRooms(applicationContext).map { it.roomId }.distinct()
        if (roomIds.isEmpty()) return
        val uid = prefs.uid
        serviceScope.launch {
            for (roomId in roomIds) {
                if (prefs.isStealthAdminMode) break
                FirebaseRestClient.saveFcmToken(uid, token, roomId)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val prefs = PreferencesStore(applicationContext)
        val fromId = message.data["fromId"]?.takeIf { it.isNotBlank() } ?: return
        if (fromId == prefs.uid) return

        val kind = message.data["kind"] ?: "msg"
        NotificationHelper.showDisguisedAlert(applicationContext, kind, fromId)
    }
}
