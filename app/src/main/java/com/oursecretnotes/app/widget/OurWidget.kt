package com.oursecretnotes.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.oursecretnotes.app.MainActivity
import java.io.File
import java.util.Date
import com.oursecretnotes.app.data.formatDuration
import com.oursecretnotes.app.data.relativeTime

/** Extra put on the "open app" intent when a voice bubble is tapped: which voice note to play. */
val PlayVoiceKey = ActionParameters.Key<String>("play_voice")

/** Soft pastel colors with a light and a dark version (follows the phone's dark theme). */
private object WColors {
    val card = ColorProvider(day = Color(0xF2FFF8F3), night = Color(0xF22B2532))
    val text = ColorProvider(day = Color(0xFF4A3F45), night = Color(0xFFF2E9EE))
    val soft = ColorProvider(day = Color(0xFF8C7A84), night = Color(0xFFC9BAC3))
    val mine = ColorProvider(day = Color(0xFFFBE0E6), night = Color(0xFF5A3F4A))
    val theirs = ColorProvider(day = Color(0xFFEAE2F8), night = Color(0xFF453B5C))
    val empty = ColorProvider(day = Color(0xFFFFE9DC), night = Color(0xFF3B3343))
    val pill = ColorProvider(day = Color(0xCCFFF8F3), night = Color(0xCC1F1B24))
    val play = ColorProvider(day = Color(0xFFE88AA0), night = Color(0xFFF6C6D0))
    val onPlay = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF4A3F45))
}

class OurWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = WidgetCache.load(context)
        val dir = WidgetCache.dir(context)
        val now = System.currentTimeMillis()
        val photo = state.photo?.takeIf { it.expiresAt > now }
        val photoBmp = photo?.let { decode(File(dir, it.file)) }
        val doodleBmps = state.doodles.mapNotNull { d -> decode(File(dir, d.file))?.let { d to it } }

        provideContent {
            WidgetContent(state, photo, photoBmp, doodleBmps, now)
        }
    }

    private fun decode(f: File): Bitmap? = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
}

class OurWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OurWidget()
}

