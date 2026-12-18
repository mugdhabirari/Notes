package com.oursecretnotes.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.oursecretnotes.app.data.ImageUtils
import com.oursecretnotes.app.data.Item
import com.oursecretnotes.app.data.PendingOpen
import com.oursecretnotes.app.data.PendingPlay
import com.oursecretnotes.app.data.VoicePlayer
import com.oursecretnotes.app.data.byline
import com.oursecretnotes.app.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    val feed by vm.feed.collectAsState()
    val todayPhotos by vm.todayPhotos.collectAsState()
    val uid by vm.uid.collectAsState()
    val busy by vm.busy.collectAsState()
    val pairs by vm.myPairs.collectAsState()
    val pairId by vm.pairId.collectAsState()
    val partnerName = pairs.firstOrNull { it.id == pairId }?.names?.entries?.firstOrNull { it.key != uid }?.value

    var showDoodle by remember { mutableStateOf(false) }
    var showNote by remember { mutableStateOf(false) }
    var showPhotoChoice by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var pendingPhoto by remember { mutableStateOf<Uri?>(null) }
    var toDelete by remember { mutableStateOf<Item?>(null) }
    var showVoice by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) } // 0 = Today, 1 = Memories

    // A clock that ticks every minute so "2h ago" and photo expiry stay correct.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = System.currentTimeMillis() } }

    // Camera & gallery
    val context = LocalContext.current
    val cameraFile = remember { File(context.cacheDir, "camera").apply { mkdirs() }.let { File(it, "photo.jpg") } }
    val cameraUri = remember { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cameraFile) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) pendingPhoto = cameraUri
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingPhoto = uri
    }

    // Opened from a 🎤 bubble on the widget: play that voice note once it has loaded.
    val pendingPlay by PendingPlay.itemId.collectAsState()
    LaunchedEffect(pendingPlay, feed) {
        val target = feed.firstOrNull { it.id == pendingPlay }
        if (target?.audio != null) {
            tab = 0
            VoicePlayer.stop()
            VoicePlayer.toggle(context, target.id, target.audio)
            PendingPlay.itemId.value = null
        }
    }
    DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }

    // Opened from a widget button: go straight to the recorder, the note box or the photo choice.
    val pendingOpen by PendingOpen.what.collectAsState()
    LaunchedEffect(pendingOpen) {
        when (pendingOpen) {
            "voice" -> showVoice = true
            "note" -> showNote = true
            "photo" -> showPhotoChoice = true
            else -> return@LaunchedEffect
        }
        tab = 0
        PendingOpen.what.value = null
    }

    if (showDoodle) {
        BackHandler { showDoodle = false }
        DoodleScreen(
            onCancel = { showDoodle = false },
            onSave = { png -> vm.postDoodle(png); showDoodle = false },
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        CenterAlignedTopAppBar(
            title = { Text("Our secret notes 💌", fontWeight = FontWeight.SemiBold) },
            actions = { TextButton(onClick = { showSettings = true }) { Text("⚙️", fontSize = 20.sp) } },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        TabSwitcher(tab, onSelect = { tab = it })
        if (tab == 1) {
            MemoriesScreen(vm, now)
            return@Column
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val live = todayPhotos.filter { (it.expiresAt?.time ?: 0) > now }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PhotoOfTheDay(live.firstOrNull { it.authorUid == uid }, "📷 Add yours", now, Modifier.weight(1f)) { showPhotoChoice = true }
                    PhotoOfTheDay(live.firstOrNull { it.authorUid != uid }, "📷 Nothing from ${partnerName ?: "them"} yet", now, Modifier.weight(1f), null)
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("📷", "Photo", MaterialTheme.colorScheme.primaryContainer, Modifier.weight(1f)) { showPhotoChoice = true }
                    ActionButton("✏️", "Note", MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f)) { showNote = true }
                    ActionButton("🎨", "Doodle", MaterialTheme.colorScheme.tertiaryContainer, Modifier.weight(1f)) { showDoodle = true }
                    ActionButton("🎤", "Voice", MaterialTheme.colorScheme.surfaceVariant, Modifier.weight(1f)) { showVoice = true }
                }
            }
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (feed.isEmpty()) {
                item {
                    Text(
                        if (partnerName != null) "Linked with $partnerName 💞\nLeave the first note!" else "Leave the first note!",
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                    )
                }
            }
            items(feed, key = { it.id }) { item ->
                FeedItem(item, mine = item.authorUid == uid, now = now, onLongPress = {
                    if (item.authorUid == uid) toDelete = item
                })
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showNote) NoteDialog(onDismiss = { showNote = false }, onPost = { vm.postNote(it); showNote = false })

    if (showPhotoChoice) {
        AlertDialog(
            onDismissRequest = { showPhotoChoice = false },
            title = { Text("Photo of the day 📷") },
            text = { Text("It shows on both widgets for 24 hours, then it's saved in 📸 Memories.") },
            confirmButton = {
                TextButton(onClick = { showPhotoChoice = false; takePicture.launch(cameraUri) }) { Text("Take a photo") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPhotoChoice = false
                    pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("From gallery") }
            },
        )
    }

    pendingPhoto?.let { uri ->
        PhotoConfirmDialog(uri, onCancel = { pendingPhoto = null }, onPost = { vm.postPhoto(uri); pendingPhoto = null })
    }

    toDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete this ${item.type}?") },
            text = { Text("It will disappear from both phones.") },
            confirmButton = { TextButton(onClick = { vm.delete(item); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Keep") } },
        )
    }

    if (showSettings) SettingsDialog(vm, partnerName, onDismiss = { showSettings = false })

    if (showVoice) {
        VoiceRecorderSheet(
            onDismiss = { showVoice = false },
            onPost = { audio, ms, wave -> vm.postVoice(audio, ms, wave); showVoice = false },
        )
    }
}

@Composable
private fun TabSwitcher(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
            .padding(4.dp)
    ) {
        listOf("Today", "📸 Memories").forEachIndexed { i, label ->
            val on = i == selected
            Surface(
                onClick = { onSelect(i) },
                shape = MaterialTheme.shapes.small,
                color = if (on) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent,
                shadowElevation = if (on) 1.dp else 0.dp,
                modifier = Modifier.weight(1f).height(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                }
            }
        }
    }
}

