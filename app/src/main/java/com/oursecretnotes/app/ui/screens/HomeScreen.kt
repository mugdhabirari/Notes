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
    val photo by vm.photo.collectAsState()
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
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { PhotoOfTheDay(photo?.takeIf { (it.expiresAt?.time ?: 0) > now }, now) }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionButton("📷", "Photo", MaterialTheme.colorScheme.primaryContainer, Modifier.weight(1f)) { showPhotoChoice = true }
                    ActionButton("✏️", "Note", MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f)) { showNote = true }
                    ActionButton("🎨", "Doodle", MaterialTheme.colorScheme.tertiaryContainer, Modifier.weight(1f)) { showDoodle = true }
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
            text = { Text("It shows on both widgets and disappears after 24 hours.") },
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
private fun PhotoOfTheDay(photo: Item?, now: Long) {
    val bmp = rememberBitmap(photo, 1080)
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().aspectRatio(if (bmp != null) 1.25f else 3f),
    ) {
        if (photo != null && bmp != null) {
            Box {
                Image(bmp.asImageBitmap(), "Photo of the day", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                val hoursLeft = (((photo.expiresAt?.time ?: now) - now) / 3_600_000).coerceAtLeast(0)
                Text(
                    "${byline(photo, now)} · ${if (hoursLeft >= 1) "${hoursLeft}h left" else "<1h left"}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.8f), MaterialTheme.shapes.small)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        } else {
            Box(contentAlignment = Alignment.Center) {
                Text("📷 No photo today. Post one!", textAlign = TextAlign.Center)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedItem(item: Item, mine: Boolean, now: Long, onLongPress: () -> Unit) {
    val bg = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
    Column(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(bg)
            .combinedClickable(onClick = {}, onLongClick = onLongPress)
            .padding(14.dp)
    ) {
        when (item.type) {
            "note" -> Text(item.text.orEmpty(), fontSize = 17.sp)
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
private fun rememberBitmap(item: Item?, maxEdge: Int): Bitmap? {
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

    if (confirmUnlink) {
        AlertDialog(
            onDismissRequest = { confirmUnlink = false },
            title = { Text("Unlink phones?") },
            text = { Text("This deletes all shared notes, doodles and photos on both phones. You'll both get new codes to pair again.") },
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
