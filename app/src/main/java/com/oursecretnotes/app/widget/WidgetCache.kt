package com.oursecretnotes.app.widget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class WNote(val text: String, val author: String, val at: Long, val mine: Boolean)
data class WDoodle(val file: String, val author: String, val at: Long, val mine: Boolean)
data class WPhoto(val file: String, val author: String, val at: Long, val expiresAt: Long)

/** Everything the widget shows, saved on the phone so it works offline and draws instantly. */
data class WidgetState(
    val paired: Boolean,
    val notes: List<WNote> = emptyList(),
    val doodles: List<WDoodle> = emptyList(),
    val photo: WPhoto? = null,
)

object WidgetCache {
    fun dir(context: Context) = File(context.filesDir, "widget").apply { mkdirs() }
    private fun stateFile(context: Context) = File(dir(context), "state.json")

    fun save(context: Context, s: WidgetState) {
        val json = JSONObject()
            .put("paired", s.paired)
            .put("notes", JSONArray().apply {
                s.notes.forEach { put(JSONObject().put("text", it.text).put("author", it.author).put("at", it.at).put("mine", it.mine)) }
            })
            .put("doodles", JSONArray().apply {
                s.doodles.forEach { put(JSONObject().put("file", it.file).put("author", it.author).put("at", it.at).put("mine", it.mine)) }
            })
        s.photo?.let {
            json.put("photo", JSONObject().put("file", it.file).put("author", it.author).put("at", it.at).put("expiresAt", it.expiresAt))
        }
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
            val doodles = j.optJSONArray("doodles") ?: JSONArray()
            WidgetState(
                paired = j.optBoolean("paired"),
                notes = (0 until notes.length()).map { i ->
                    notes.getJSONObject(i).let { WNote(it.getString("text"), it.getString("author"), it.getLong("at"), it.optBoolean("mine")) }
                },
                doodles = (0 until doodles.length()).map { i ->
                    doodles.getJSONObject(i).let { WDoodle(it.getString("file"), it.getString("author"), it.getLong("at"), it.optBoolean("mine")) }
                },
                photo = j.optJSONObject("photo")?.let { WPhoto(it.getString("file"), it.getString("author"), it.getLong("at"), it.getLong("expiresAt")) },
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
