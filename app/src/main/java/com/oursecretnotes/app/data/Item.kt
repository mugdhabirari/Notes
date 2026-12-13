package com.oursecretnotes.app.data

import com.google.firebase.firestore.DocumentSnapshot
import java.util.Date

/** One thing either of you posted: a note, a doodle or a photo. */
data class Item(
    val id: String,
    val type: String,          // "note", "doodle" or "photo"
    val authorUid: String,
    val authorName: String,
    val text: String?,
    val image: ByteArray?,
    val createdAt: Date,
    val expiresAt: Date?,
) {
    val isExpired: Boolean get() = expiresAt != null && expiresAt.time <= System.currentTimeMillis()

    // ByteArray needs identity-based equals to keep Compose lists cheap
    override fun equals(other: Any?) = other is Item && other.id == id && other.createdAt == createdAt
    override fun hashCode() = id.hashCode()

    companion object {
        fun from(d: DocumentSnapshot): Item? {
            val type = d.getString("type") ?: return null
            val created = d.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDate() ?: Date()
            return Item(
                id = d.id,
                type = type,
                authorUid = d.getString("authorUid") ?: "",
                authorName = d.getString("authorName") ?: "?",
                text = d.getString("text"),
                image = d.getBlob("image")?.toBytes(),
                createdAt = created,
                expiresAt = d.getTimestamp("expiresAt")?.toDate(),
            )
        }
    }
}

/** "just now", "5m ago", "2h ago", "3d ago" */
fun relativeTime(time: Date, now: Long = System.currentTimeMillis()): String {
    val mins = (now - time.time).coerceAtLeast(0) / 60_000
    return when {
        mins < 1 -> "just now"
        mins < 60 -> "${mins}m ago"
        mins < 60 * 24 -> "${mins / 60}h ago"
        else -> "${mins / (60 * 24)}d ago"
    }
}

/** "M · 2h ago" */
fun byline(item: Item, now: Long = System.currentTimeMillis()) = "${item.authorName} · ${relativeTime(item.createdAt, now)}"
