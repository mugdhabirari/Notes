package com.oursecretnotes.app.sync

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.oursecretnotes.app.data.PushTokens

/** Receives the silent "something new!" push and refreshes the widget straight away. */
class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        Jobs.refreshWidgetNow(applicationContext)
    }

    override fun onNewToken(token: String) {
        PushTokens.save(token)
    }
}
