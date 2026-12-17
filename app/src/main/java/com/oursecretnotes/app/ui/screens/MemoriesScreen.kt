package com.oursecretnotes.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oursecretnotes.app.data.Item
import com.oursecretnotes.app.ui.AppViewModel
import java.text.SimpleDateFormat
import java.util.Locale

private val Filters = listOf(null to "All", "photo" to "📸 Photos", "note" to "💬 Notes", "doodle" to "🎨 Doodles", "voice" to "🎤 Voice")

/** 📸 Everything you've ever shared, grouped by month, all the way back to the first note. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoriesScreen(vm: AppViewModel, now: Long) {
    val all by vm.memories.collectAsState()
    val uid by vm.uid.collectAsState()
    var filter by remember { mutableStateOf<String?>(null) }
    var openPhoto by remember { mutableStateOf<Item?>(null) }
    val listState = rememberLazyListState()
    val monthFmt = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val dayFmt = remember { SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()) }

    val shown = remember(all, filter) { if (filter == null) all else all.filter { it.type == filter } }
    val byMonth = remember(shown) { shown.groupBy { monthFmt.format(it.createdAt) } }

    // Load 30 more when you get near the bottom.
    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, all.size) { if (nearEnd) vm.loadMoreMemories() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Filters.forEach { (type, label) ->
                FilterChip(
                    selected = filter == type,
                    onClick = { filter = type },
                    label = { Text(label) },
                    shape = MaterialTheme.shapes.medium,
                )
            }
        }

        if (shown.isEmpty()) {
            Text(
                if (all.isEmpty()) "No memories yet 💌\nEverything you share is saved here forever."
                else "Nothing like that yet. Keep scrolling or pick another filter.",
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(40.dp),
            )
            // Still let it load older ones when a filter matches nothing among the first few.
            LaunchedEffect(filter, all.size) { vm.loadMoreMemories() }
            return@Column
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            byMonth.forEach { (month, list) ->
                item(key = "h_$month") {
                    Text(
                        "${month.uppercase()} · ${list.size} ${if (list.size == 1) "memory" else "memories"}",
                        fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.5.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 14.dp, bottom = 2.dp, start = 4.dp),
                    )
                }
                items(list, key = { it.id }) { item ->
                    MemoryCard(item, mine = item.authorUid == uid, label = "${item.authorName} · ${dayFmt.format(item.createdAt)}") {
                        openPhoto = item
                    }
                }
            }
        }
    }

    openPhoto?.let { PhotoViewer(it) { openPhoto = null } }
}

@Composable
private fun MemoryCard(item: Item, mine: Boolean, label: String, onOpenPicture: () -> Unit) {
    val bg = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer
    Surface(shape = MaterialTheme.shapes.medium, color = bg, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            when (item.type) {
                "note" -> Text(item.text.orEmpty(), fontSize = 16.sp)
                "voice" -> VoiceRow(item)
                "photo", "doodle" -> {
                    val bmp = rememberBitmap(item, 900)
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(if (item.type == "photo") 1.3f else 1f)
                            .clip(MaterialTheme.shapes.small).clickable(onClick = onOpenPicture)
                    ) {
                        bmp?.let {
                            Image(
                                it.asImageBitmap(), item.type, Modifier.fillMaxSize(),
                                contentScale = if (item.type == "photo") ContentScale.Crop else ContentScale.Fit,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                (when (item.type) { "photo" -> "📸 "; "doodle" -> "🎨 "; "voice" -> "🎤 "; else -> "" }) + label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
