package com.oursecretnotes.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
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
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.oursecretnotes.app.MainActivity
import com.oursecretnotes.app.data.Prefs
import com.oursecretnotes.app.data.formatDuration
import com.oursecretnotes.app.ui.theme.DarkColors
import com.oursecretnotes.app.ui.theme.LightColors
import java.io.File

/** Extra put on the "open app" intent when a voice bubble is tapped: which voice note to play. */
val PlayVoiceKey = ActionParameters.Key<String>("play_voice")
/** Extra put on the "open app" intent by the widget's buttons: "voice", "note" or "photo". */
val OpenKey = ActionParameters.Key<String>("open")

/** The Pixel's own fonts (the ones the clock and home screen use). Other phones fall back to their normal font. */
private val TitleFont = FontFamily("google-sans")
private val BodyFont = FontFamily("google-sans-text")

/** Pastel colors for phones older than Android 12. Newer phones use the wallpaper's colors instead. */
private val PastelColors = ColorProviders(light = LightColors, dark = DarkColors)

class OurWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            // Glance keeps this composition alive for a while after drawing, and a plain update only
            // recomposes it. So everything is read here, keyed on a counter that redraw() bumps,
            // which makes unlocking, relocking and new notes show up right away.
            val tick = currentState(RedrawKey) ?: 0L
            val snap = remember(tick) { snapshot(context) }
            // Android 12+: GlanceTheme's own colors come from the wallpaper (Material You) and follow light/dark mode.
            GlanceTheme(colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) GlanceTheme.colors else PastelColors) {
                // Widget privacy: show only a lock until you unlock with your face, fingerprint or PIN.
                if (snap.locked) LockedContent(snap.state, snap.now, snap.lastSeenTheirs)
                else WidgetContent(snap.state, snap.mine, snap.theirs, snap.pics!!, snap.now)
            }
        }
    }

    private fun snapshot(context: Context): Snapshot {
        val state = WidgetCache.load(context)
        val now = System.currentTimeMillis()
        val prefs = Prefs(context)
        if (state.paired && prefs.widgetLocked(now)) {
            return Snapshot(state, now, locked = true, lastSeenTheirs = prefs.lastSeenTheirs, mine = null, theirs = null, pics = null)
        }
        val dir = WidgetCache.dir(context)
        val mine = state.myPhoto?.takeIf { it.expiresAt > now }
        val theirs = state.theirPhoto?.takeIf { it.expiresAt > now }
        val pics = Pics(
            mine = mine?.let { decode(File(dir, it.file)) },
            theirs = theirs?.let { decode(File(dir, it.file)) },
            doodles = state.notes.mapNotNull { n -> n.doodle?.let { f -> decode(File(dir, f))?.let { n.id to it } } }.toMap(),
            waves = state.notes.filter { it.voiceMs != null }.associate { it.id to waveBitmap(it.wave) },
        )
        return Snapshot(state, now, locked = false, lastSeenTheirs = prefs.lastSeenTheirs, mine = mine, theirs = theirs, pics = pics)
    }

    companion object {
        private val RedrawKey = longPreferencesKey("redraw")

        /** Redraws every copy of the widget with fresh data, even while Glance still has it open. */
        suspend fun redraw(context: Context) {
            val ids = GlanceAppWidgetManager(context).getGlanceIds(OurWidget::class.java)
            for (id in ids) {
                updateAppWidgetState(context, id) { it[RedrawKey] = (it[RedrawKey] ?: 0L) + 1 }
                OurWidget().update(context, id)
            }
        }
    }

    private fun decode(f: File): Bitmap? = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
}

class OurWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OurWidget()
}

private class Snapshot(val state: WidgetState, val now: Long, val locked: Boolean, val lastSeenTheirs: Long, val mine: WPhoto?, val theirs: WPhoto?, val pics: Pics?)

private class Pics(val mine: Bitmap?, val theirs: Bitmap?, val doodles: Map<String, Bitmap>, val waves: Map<String, Bitmap>)

private fun open(what: String): Action = actionStartActivity<MainActivity>(actionParametersOf(OpenKey to what))

private fun style(color: ColorProvider, size: TextUnit, weight: FontWeight = FontWeight.Normal, title: Boolean = false) =
    TextStyle(color = color, fontSize = size, fontWeight = weight, fontFamily = if (title) TitleFont else BodyFont)

