package com.oursecretnotes.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.oursecretnotes.app.data.VoicePlayer
import com.oursecretnotes.app.data.VoiceRecorder
import com.oursecretnotes.app.data.formatDuration
import kotlinx.coroutines.delay

private enum class RecState { Idle, Recording, Done }

/** Bottom sheet: tap to record (max 1 minute), tap to stop, listen back, then post or redo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceRecorderSheet(onDismiss: () -> Unit, onPost: (ByteArray, Long, List<Int>) -> Unit) {
    val context = LocalContext.current
    val recorder = remember { VoiceRecorder(context) }
    var state by remember { mutableStateOf(RecState.Idle) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var lengthMs by remember { mutableLongStateOf(0L) }
    val levels = remember { mutableStateListOf<Int>() }
    val playing by VoicePlayer.playingId.collectAsState()

    fun stopRecording() {
        if (state != RecState.Recording) return
        val ms = recorder.stop()
        if (ms < 700) {
            Toast.makeText(context, "Too short. Hold on a little longer 🙂", Toast.LENGTH_SHORT).show()
            levels.clear(); elapsed = 0; state = RecState.Idle
        } else {
            lengthMs = ms; state = RecState.Done
        }
    }

    fun startRecording() {
        VoicePlayer.stop()
        levels.clear(); elapsed = 0
        try {
            recorder.onAutoStop = { stopRecording() }
            recorder.start()
            state = RecState.Recording
        } catch (e: Exception) {
            Toast.makeText(context, "Couldn't start the microphone", Toast.LENGTH_SHORT).show()
            recorder.cancel(); state = RecState.Idle
        }
    }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording()
        else Toast.makeText(context, "The microphone is needed for voice notes", Toast.LENGTH_LONG).show()
    }

    fun onRecordTap() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startRecording()
        } else {
            askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Live timer + loudness bars while recording.
    LaunchedEffect(state) {
        while (state == RecState.Recording) {
            delay(100)
            elapsed = recorder.elapsedMs()
            levels.add(recorder.level())
            if (elapsed >= VoiceRecorder.MAX_MS) stopRecording()
        }
    }

    DisposableEffect(Unit) {
        onDispose { recorder.cancel(); VoicePlayer.stop() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Voice note 🎤", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(
                formatDuration(if (state == RecState.Done) lengthMs else elapsed),
                fontSize = 40.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                when (state) {
                    RecState.Idle -> "tap the mic to start · up to 1 minute"
                    RecState.Recording -> "recording… stops by itself at 1:00"
                    RecState.Done -> "listen back, then post 💌"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            )
            Spacer(Modifier.height(10.dp))
            Waveform(
                if (state == RecState.Recording) levels.takeLast(40) else compress(levels, 40),
                highlight = true,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            )
            Spacer(Modifier.height(16.dp))

            if (state != RecState.Done) {
                // Big round button: 🎤 to start, ■ to stop
                Surface(
                    onClick = { if (state == RecState.Recording) stopRecording() else onRecordTap() },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(80.dp)
                        .border(10.dp, MaterialTheme.colorScheme.primaryContainer, CircleShape),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (state == RecState.Recording) {
                            Surface(Modifier.size(24.dp), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.onPrimary) {}
                        } else {
                            Text("🎤", fontSize = 30.sp)
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = { VoicePlayer.stop(); recorder.cancel(); levels.clear(); elapsed = 0; state = RecState.Idle }) {
                        Text("↺ Redo")
                    }
                    FilledTonalButton(onClick = {
                        if (playing == "preview") VoicePlayer.stop() else VoicePlayer.playFile("preview", recorder.file)
                    }) { Text(if (playing == "preview") "❚❚ Stop" else "▶ Listen") }
                    Button(onClick = {
                        VoicePlayer.stop()
                        val bytes = runCatching { recorder.file.readBytes() }.getOrNull()
                        if (bytes == null || bytes.isEmpty()) {
                            Toast.makeText(context, "Recording failed, please try again", Toast.LENGTH_SHORT).show()
                            state = RecState.Idle
                        } else {
                            onPost(bytes, lengthMs, compress(levels, 40))
                        }
                    }) { Text("Post 💌") }
                }
            }
        }
    }
}

/** Shrinks many loudness samples into [n] bars (keeping the loud bits). */
private fun compress(levels: List<Int>, n: Int): List<Int> {
    if (levels.isEmpty()) return emptyList()
    if (levels.size <= n) return levels.toList()
    val chunk = levels.size.toFloat() / n
    return (0 until n).map { i ->
        val from = (i * chunk).toInt()
        val to = ((i + 1) * chunk).toInt().coerceAtMost(levels.size).coerceAtLeast(from + 1)
        levels.subList(from, to).max()
    }
}
