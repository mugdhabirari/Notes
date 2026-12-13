package com.oursecretnotes.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

/**
 * Saves this phone's push address (FCM token) in users/{myId}, readable only by this phone
 * and by the Cloudflare Worker (which uses it to wake the widget when the partner posts).
 */
object PushTokens {
    suspend fun register() {
        val token = FirebaseMessaging.getInstance().token.await()
        save(token)
    }

    fun save(token: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        FirebaseFirestore.getInstance().collection("users").document(uid)
            .set(mapOf("fcmToken" to token, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }
}