/** ▶️ button + waveform + length, for a voice note in the list. */
@Composable
internal fun VoiceRow(item: Item) {
    val context = LocalContext.current
    val playing by VoicePlayer.playingId.collectAsState()
    val isPlaying = playing == item.id
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            onClick = { item.audio?.let { VoicePlayer.toggle(context, item.id, it) } },
            shape = androidx.compose.foundation.shape.CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(if (isPlaying) "❚❚" else "▶", color = MaterialTheme.colorScheme.onPrimary, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Waveform(
            item.wave, isPlaying,
            Modifier.weight(1f).height(28.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text("🎤 ${com.oursecretnotes.app.data.formatDuration(item.durationMs ?: 0)}", fontWeight = FontWeight.Medium)
    }
}

@Composable
fun Waveform(wave: List<Int>, highlight: Boolean, modifier: Modifier) {
    val bars = wave.ifEmpty { listOf(3, 5, 7, 4, 6, 8, 5, 3, 6, 4, 7, 5) }
    val color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
    androidx.compose.foundation.Canvas(modifier) {
        val n = bars.size
        val slot = size.width / n
        val barW = (slot * 0.6f).coerceAtMost(8.dp.toPx())
        bars.forEachIndexed { i, v ->
            val h = size.height * (0.2f + 0.8f * v.coerceIn(0, 9) / 9f)
            val x = i * slot + (slot - barW) / 2
            drawRoundRect(
                color,
                topLeft = androidx.compose.ui.geometry.Offset(x, (size.height - h) / 2),
                size = androidx.compose.ui.geometry.Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2, barW / 2),
            )
        }
    }
}

@Composable
private fun ActionButton(emoji: String, label: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, color = color, shape = MaterialTheme.shapes.medium, modifier = modifier.height(76.dp)) {
        Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, fontSize = 24.sp)
            Text(label, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun PhotoOfTheDay(photo: Item?, emptyLabel: String, now: Long, modifier: Modifier, onEmptyClick: (() -> Unit)?) {
    val bmp = rememberBitmap(photo, 900)
    var open by remember { mutableStateOf(false) }
    Surface(
        onClick = { if (bmp != null) open = true else onEmptyClick?.invoke() },
        enabled = bmp != null || onEmptyClick != null,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.aspectRatio(0.85f),
    ) {
        if (photo != null && bmp != null) {
            Box {
                Image(bmp.asImageBitmap(), "Photo of the day", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                val hoursLeft = (((photo.expiresAt?.time ?: now) - now) / 3_600_000).coerceAtLeast(0)
                Text(
                    "${byline(photo, now)} · ${if (hoursLeft >= 1) "${hoursLeft}h left" else "<1h left"}",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), MaterialTheme.shapes.small)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
                Text(emptyLabel, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (open && photo != null) PhotoViewer(photo) { open = false }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedItem(item: Item, mine: Boolean, now: Long, onLongPress: () -> Unit) {
    val bg = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer
    Column(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(bg)
            .combinedClickable(onClick = {}, onLongClick = onLongPress)
            .padding(14.dp)
    ) {
        when (item.type) {
            "note" -> Text(item.text.orEmpty(), fontSize = 17.sp)
            "voice" -> VoiceRow(item)
            "doodle" -> {
                val bmp = rememberBitmap(item, 900)
                if (bmp != null) {
                    Image(
                        bmp.asImageBitmap(), "Doodle",
                        Modifier.fillMaxWidth().aspectRatio(bmp.width.toFloat() / bmp.height).clip(MaterialTheme.shapes.small),
                    )
                } else {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(byline(item, now), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Decodes an item's picture in the background, remembering it while on screen. */
@Composable
internal fun rememberBitmap(item: Item?, maxEdge: Int): Bitmap? {
    val bytes = item?.image
    val state = produceState<Bitmap?>(initialValue = null, item?.id) {
        value = if (bytes == null) null else withContext(Dispatchers.Default) { ImageUtils.decode(bytes, maxEdge) }
    }
    return state.value
}

@Composable
private fun NoteDialog(onDismiss: () -> Unit, onPost: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Write a note ✏️") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(500) },
                placeholder = { Text("Thinking of you…") },
                minLines = 3,
                shape = MaterialTheme.shapes.medium,
                supportingText = { Text("${text.length}/500") },
            )
        },
        confirmButton = { TextButton(onClick = { onPost(text) }, enabled = text.isNotBlank()) { Text("Post") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PhotoConfirmDialog(uri: Uri, onCancel: () -> Unit, onPost: () -> Unit) {
    val context = LocalContext.current
    val preview by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { ImageUtils.decode(it, 800) }
            }.getOrNull()
        }
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Post this photo?") },
        text = {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) {
                preview?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    ?: CircularProgressIndicator()
            }
        },
        confirmButton = { TextButton(onClick = onPost) { Text("Post 💌") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

@Composable
private fun SettingsDialog(vm: AppViewModel, partnerName: String?, onDismiss: () -> Unit) {
    val nickname by vm.nickname.collectAsState()
    var name by remember { mutableStateOf(nickname.orEmpty()) }
    var confirmUnlink by remember { mutableStateOf(false) }
    val counts by vm.storageCounts.collectAsState()
    LaunchedEffect(Unit) { vm.loadStorage() }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) { vm.backup(uri); onDismiss() }
    }

    if (confirmUnlink) {
        AlertDialog(
            onDismissRequest = { confirmUnlink = false },
            title = { Text("Unlink phones?") },
            text = { Text("This deletes all shared notes, doodles, photos and voice notes on both phones, memories too. Save a backup first if you want to keep them! You'll both get new codes to pair again.") },
            confirmButton = { TextButton(onClick = { vm.unlink(); confirmUnlink = false; onDismiss() }) { Text("Unlink") } },
            dismissButton = { TextButton(onClick = { confirmUnlink = false }) { Text("Cancel") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column {
                if (partnerName != null) Text("Linked with $partnerName 💞")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(12) },
                    label = { Text("Your nickname") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                )
                Spacer(Modifier.height(16.dp))
                PrivateWidgetToggle()
                Spacer(Modifier.height(16.dp))
                StorageMeter(counts)
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = {
                        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                        saveBackup.launch("our-secret-notes-$day.zip")
                    },
                    shape = MaterialTheme.shapes.medium,
                ) { Text("💾 Save a backup") }
                Text(
                    "One .zip with every note, photo, doodle and voice note. Save it on your phone or pick Google Drive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = { confirmUnlink = true }, shape = MaterialTheme.shapes.medium) {
                    Text("Unlink and re-pair…")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.setNickname(name); onDismiss() }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Widget privacy switch: the widget shows a lock until you use your face, fingerprint or PIN. */
@Composable
private fun PrivateWidgetToggle() {
    val context = LocalContext.current
    val prefs = remember { com.oursecretnotes.app.data.Prefs(context) }
    var on by remember { mutableStateOf(prefs.privateWidget) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("🔒 Private widget", fontWeight = FontWeight.SemiBold)
            Text(
                "The widget stays locked until you use your face, fingerprint or PIN. It locks again after a minute or when the screen turns off.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = on, onCheckedChange = {
            on = it
            prefs.privateWidget = it
            prefs.revealUntil = 0L
            com.oursecretnotes.app.sync.Jobs.refreshWidgetNow(context)
        })
    }
}

/** "Storage · about 14 MB of 1 GB" with a little bar, plus how many of each kind. */
@Composable
private fun StorageMeter(counts: Map<String, Long>?) {
    Column(Modifier.fillMaxWidth()) {
        Text("Storage", fontWeight = FontWeight.SemiBold)
        if (counts == null) {
            Text("counting… (needs internet)", style = MaterialTheme.typography.bodySmall)
            return
        }
        val used = com.oursecretnotes.app.data.Backup.estimateBytes(counts)
        val total = 1_000_000_000L
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { (used.toFloat() / total).coerceIn(0.01f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.small),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "about ${com.oursecretnotes.app.data.Backup.formatBytes(used)} of 1 GB free space",
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            "💬 ${counts["note"] ?: 0} · 📸 ${counts["photo"] ?: 0} · 🎨 ${counts["doodle"] ?: 0} · 🎤 ${counts["voice"] ?: 0}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Full-screen photo; tap anywhere to close. */
@Composable
internal fun PhotoViewer(photo: Item, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val bmp = rememberBitmap(photo, 1600)
        Column(
            Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onClose).padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            bmp?.let {
                Image(it.asImageBitmap(), "Photo", Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large), contentScale = ContentScale.Fit)
            } ?: CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text(
                "${photo.authorName} · ${java.text.SimpleDateFormat("EEEE, MMM d · h:mm a", java.util.Locale.getDefault()).format(photo.createdAt)}",
                color = androidx.compose.ui.graphics.Color.White, fontSize = 14.sp,
            )
            Text("tap anywhere to close", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        }
    }
}
