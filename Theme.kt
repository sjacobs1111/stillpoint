package com.stillpoint.wuwei.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object ZenColors {
    // Light (Yang — Washi Rice Paper)
    val WashiBg = Color(0xFFF4EFE6)
    val WashiCard = Color(0xFFFAF7F0)
    val WashiSubtle = Color(0xFFEAE3D5)
    val SumiInk = Color(0xFF1C1B19)
    val SumiMuted = Color(0xFF5A564E)
    val Cinnabar = Color(0xFFA33B2E)
    val Sage = Color(0xFF3D5A4E)
    val Bronze = Color(0xFFA27842)
    val BorderLight = Color(0xFFDDD5C7)

    // Dark (Yin — Sumi Ink Night)
    val DarkBg = Color(0xFF141413)
    val DarkCard = Color(0xFF1D1C1A)
    val DarkSubtle = Color(0xFF282622)
    val MoonInk = Color(0xFFF0EAE0)
    val MoonMuted = Color(0xFFA69E92)
    val CinnabarDark = Color(0xFFE06A5B)
    val SageDark = Color(0xFF5E8C79)
    val BronzeDark = Color(0xFFCFA063)
    val BorderDark = Color(0xFF322F2A)
}

private val LightZenScheme = lightColorScheme(
    primary = ZenColors.SumiInk,
    onPrimary = ZenColors.WashiCard,
    secondary = ZenColors.Sage,
    onSecondary = Color.White,
    tertiary = ZenColors.Cinnabar,
    background = ZenColors.WashiBg,
    onBackground = ZenColors.SumiInk,
    surface = ZenColors.WashiCard,
    onSurface = ZenColors.SumiInk,
    surfaceVariant = ZenColors.WashiSubtle,
    onSurfaceVariant = ZenColors.SumiMuted,
    outline = ZenColors.BorderLight
)

private val DarkZenScheme = darkColorScheme(
    primary = ZenColors.MoonInk,
    onPrimary = ZenColors.DarkBg,
    secondary = ZenColors.SageDark,
    onSecondary = ZenColors.DarkBg,
    tertiary = ZenColors.CinnabarDark,
    background = ZenColors.DarkBg,
    onBackground = ZenColors.MoonInk,
    surface = ZenColors.DarkCard,
    onSurface = ZenColors.MoonInk,
    surfaceVariant = ZenColors.DarkSubtle,
    onSurfaceVariant = ZenColors.MoonMuted,
    outline = ZenColors.BorderDark
)

@Composable
fun StillpointTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkZenScheme else LightZenScheme,
        content = content
    )
}
