package com.oursecretnotes.app.ui.theme

import android.graphics.Typeface
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

// Pastel fallback, used on phones older than Android 12 (no wallpaper colors there).
val LightColors = lightColorScheme(
    primary = BlushDeep,
    onPrimary = Cream,
    primaryContainer = Blush,
    onPrimaryContainer = Cocoa,
    secondary = LavenderDeep,
    secondaryContainer = Lavender,
    onSecondaryContainer = Cocoa,
    tertiary = MintDeep,
    tertiaryContainer = Mint,
    onTertiaryContainer = Cocoa,
    background = Cream,
    onBackground = Cocoa,
    surface = Cream,
    onSurface = Cocoa,
    surfaceVariant = Peach,
    onSurfaceVariant = Cocoa,
)

val DarkColors = darkColorScheme(
    primary = Blush,
    onPrimary = Cocoa,
    primaryContainer = BlushDeep,
    onPrimaryContainer = Cream,
    secondary = Lavender,
    secondaryContainer = LavenderDeep,
    onSecondaryContainer = Cream,
    tertiary = Mint,
    tertiaryContainer = MintDeep,
    onTertiaryContainer = Plum,
    background = Plum,
    onBackground = MistText,
    surface = PlumSurface,
    onSurface = MistText,
    surfaceVariant = PlumCard,
    onSurfaceVariant = MistText,
)

// Extra-round corners everywhere for the soft look
private val SoftShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

/**
 * The Pixel's own font (Google Sans), the same one the home screen and clock use.
 * On phones that don't have it, Android quietly falls back to its normal font.
 */
val PixelFont: FontFamily = FontFamily(Typeface.create("google-sans", Typeface.NORMAL))

private fun Typography.withFont(f: FontFamily): Typography {
    fun TextStyle.f() = copy(fontFamily = f)
    return copy(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
    )
}

@Composable
fun OurSecretNotesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Android 12+: take the colors from your wallpaper (Material You), so the app matches your phone.
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colors,
        shapes = SoftShapes,
        typography = Typography().withFont(PixelFont),
        content = content,
    )
}
