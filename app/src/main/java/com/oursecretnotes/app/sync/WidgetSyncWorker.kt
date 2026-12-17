package com.oursecretnotes.app.sync

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.oursecretnotes.app.data.ImageUtils
import com.oursecretnotes.app.data.Item
import com.oursecretnotes.app.data.ItemsRepository
import com.oursecretnotes.app.data.Prefs
import com.oursecretnotes.app.widget.OurWidget
import com.oursecretnotes.app.widget.WDoodle
import com.oursecretnotes.app.widget.WNote
import com.oursecretnotes.app.widget.WPhoto
import com.oursecretnotes.app.widget.WidgetCache
import com.oursecretnotes.app.widget.WidgetState
import kotlinx.coroutines.tasks.await
import java.io.File

/**
 * Fetches the newest notes, doodles and photo from Firestore, saves small copies on the phone,
 * then redraws the widget. If offline, Firestore answers from its local copy.
 */
class WidgetSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = Jobs.foregroundInfo(applicationContext)

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        try {
            sync(ctx)
        } catch (e: Exception) {
            Log.w(TAG, "Sync failed, showing saved content", e)
        }
        // Always redraw: even without new data, this hides an expired photo and updates "2h ago".
        OurWidget().updateAll(ctx)
        return Result.success()
    }

    private suspend fun sync(ctx: Context) {
        val prefs = Prefs(ctx)
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        val pairId = prefs.pairId
        if (uid == null || pairId == null) {
            WidgetCache.clear(ctx)
            return
        }
        val db = FirebaseFirestore.getInstance()

        // Did the other person unlink?
        val pair = runCatching { db.collection("pairs").document(pairId).get().await() }.getOrNull()
        if (pair != null && pair.exists() && pair.getString("status") == "unlinked") {
            prefs.clearPair()
            WidgetCache.clear(ctx)
            return
        }

        val items = ItemsRepository.items(pairId)
        val recent = items.orderBy("createdAt", Query.Direction.DESCENDING).limit(20).get().await()
            .documents.mapNotNull { Item.from(it) }
        val photo = items.whereGreaterThan("expiresAt", Timestamp.now())
            .orderBy("expiresAt", Query.Direction.DESCENDING).limit(1).get().await()
            .documents.firstNotNullOfOrNull { Item.from(it) }

        val dir = WidgetCache.dir(ctx)
        val keep = mutableSetOf<String>()
        fun saveImage(item: Item, maxEdge: Int, prefix: String): String? {
            val name = "$prefix${item.id}.${if (prefix == "p_") "jpg" else "png"}"
            val f = File(dir, name)
            if (!f.exists()) {
                val bmp = item.image?.let { ImageUtils.decode(it, maxEdge) } ?: return null
                f.outputStream().use {
                    bmp.compress(if (prefix == "p_") Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 85, it)
                }
            }
            keep += name
            return name
        }

        val notes = recent.filter { (it.type == "note" && !it.text.isNullOrBlank()) || it.type == "voice" }.take(5).map {
            if (it.type == "voice") {
                WNote("", it.authorName, it.createdAt.time, it.authorUid == uid, it.id, it.durationMs ?: 0, it.wave)
            } else {
                WNote(it.text!!, it.authorName, it.createdAt.time, it.authorUid == uid, it.id)
            }
        }
        val doodles = recent.filter { it.type == "doodle" }.take(3).mapNotNull { d ->
            saveImage(d, 360, "d_")?.let { WDoodle(it, d.authorName, d.createdAt.time, d.authorUid == uid) }
        }
        val wPhoto = photo?.takeIf { !it.isExpired }?.let { p ->
            saveImage(p, 600, "p_")?.let { WPhoto(it, p.authorName, p.createdAt.time, p.expiresAt!!.time) }
        }

        WidgetCache.save(ctx, WidgetState(paired = true, notes = notes, doodles = doodles, photo = wPhoto))
        WidgetCache.cleanup(ctx, keep)
        wPhoto?.let { Jobs.refreshWidgetAt(ctx, it.expiresAt) }
        // Photos older than 24 hours leave the widget but are kept in the app's Memories.
    }

    companion object { private const val TAG = "WidgetSync" }
}
