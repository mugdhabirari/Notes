package com.oursecretnotes.app.widget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One of the newest 3 things: a note, a voice note (when [voiceMs] is set) or a doodle (when [doodle] is set). */
data class WNote(
    val text: String,
    val author: String,
    val at: Long,
    val mine: Boolean,
    val id: String = "",
    val voiceMs: Long? = null,
    val wave: List<Int> = emptyList(),
    val doodle: String? = null,
)
data class WPhoto(val file: String, val author: String, val at: Long, val expiresAt: Long)

/** Everything the widget shows, saved on the phone so it works offline and draws instantly. */
data class WidgetState(
    val paired: Boolean,
    val notes: List<WNote> = emptyList(),
    /** Your latest photo of the day (if it's less than 24h old). */
    val myPhoto: WPhoto? = null,
    /** Their latest photo of the day (if it's less than 24h old). */
    val theirPhoto: WPhoto? = null,
    val myName: String = "",
    val theirName: String = "",
) {
    /** Time (millis) of the partner's newest note or photo in the cache, or null if none. */
    fun lastFromThem(): Long? = (notes.filter { !it.mine }.map { it.at } + listOfNotNull(theirPhoto?.at)).maxOrNull()
}

object WidgetCache {
    fun dir(context: Context) = File(context.filesDir, "widget").apply { mkdirs() }
    private fun stateFile(context: Context) = File(dir(context), "state.json")

    private fun WPhoto.json() = JSONObject().put("file", file).put("author", author).put("at", at).put("expiresAt", expiresAt)
    private fun JSONObject.photo() = WPhoto(getString("file"), getString("author"), getLong("at"), getLong("expiresAt"))

    fun save(context: Context, s: WidgetState) {
        val json = JSONObject()
            .put("v", 2)
            .put("paired", s.paired)
            .put("myName", s.myName)
            .put("theirName", s.theirName)
            .put("notes", JSONArray().apply {
                s.notes.forEach { n ->
                    val o = JSONObject().put("text", n.text).put("author", n.author).put("at", n.at).put("mine", n.mine).put("id", n.id)
                    n.voiceMs?.let { o.put("voiceMs", it).put("wave", JSONArray(n.wave)) }
                    n.doodle?.let { o.put("doodle", it) }
                    put(o)
                }
            })
        s.myPhoto?.let { json.put("myPhoto", it.json()) }
        s.theirPhoto?.let { json.put("theirPhoto", it.json()) }
        val tmp = File(dir(context), "state.tmp")
        tmp.writeText(json.toString())
        tmp.renameTo(stateFile(context))
    }

    fun load(context: Context): WidgetState {
        val f = stateFile(context)
        if (!f.exists()) return WidgetState(paired = false)
        return try {
            val j = JSONObject(f.readText())
            val notes = j.optJSONArray("notes") ?: JSONArray()
            WidgetState(
                paired = j.optBoolean("paired"),
                myName = j.optString("myName"),
                theirName = j.optString("theirName"),
                notes = (0 until notes.length()).map { i ->
                    notes.getJSONObject(i).let { o ->
                        val w = o.optJSONArray("wave")
                        WNote(
                            text = o.getString("text"), author = o.getString("author"), at = o.getLong("at"),
                            mine = o.optBoolean("mine"), id = o.optString("id"),
                            voiceMs = if (o.has("voiceMs")) o.getLong("voiceMs") else null,
                            wave = if (w == null) emptyList() else (0 until w.length()).map { w.getInt(it) },
                            doodle = if (o.has("doodle")) o.getString("doodle") else null,
                        )
                    }
                },
                myPhoto = j.optJSONObject("myPhoto")?.photo(),
                theirPhoto = j.optJSONObject("theirPhoto")?.photo(),
            )
        } catch (e: Exception) {
            WidgetState(paired = false)
        }
    }

    /** Removes picture files the widget no longer uses. */
    fun cleanup(context: Context, keep: Set<String>) {
        dir(context).listFiles()?.forEach { f ->
            if (f.name != "state.json" && f.name !in keep) f.delete()
        }
    }

    fun clear(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
        save(context, WidgetState(paired = false))
    }
}
