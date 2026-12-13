package com.oursecretnotes.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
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

private val DarkColors = darkColorScheme(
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

@Composable
fun OurSecretNotesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = SoftShapes,
        content = content,
    )
}
