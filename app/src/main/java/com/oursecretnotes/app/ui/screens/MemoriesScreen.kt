package com.oursecretnotes.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oursecretnotes.app.data.ImageUtils
import com.oursecretnotes.app.data.Item
import com.oursecretnotes.app.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

/** 📸 Every photo of the day you've shared, grouped by month. */
@Composable
fun MemoriesScreen(vm: AppViewModel, now: Long) {
    val photos by vm.memories.collectAsState()
    var open by remember { mutableStateOf<Item?>(null) }
    val gridState = rememberLazyGridState()
    val monthFmt = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val dayFmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }

    // Load 30 more when you get near the bottom.
    val nearEnd by remember {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= gridState.layoutInfo.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, photos.size) { if (nearEnd) vm.loadMoreMemories() }

    if (photos.isEmpty()) {
        Text(
            "No memories yet 📸\nEvery photo of the day lands here after it leaves the widget.",
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(40.dp),
        )
        return
    }

    val byMonth = remember(photos) { photos.groupBy { monthFmt.format(it.createdAt) } }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = gridState,
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        byMonth.forEach { (month, list) ->
            item(span = { GridItemSpan(maxLineSpan) }, key = "h_$month") {
                Text(
                    "$month · ${list.size} photo${if (list.size == 1) "" else "s"}",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
            }
            items(list, key = { it.id }) { photo ->
                MemoryTile(photo, "${photo.authorName} · ${dayFmt.format(photo.createdAt)}") { open = photo }
            }
        }
    }

    open?.let { photo ->
        Dialog(onDismissRequest = { open = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            val bmp = rememberDecoded(photo, 1600)
            Column(
                Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.92f))
                    .clickable { open = null }.padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                bmp?.let {
                    Image(it.asImageBitmap(), "Photo", Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large), contentScale = ContentScale.Fit)
                } ?: CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text(
                    "${photo.authorName} · ${SimpleDateFormat("EEEE, MMM d · h:mm a", Locale.getDefault()).format(photo.createdAt)}",
                    color = androidx.compose.ui.graphics.Color.White, fontSize = 14.sp,
                )
                Text("tap anywhere to close", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun MemoryTile(photo: Item, label: String, onClick: () -> Unit) {
    val bmp = rememberDecoded(photo, 400)
    Box(
        Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick),
        contentAlignment = Alignment.BottomStart,
    ) {
        bmp?.let { Image(it.asImageBitmap(), label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Text(
            label,
            fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(5.dp)
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f), MaterialTheme.shapes.small)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun rememberDecoded(item: Item, maxEdge: Int): Bitmap? {
    val bytes = item.image
    val state = produceState<Bitmap?>(null, item.id, maxEdge) {
        value = if (bytes == null) null else withContext(Dispatchers.Default) { ImageUtils.decode(bytes, maxEdge) }
    }
    return state.value
}