@Composable
private fun WidgetContent(state: WidgetState, mine: WPhoto?, theirs: WPhoto?, pics: Pics, now: Long) {
    val c = GlanceTheme.colors
    val size = LocalSize.current
    val pad = 12.dp
    val gap = 8.dp
    val innerW = size.width - pad * 2
    val innerH = size.height - pad * 2

    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground()
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .background(c.widgetBackground)
            .clickable(actionStartActivity<MainActivity>())
            .padding(pad)
    ) {
        if (!state.paired) {
            Centered("💌", "Tap to pair with your person")
            return@Box
        }

        // Fit everything to the widget's size: header, photos, as many of the 3 notes as fit, buttons.
        val headerH = 22.dp
        val buttonsH = if (innerH > 200.dp) 40.dp else 34.dp
        val photoH = minOf(maxOf(innerH * 0.32f, 64.dp), (innerW - gap) / 2 * 0.78f)
        val left = innerH - headerH - photoH - buttonsH - gap * 3
        val fit = ((left.value + 6f) / 50f).toInt().coerceIn(0, 3)

        Column(GlanceModifier.fillMaxSize()) {
            // Header
            Row(GlanceModifier.fillMaxWidth().height(headerH), verticalAlignment = Alignment.CenterVertically) {
                Text("💌 our secret notes", style = style(c.primary, 14.sp, FontWeight.Bold, title = true), maxLines = 1,
                    modifier = GlanceModifier.defaultWeight())
                if (state.theirName.isNotBlank()) {
                    Text("${state.theirName} 💞", style = style(c.onSurfaceVariant, 11.sp, FontWeight.Medium), maxLines = 1)
                }
            }
            Spacer(GlanceModifier.height(gap))

            // Photos: yours and theirs
            Row(GlanceModifier.fillMaxWidth().height(photoH)) {
                val w = (innerW - gap) / 2
                PhotoTile(mine, pics.mine, if (state.myName.isBlank()) "you" else state.myName, mine = true, w, photoH, now)
                Spacer(GlanceModifier.width(gap))
                PhotoTile(theirs, pics.theirs, state.theirName.ifBlank { "them" }, mine = false, w, photoH, now)
            }
            Spacer(GlanceModifier.height(gap))

            // The newest notes
            Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
                if (state.notes.isEmpty() && fit > 0) {
                    Text("No notes yet. Leave the first one ✏️", style = style(c.onSurfaceVariant, 13.sp))
                }
                state.notes.take(fit).forEachIndexed { i, n ->
                    if (i > 0) Spacer(GlanceModifier.height(6.dp))
                    when {
                        n.voiceMs != null -> VoiceBubble(n, pics.waves[n.id] ?: waveBitmap(emptyList()), now)
                        n.doodle != null -> DoodleBubble(n, pics.doodles[n.id], now)
                        else -> NoteBubble(n, now)
                    }
                }
            }
            Spacer(GlanceModifier.height(gap))

            // Buttons
            Row(GlanceModifier.fillMaxWidth().height(buttonsH)) {
                Pill("🎤  Record", c.primary, c.onPrimary, open("voice"), buttonsH)
                Spacer(GlanceModifier.width(gap))
                Pill("✏️  Note", c.secondaryContainer, c.onSecondaryContainer, open("note"), buttonsH)
            }
        }
    }
}

/** What the widget shows while privacy is on and it isn't unlocked: no notes, photos or names of what was said. */
@Composable
private fun LockedContent(state: WidgetState, now: Long, lastSeenTheirs: Long) {
    val c = GlanceTheme.colors
    val who = state.theirName.ifBlank { "your person" }
    val lastFromThem = state.lastFromThem()
    val unread = lastFromThem != null && lastFromThem > lastSeenTheirs
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground()
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .background(c.widgetBackground)
            .clickable(actionStartActivity<UnlockActivity>())
            .padding(12.dp)
    ) {
        Column(GlanceModifier.fillMaxSize()) {
            Text("💌 our secret notes", style = style(c.primary, 14.sp, FontWeight.Bold, title = true), maxLines = 1)
            Column(
                GlanceModifier.fillMaxWidth().defaultWeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🔒", style = TextStyle(fontSize = 28.sp))
                    if (unread) {
                        Spacer(GlanceModifier.width(6.dp))
                        Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(c.primary)) {}
                    }
                }
                Spacer(GlanceModifier.height(6.dp))
                Text("Tap to unlock", style = style(c.onSurface, 15.sp, FontWeight.Medium, title = true), maxLines = 1)
                if (lastFromThem != null) {
                    Text("$who · ${ago(lastFromThem, now)}", style = style(c.onSurfaceVariant, 11.sp), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Bubble(n: WNote, onClick: Action? = null, content: @Composable () -> Unit) {
    val c = GlanceTheme.colors
    var m = GlanceModifier.fillMaxWidth().cornerRadius(16.dp)
        .background(if (n.mine) c.primaryContainer else c.tertiaryContainer)
    if (onClick != null) m = m.clickable(onClick)
    Box(m.padding(horizontal = 11.dp, vertical = 6.dp)) { content() }
}

@Composable
private fun onBubble(mine: Boolean) = if (mine) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onTertiaryContainer

@Composable
private fun NoteBubble(n: WNote, now: Long) = Bubble(n) {
    Column {
        Text(n.text, style = style(onBubble(n.mine), 13.sp), maxLines = 1)
        Text(byline(n, now), style = style(onBubble(n.mine), 10.sp), maxLines = 1)
    }
}

/** 🎤 bubble: tapping it opens the app and plays this voice note. */
@Composable
private fun VoiceBubble(n: WNote, wave: Bitmap, now: Long) =
    Bubble(n, actionStartActivity<MainActivity>(actionParametersOf(PlayVoiceKey to n.id))) {
        val c = GlanceTheme.colors
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(GlanceModifier.size(26.dp).cornerRadius(13.dp).background(c.primary), contentAlignment = Alignment.Center) {
                Text("▶", style = style(c.onPrimary, 11.sp))
            }
            Spacer(GlanceModifier.width(8.dp))
            Column(GlanceModifier.defaultWeight()) {
                Image(
                    ImageProvider(wave), contentDescription = null,
                    modifier = GlanceModifier.height(12.dp).width(90.dp),
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(onBubble(n.mine)),
                )
                Text("${formatDuration(n.voiceMs ?: 0)} · ${byline(n, now)}", style = style(onBubble(n.mine), 10.sp), maxLines = 1)
            }
        }
    }

@Composable
private fun DoodleBubble(n: WNote, bmp: Bitmap?, now: Long) = Bubble(n) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (bmp != null) {
            Image(
                ImageProvider(bmp), contentDescription = "Doodle by ${n.author}",
                modifier = GlanceModifier.size(30.dp).cornerRadius(8.dp),
                contentScale = ContentScale.Crop,
            )
            Spacer(GlanceModifier.width(8.dp))
        }
        Column {
            Text("🎨 a doodle", style = style(onBubble(n.mine), 13.sp), maxLines = 1)
            Text(byline(n, now), style = style(onBubble(n.mine), 10.sp), maxLines = 1)
        }
    }
}

