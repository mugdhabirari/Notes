package com.oursecretnotes.app.data

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Records one voice note (AAC, mono, small) into the app's private cache.
 * Stops by itself at [MAX_MS]. About 240 KB per minute.
 */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var startedAt = 0L
    val file: File = File(context.cacheDir, "voice").apply { mkdirs() }.let { File(it, "recording.m4a") }

    /** Called when the recording stops on its own (time limit reached). */
    var onAutoStop: (() -> Unit)? = null

    fun start() {
        file.delete()
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioChannels(1)
        r.setAudioSamplingRate(22_050)
        r.setAudioEncodingBitRate(32_000)
        r.setMaxDuration(MAX_MS.toInt())
        r.setOutputFile(file.absolutePath)
        r.setOnInfoListener { _, what, _ ->
            if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onAutoStop?.invoke()
        }
        r.prepare()
        r.start()
        recorder = r
        startedAt = System.currentTimeMillis()
    }

    /** Loudness right now, 0..9 (for the live waveform). */
    fun level(): Int {
        val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (Math.sqrt(amp / 32767.0) * 9).toInt().coerceIn(0, 9)
    }

    fun elapsedMs(): Long = if (recorder == null) 0 else System.currentTimeMillis() - startedAt

    /** Stops and returns the length in milliseconds (0 if it failed). */
    fun stop(): Long {
        val r = recorder ?: return 0
        recorder = null
        val ms = (System.currentTimeMillis() - startedAt).coerceAtMost(MAX_MS)
        return try {
            r.stop(); ms
        } catch (e: RuntimeException) {
            Log.w("VoiceRecorder", "stop failed (too short?)", e); file.delete(); 0
        } finally {
            r.release()
        }
    }

    fun cancel() {
        runCatching { recorder?.stop() }
        recorder?.release()
        recorder = null
        file.delete()
    }

    companion object { const val MAX_MS = 60_000L }
}

/** Plays one voice note at a time. [playingId] tells the screen which one is playing. */
object VoicePlayer {
    private var player: MediaPlayer? = null
    private val _playingId = MutableStateFlow<String?>(null)
    val playingId: StateFlow<String?> = _playingId

    fun toggle(context: Context, id: String, audio: ByteArray) {
        if (_playingId.value == id) { stop(); return }
        playBytes(context, id, audio)
    }

    fun playFile(id: String, file: File) {
        stop()
        val p = MediaPlayer()
        try {
            p.setDataSource(file.absolutePath)
            p.setOnCompletionListener { stop() }
            p.prepare()
            p.start()
            player = p
            _playingId.value = id
        } catch (e: Exception) {
            Log.w("VoicePlayer", "play failed", e)
            p.release()
        }
    }

    private fun playBytes(context: Context, id: String, audio: ByteArray) {
        val f = File(File(context.cacheDir, "voice").apply { mkdirs() }, "play_${id.filter { it.isLetterOrDigit() }}.m4a")
        if (!f.exists() || f.length() != audio.size.toLong()) f.writeBytes(audio)
        playFile(id, f)
    }

    fun stop() {
        runCatching { player?.stop() }
        player?.release()
        player = null
        _playingId.value = null
    }
}

/** Set when the widget's voice bubble is tapped: the app opens and plays it. */
object PendingPlay {
    val itemId = MutableStateFlow<String?>(null)
}

/** Set when a widget button opened the app: "voice", "note" or "photo". The home screen opens that right away. */
object PendingOpen {
    val what = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}