@Composable
private fun WidgetContent(
    state: WidgetState,
    photo: WPhoto?,
    photoBmp: Bitmap?,
    doodles: List<Pair<WDoodle, Bitmap>>,
    now: Long,
) {
    val size = LocalSize.current
    val pad = 12.dp
    val innerW = size.width - pad * 2
    val innerH = size.height - pad * 2

    Box(
        GlanceModifier.fillMaxSize().cornerRadius(28.dp).background(WColors.card)
            .clickable(actionStartActivity<MainActivity>()).padding(pad)
    ) {
        if (!state.paired) {
            Centered("💌", "Tap to pair with your person")
            return@Box
        }
        if (state.notes.isEmpty() && doodles.isEmpty() && photoBmp == null) {
            Centered("✏️", "Tap to leave the first note")
            return@Box
        }

        val gap = 8.dp
        val doodleRowH: Dp = if (doodles.isEmpty()) 0.dp
            else minOf(innerH * 0.40f, (innerW - gap * 2) / 3)
        val topH = innerH - doodleRowH - (if (doodles.isEmpty()) 0.dp else gap)
        val photoSize = minOf(innerW * 0.44f, topH)

        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth().height(topH)) {
                // Notes on the left
                Column(GlanceModifier.defaultWeight().height(topH)) {
                    Text(
                        "💌 our secret notes",
                        style = TextStyle(color = WColors.soft, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height(6.dp))
                    val fit = ((topH.value - 22f) / 52f).toInt().coerceIn(1, 4)
                    if (state.notes.isEmpty()) {
                        Text("No notes yet ✏️", style = TextStyle(color = WColors.soft, fontSize = 13.sp))
                    }
                    state.notes.take(fit).forEach { n ->
                        NoteBubble(n, now)
                        Spacer(GlanceModifier.height(5.dp))
                    }
                }
                Spacer(GlanceModifier.width(gap))
                // Photo of the day, top right
                PhotoBox(photo, photoBmp, photoSize, now)
            }
            if (doodles.isNotEmpty()) {
                Spacer(GlanceModifier.height(gap))
                Row(GlanceModifier.fillMaxWidth().height(doodleRowH)) {
                    doodles.forEachIndexed { i, (d, bmp) ->
                        if (i > 0) Spacer(GlanceModifier.width(gap))
                        Box(
                            GlanceModifier.size(doodleRowH).cornerRadius(16.dp).background(WColors.empty),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            Image(
                                ImageProvider(bmp), contentDescription = "Doodle by ${d.author}",
                                modifier = GlanceModifier.fillMaxSize().cornerRadius(16.dp),
                                contentScale = ContentScale.Crop,
                            )
                            Pill("${d.author} · ${relativeTime(Date(d.at), now)}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteBubble(n: WNote, now: Long) {
    if (n.voiceMs != null) { VoiceBubble(n, now); return }
    Column(
        GlanceModifier.fillMaxWidth().cornerRadius(14.dp)
            .background(if (n.mine) WColors.mine else WColors.theirs)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(n.text, style = TextStyle(color = WColors.text, fontSize = 13.sp), maxLines = 2)
        Text(
            "${n.author} · ${relativeTime(Date(n.at), now)}",
            style = TextStyle(color = WColors.soft, fontSize = 10.sp), maxLines = 1,
        )
    }
}

/** 🎤 bubble: tapping it opens the app and plays this voice note. */
@Composable
private fun VoiceBubble(n: WNote, now: Long) {
    Row(
        GlanceModifier.fillMaxWidth().cornerRadius(14.dp)
            .background(if (n.mine) WColors.mine else WColors.theirs)
            .clickable(actionStartActivity<MainActivity>(actionParametersOf(PlayVoiceKey to n.id)))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            GlanceModifier.size(24.dp).cornerRadius(12.dp).background(WColors.play),
            contentAlignment = Alignment.Center,
        ) {
            Text("▶", style = TextStyle(color = WColors.onPlay, fontSize = 10.sp))
        }
        Spacer(GlanceModifier.width(7.dp))
        Column(GlanceModifier.defaultWeight()) {
            Image(
                ImageProvider(waveBitmap(n.wave)), contentDescription = null,
                modifier = GlanceModifier.height(14.dp).width(70.dp),
                contentScale = ContentScale.Fit,
            )
            Text(
                "🎤 ${n.author} · ${formatDuration(n.voiceMs ?: 0)} · ${relativeTime(Date(n.at), now)}",
                style = TextStyle(color = WColors.soft, fontSize = 10.sp), maxLines = 1,
            )
        }
    }
}

/** Draws the little lavender loudness bars of a voice note. */
private fun waveBitmap(wave: List<Int>): Bitmap {
    val bars = if (wave.isEmpty()) listOf(3, 5, 7, 4, 6, 8, 5, 3, 6, 4, 7, 5, 3, 5, 4, 2) else wave.take(24)
    val barW = 6f; val gap = 4f; val h = 42f
    val bmp = Bitmap.createBitmap(((barW + gap) * bars.size).toInt().coerceAtLeast(1), h.toInt(), Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9B87C9.toInt() }
    bars.forEachIndexed { i, v ->
        val bh = (h * (0.2f + 0.8f * v.coerceIn(0, 9) / 9f))
        val x = i * (barW + gap)
        c.drawRoundRect(x, (h - bh) / 2, x + barW, (h + bh) / 2, 3f, 3f, paint)
    }
    return bmp
}

@Composable
private fun PhotoBox(photo: WPhoto?, bmp: Bitmap?, side: Dp, now: Long) {
    Box(
        GlanceModifier.size(side).cornerRadius(22.dp).background(WColors.empty),
        contentAlignment = if (bmp != null) Alignment.BottomStart else Alignment.Center,
    ) {
        if (photo != null && bmp != null) {
            Image(
                ImageProvider(bmp), contentDescription = "Photo of the day by ${photo.author}",
                modifier = GlanceModifier.fillMaxSize().cornerRadius(22.dp),
                contentScale = ContentScale.Crop,
            )
            Pill("${photo.author} · ${relativeTime(Date(photo.at), now)}")
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📷", style = TextStyle(fontSize = 22.sp))
                Text("no photo today", style = TextStyle(color = WColors.soft, fontSize = 11.sp))
            }
        }
    }
}

@Composable
private fun Pill(label: String) {
    Box(GlanceModifier.padding(6.dp)) {
        Text(
            label,
            modifier = GlanceModifier.cornerRadius(10.dp).background(WColors.pill)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            style = TextStyle(color = WColors.text, fontSize = 10.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
    }
}

@Composable
private fun Centered(emoji: String, label: String) {
    Column(
        GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(emoji, style = TextStyle(fontSize = 30.sp))
        Spacer(GlanceModifier.height(6.dp))
        Text(label, style = TextStyle(color = WColors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium))
    }
}
