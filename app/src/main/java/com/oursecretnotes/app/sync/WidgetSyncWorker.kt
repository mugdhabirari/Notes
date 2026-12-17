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
        // Only photos have "expiresAt", so this lists the photos still inside their 24 hours.
        val photos = items.whereGreaterThan("expiresAt", Timestamp.now())
            .orderBy("expiresAt", Query.Direction.DESCENDING).limit(20).get().await()
            .documents.mapNotNull { Item.from(it) }.filter { !it.isExpired }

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

        // The newest 3 notes, voice notes or doodles.
        val notes = recent.filter { (it.type == "note" && !it.text.isNullOrBlank()) || it.type == "voice" || it.type == "doodle" }
            .take(3).mapNotNull {
                val mine = it.authorUid == uid
                when (it.type) {
                    "voice" -> WNote("", it.authorName, it.createdAt.time, mine, it.id, it.durationMs ?: 0, it.wave)
                    "doodle" -> saveImage(it, 240, "d_")?.let { f -> WNote("", it.authorName, it.createdAt.time, mine, it.id, doodle = f) }
                    else -> WNote(it.text!!, it.authorName, it.createdAt.time, mine, it.id)
                }
            }

        fun widgetPhoto(p: Item?) = p?.let {
            saveImage(it, 600, "p_")?.let { f -> WPhoto(f, it.authorName, it.createdAt.time, it.expiresAt!!.time) }
        }
        val myPhoto = widgetPhoto(photos.firstOrNull { it.authorUid == uid })
        val theirPhoto = widgetPhoto(photos.firstOrNull { it.authorUid != uid })

        @Suppress("UNCHECKED_CAST")
        val names = (pair?.get("names") as? Map<String, Any?>).orEmpty()
        val theirName = names.entries.firstOrNull { it.key != uid }?.value as? String ?: ""

        WidgetCache.save(
            ctx,
            WidgetState(
                paired = true, notes = notes, myPhoto = myPhoto, theirPhoto = theirPhoto,
                myName = prefs.nickname ?: "", theirName = theirName,
            ),
        )
        WidgetCache.cleanup(ctx, keep)
        // Redraw when the next photo hits 24h, so it leaves the widget on time (it stays in Memories).
        listOfNotNull(myPhoto, theirPhoto).minOfOrNull { it.expiresAt }?.let { Jobs.refreshWidgetAt(ctx, it) }
    }

    companion object { private const val TAG = "WidgetSync" }
}