@Composable
private fun PhotoTile(photo: WPhoto?, bmp: Bitmap?, who: String, mine: Boolean, w: Dp, h: Dp, now: Long) {
    val c = GlanceTheme.colors
    var m = GlanceModifier.width(w).height(h).cornerRadius(20.dp).background(c.surfaceVariant)
    if (mine && bmp == null) m = m.clickable(open("photo"))
    Box(m, contentAlignment = if (bmp != null) Alignment.BottomStart else Alignment.Center) {
        if (photo != null && bmp != null) {
            Image(
                ImageProvider(bmp), contentDescription = "Photo by ${photo.author}",
                modifier = GlanceModifier.fillMaxSize().cornerRadius(20.dp),
                contentScale = ContentScale.Crop,
            )
            Box(GlanceModifier.padding(6.dp)) {
                Text(
                    "${photo.author} · ${ago(photo.at, now)}",
                    modifier = GlanceModifier.cornerRadius(10.dp).background(c.surface).padding(horizontal = 7.dp, vertical = 2.dp),
                    style = style(c.onSurface, 10.sp, FontWeight.Medium), maxLines = 1,
                )
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📷", style = TextStyle(fontSize = 20.sp))
                Text(
                    if (mine) "add your photo" else "nothing from $who yet",
                    style = style(c.onSurfaceVariant, 10.sp), maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun androidx.glance.layout.RowScope.Pill(label: String, bg: ColorProvider, fg: ColorProvider, onClick: Action, h: Dp) {
    Box(
        GlanceModifier.defaultWeight().height(h).cornerRadius(h / 2).background(bg).clickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = style(fg, 13.sp, FontWeight.Bold, title = true), maxLines = 1)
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
        Text(label, style = style(GlanceTheme.colors.onSurface, 15.sp, FontWeight.Medium, title = true))
    }
}

/** "2h" style, short enough for the widget. */
private fun ago(at: Long, now: Long): String {
    val mins = (now - at).coerceAtLeast(0) / 60_000
    return when {
        mins < 1 -> "now"
        mins < 60 -> "${mins}m"
        mins < 60 * 24 -> "${mins / 60}h"
        else -> "${mins / (60 * 24)}d"
    }
}

private fun byline(n: WNote, now: Long) = "${n.author} · ${ago(n.at, now)}"

/** A voice note's loudness bars, drawn white so the widget can tint them to match the wallpaper colors. */
private fun waveBitmap(wave: List<Int>): Bitmap {
    val bars = wave.take(24).ifEmpty { listOf(3, 5, 7, 4, 6, 8, 5, 3, 6, 4, 7, 5, 3, 5, 4, 6) }
    val barW = 6f; val gap = 4f; val h = 36f
    val bmp = Bitmap.createBitmap(((barW + gap) * bars.size).toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    bars.forEachIndexed { i, v ->
        val bh = h * (0.2f + 0.8f * v.coerceIn(0, 9) / 9f)
        val x = i * (barW + gap)
        canvas.drawRoundRect(x, (h - bh) / 2, x + barW, (h + bh) / 2, 3f, 3f, paint)
    }
    return bmp
}
