package com.oursecretnotes.app.data

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await

/**
 * Silent sign-in. The first time the app runs, Firebase gives this phone a
 * random private ID (a "uid"). It's remembered on the phone, so the same ID
 * comes back every time, until the app is uninstalled or its data is cleared.
 * The person never sees a sign-in screen.
 */
object AuthRepository {
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    /** Returns this phone's private ID, signing in silently if needed. */
    suspend fun ensureSignedIn(): String {
        auth.currentUser?.let { return it.uid }
        val result = auth.signInAnonymously().await()
        return result.user?.uid ?: error("Sign-in returned no user")
    }
}
