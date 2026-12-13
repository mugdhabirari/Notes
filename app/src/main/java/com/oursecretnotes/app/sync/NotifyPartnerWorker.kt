package com.oursecretnotes.app.sync

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.oursecretnotes.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Asks our Cloudflare Worker to push a "refresh" message to the partner's phone.
 * We send our Firebase sign-in token (proof of who we are); the Worker checks it and that
 * we're in this pair before sending anything. No secret keys live in the app.
 */
class NotifyPartnerWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = Jobs.foregroundInfo(applicationContext)

    override suspend fun doWork(): Result {
        val base = BuildConfig.WORKER_URL.trimEnd('/')
        if (base.isEmpty()) return Result.success() // Worker not set up yet (before Phase 7)
        val pairId = inputData.getString(KEY_PAIR) ?: return Result.failure()

        // Make sure our new post has actually reached Firestore before waking the partner.
        withTimeoutOrNull(30_000) { runCatching { FirebaseFirestore.getInstance().waitForPendingWrites().await() } }

        val user = FirebaseAuth.getInstance().currentUser ?: return Result.retry()
        val idToken = runCatching { user.getIdToken(false).await().token }.getOrNull() ?: return Result.retry()

        return withContext(Dispatchers.IO) {
            try {
                val conn = (URL("$base/notify").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer $idToken")
                }
                conn.outputStream.use { it.write(JSONObject().put("pairId", pairId).toString().toByteArray()) }
                val code = conn.responseCode
                conn.disconnect()
                when {
                    code in 200..299 -> Result.success()
                    code == 401 && runAttemptCount < 2 -> {
                        user.getIdToken(true) // token may have expired; refresh and retry
                        Result.retry()
                    }
                    code in 400..499 -> { Log.w(TAG, "Worker refused: $code"); Result.failure() }
                    else -> Result.retry()
                }
            } catch (e: IOException) {
                Log.w(TAG, "Notify failed", e)
                if (runAttemptCount < 5) Result.retry() else Result.failure()
            }
        }
    }

    companion object {
        const val KEY_PAIR = "pairId"
        private const val TAG = "NotifyPartner"
    }
}
