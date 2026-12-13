package com.oursecretnotes.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oursecretnotes.app.data.ImageUtils.toJpeg
import com.oursecretnotes.app.data.ImageUtils.toPng
import kotlin.math.max

/** The doodle "paper". Erasing paints with this color. */
private val Paper = Color(0xFFFFFDF8)

private val Inks = listOf(
    Color(0xFF4A3F45), // cocoa
    Color(0xFFE88AA0), // pink
    Color(0xFF9B87C9), // lavender
    Color(0xFF6DB89A), // mint
    Color(0xFF7FB3E0), // sky
    Color(0xFFF2B84B), // honey
)

/** One finger line. Width is stored relative to the canvas so the saved image matches. */
private class Line(val color: Color, val widthFraction: Float, val points: MutableList<Offset> = mutableStateListOf())

@Composable
fun DoodleScreen(onCancel: () -> Unit, onSave: (ByteArray) -> Unit) {
    val lines = remember { mutableStateListOf<Line>() }
    var undoAfterClear by remember { mutableStateOf<List<Line>?>(null) }
    var ink by remember { mutableStateOf(Inks[1]) }
    var erasing by remember { mutableStateOf(false) }
    var thick by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel) { Text("Cancel") }
            Spacer(Modifier.weight(1f))
            Text("Doodle 🎨", fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { onSave(render(lines, canvasSize)) },
                enabled = lines.isNotEmpty() && canvasSize.width > 0,
                shape = MaterialTheme.shapes.medium,
            ) { Text("Post") }
        }
        Spacer(Modifier.height(12.dp))

        // Drawing area
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.large)
                .background(Paper)
                .border(2.dp, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.large)
                .onSizeChanged { canvasSize = it }
                .pointerInput(ink, erasing, thick) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val baseWidth = if (thick) 0.03f else 0.012f
                        val line = Line(
                            color = if (erasing) Paper else ink,
                            widthFraction = if (erasing) baseWidth * 3 else baseWidth,
                        )
                        line.points.add(down.position)
                        lines.add(line)
                        undoAfterClear = null
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            line.points.add(change.position)
                            change.consume()
                        }
                    }
                }
        ) {
            val w = size.width
            lines.forEach { line ->
                val strokeW = line.widthFraction * w
                if (line.points.size == 1) {
                    drawCircle(line.color, strokeW / 2, line.points[0])
                } else {
                    val path = Path().apply {
                        moveTo(line.points[0].x, line.points[0].y)
                        for (i in 1 until line.points.size) lineTo(line.points[i].x, line.points[i].y)
                    }
                    drawPath(path, line.color, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Colors
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Inks.forEach { c ->
                val selected = !erasing && c == ink
                Box(
                    Modifier.size(if (selected) 40.dp else 34.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f), CircleShape)
                        .clickable { ink = c; erasing = false }
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        // Tools
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = !thick, onClick = { thick = false }, label = { Text("Thin") }, shape = MaterialTheme.shapes.small)
            FilterChip(selected = thick, onClick = { thick = true }, label = { Text("Thick") }, shape = MaterialTheme.shapes.small)
            FilterChip(selected = erasing, onClick = { erasing = !erasing }, label = { Text("🧽 Eraser") }, shape = MaterialTheme.shapes.small)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val backup = undoAfterClear
                    if (backup != null) { lines.addAll(backup); undoAfterClear = null }
                    else if (lines.isNotEmpty()) lines.removeAt(lines.lastIndex)
                },
                enabled = lines.isNotEmpty() || undoAfterClear != null,
                shape = MaterialTheme.shapes.medium,
            ) { Text("↩️ Undo") }
            OutlinedButton(
                onClick = { undoAfterClear = lines.toList(); lines.clear() },
                enabled = lines.isNotEmpty(),
                shape = MaterialTheme.shapes.medium,
            ) { Text("🗑️ Clear") }
        }
    }
}

/** Draws the lines onto a real image (max 900×900) and returns PNG bytes. */
private fun render(lines: List<Line>, size: IntSize): ByteArray {
    val edge = max(size.width, 1)
    val out = minOf(900, edge)
    val scale = out.toFloat() / edge
    val bmp = Bitmap.createBitmap(out, out, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    canvas.drawColor(Paper.toArgb())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    lines.forEach { line ->
        paint.color = line.color.toArgb()
        paint.strokeWidth = line.widthFraction * out
        if (line.points.size == 1) {
            paint.style = Paint.Style.FILL
            val p = line.points[0]
            canvas.drawCircle(p.x * scale, p.y * scale, paint.strokeWidth / 2, paint)
            paint.style = Paint.Style.STROKE
        } else {
            val path = android.graphics.Path()
            path.moveTo(line.points[0].x * scale, line.points[0].y * scale)
            for (i in 1 until line.points.size) path.lineTo(line.points[i].x * scale, line.points[i].y * scale)
            canvas.drawPath(path, paint)
        }
    }
    val png = bmp.toPng()
    // Very detailed doodles can make big PNGs; fall back to JPEG to stay under Firestore's limit.
    return if (png.size <= 700 * 1024) png else bmp.toJpeg(88)
}
