package com.oursecretnotes.app.data

import android.content.Context
import android.net.Uri
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 💾 Saves everything into one .zip file wherever you choose (phone storage, Google Drive, ...):
 *   notes.txt               every note, oldest first, with who wrote it and when
 *   the photos folder       every photo of the day (.jpg)
 *   the doodles folder      every doodle (.png)
 *   the voice folder        every voice note (.m4a, opens in any music player)
 */
object Backup {
    data class Result(val items: Int, val bytes: Long)

    fun write(context: Context, uri: Uri, items: List<Item>): Result {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US)
        val nice = SimpleDateFormat("EEE, MMM d yyyy · h:mm a", Locale.getDefault())
        var bytes = 0L
        val out = context.contentResolver.openOutputStream(uri) ?: error("Couldn't open the file")
        ZipOutputStream(out.buffered()).use { zip ->
            fun put(name: String, data: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
                bytes += data.size
            }
            val text = StringBuilder("💌 our secret notes · backup from ${nice.format(java.util.Date())}\n\n")
            items.forEach { item ->
                val who = item.authorName.filter { it.isLetterOrDigit() }.ifEmpty { "x" }
                val base = "${stamp.format(item.createdAt)}_${who}_${item.id.take(6)}"
                val line = when (item.type) {
                    "note" -> item.text.orEmpty()
                    "photo" -> item.image?.let { put("photos/$base.jpg", it); "📷 photo  →  photos/$base.jpg" }
                    "doodle" -> item.image?.let { put("doodles/$base.png", it); "🎨 doodle  →  doodles/$base.png" }
                    "voice" -> item.audio?.let {
                        put("voice/$base.m4a", it)
                        "🎤 voice note (${formatDuration(item.durationMs ?: 0)})  →  voice/$base.m4a"
                    }
                    else -> null
                } ?: return@forEach
                text.append("[${nice.format(item.createdAt)}] ${item.authorName}: $line\n")
            }
            put("notes.txt", text.toString().toByteArray())
        }
        return Result(items.size, bytes)
    }

    /** Rough size of what's stored, from the counts (photos ~250 KB, voice ~120 KB, doodles ~50 KB, notes ~1 KB). */
    fun estimateBytes(counts: Map<String, Long>): Long =
        (counts["photo"] ?: 0) * 250_000 + (counts["voice"] ?: 0) * 120_000 +
            (counts["doodle"] ?: 0) * 50_000 + (counts["note"] ?: 0) * 1_000

    fun formatBytes(b: Long): String = when {
        b < 1_000_000 -> "${(b / 1000).coerceAtLeast(1)} KB"
        b < 1_000_000_000 -> String.format(Locale.US, "%.1f MB", b / 1e6)
        else -> String.format(Locale.US, "%.2f GB", b / 1e9)
    }
}
