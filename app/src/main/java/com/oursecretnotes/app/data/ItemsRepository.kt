package com.oursecretnotes.app.data

import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Notes, doodles and photos live in pairs/{pairId}/items.
 * Pictures and voice notes are stored as compressed bytes right inside the document (Firestore allows up to 1 MB),
 * which keeps everything on Firebase's free plan without needing Cloud Storage.
 * Writes work offline too: Firestore keeps them on the phone and sends them when back online.
 */
object ItemsRepository {
    private const val TAG = "ItemsRepository"
    const val PHOTO_LIFETIME_MS = 24L * 60 * 60 * 1000

    private val db get() = FirebaseFirestore.getInstance()
    fun items(pairId: String) = db.collection("pairs").document(pairId).collection("items")

    private fun base(type: String, uid: String, name: String) = mutableMapOf<String, Any>(
        "type" to type,
        "authorUid" to uid,
        "authorName" to name,
        "createdAt" to FieldValue.serverTimestamp(),
    )

    private fun write(pairId: String, data: Map<String, Any>) {
        // Don't wait for the server: offline posts are saved locally and synced later.
        items(pairId).add(data).addOnFailureListener { Log.w(TAG, "Post failed", it) }
    }

    fun addNote(pairId: String, uid: String, name: String, text: String) =
        write(pairId, base("note", uid, name) + ("text" to text.trim()))

    fun addDoodle(pairId: String, uid: String, name: String, bytes: ByteArray) =
        write(pairId, base("doodle", uid, name) + ("image" to Blob.fromBytes(bytes)))

    fun addPhoto(pairId: String, uid: String, name: String, bytes: ByteArray) =
        write(
            pairId, base("photo", uid, name) + mapOf(
                "image" to Blob.fromBytes(bytes),
                "expiresAt" to Timestamp(Date(System.currentTimeMillis() + PHOTO_LIFETIME_MS)),
            )
        )

    fun addVoice(pairId: String, uid: String, name: String, audio: ByteArray, durationMs: Long, wave: List<Int>) =
        write(
            pairId, base("voice", uid, name) + mapOf(
                "audio" to Blob.fromBytes(audio),
                "durationMs" to durationMs,
                "wave" to wave.take(64),
            )
        )

    fun delete(pairId: String, itemId: String) {
        items(pairId).document(itemId).delete().addOnFailureListener { Log.w(TAG, "Delete failed", it) }
    }

    /** Notes, doodles and voice notes, newest first. */
    fun observeFeed(pairId: String): Flow<List<Item>> = callbackFlow {
        val reg = items(pairId).orderBy("createdAt", Query.Direction.DESCENDING).limit(200)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) {
                    if (err != null) Log.w(TAG, "Feed listener", err)
                    return@addSnapshotListener
                }
                trySend(snap.documents.mapNotNull { Item.from(it) }.filter { it.type != "photo" })
            }
        awaitClose { reg.remove() }
    }

    /** Photos of the day still inside their 24 hours, newest first (the app shows one from each of you). */
    fun observeTodayPhotos(pairId: String): Flow<List<Item>> = callbackFlow {
        val reg = items(pairId)
            .whereGreaterThan("expiresAt", Timestamp.now())
            .orderBy("expiresAt", Query.Direction.DESCENDING).limit(20)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                trySend(snap.documents.mapNotNull { Item.from(it) })
            }
        awaitClose { reg.remove() }
    }
}

/**
 * Everything you've ever shared (photos, notes, doodles, voice notes), newest first: the "Memories" tab.
 * Loads [limit] at a time.
 */
fun ItemsRepository.observeMemories(pairId: String, limit: Long): Flow<List<Item>> = callbackFlow {
    val reg = items(pairId).orderBy("createdAt", Query.Direction.DESCENDING).limit(limit)
        .addSnapshotListener { snap, err ->
            if (err != null || snap == null) return@addSnapshotListener
            trySend(snap.documents.mapNotNull { Item.from(it) })
        }
    awaitClose { reg.remove() }
}

/** How many of each kind you've shared, e.g. {"note": 312, "photo": 40}. Cheap: the server only sends the counts. */
suspend fun ItemsRepository.countByType(pairId: String): Map<String, Long> =
    listOf("note", "photo", "doodle", "voice").associateWith { type ->
        items(pairId).whereEqualTo("type", type).count()
            .get(com.google.firebase.firestore.AggregateSource.SERVER).await().count
    }

/** Every item, oldest first, for the backup. */
suspend fun ItemsRepository.fetchAll(pairId: String): List<Item> =
    items(pairId).orderBy("createdAt", Query.Direction.ASCENDING).get().await().documents.mapNotNull { Item.from(it) }
