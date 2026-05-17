package com.ytmusic.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// YouTube Music AMOLED Dark color palette
val YTMusicRed = Color(0xFFFF0000)
val YTMusicRedDark = Color(0xFFCC0000)
val YTMusicBackground = Color(0xFF000000)
val YTMusicSurface = Color(0xFF0F0F0F)
val YTMusicSurfaceVariant = Color(0xFF1A1A1A)
val YTMusicCard = Color(0xFF212121)
val YTMusicDivider = Color(0xFF2A2A2A)
val YTMusicOnSurface = Color(0xFFFFFFFF)
val YTMusicOnSurfaceVariant = Color(0xFFAAAAAA)
val YTMusicSecondary = Color(0xFFFF4444)
val YTMusicTertiary = Color(0xFFFF6B6B)
val YTMusicPlayerBar = Color(0xFF1A1A1A)

private val YTMusicColorScheme = darkColorScheme(
    primary = YTMusicRed,
    onPrimary = Color.White,
    primaryContainer = YTMusicRedDark,
    onPrimaryContainer = Color.White,
    secondary = YTMusicSecondary,
    onSecondary = Color.White,
    tertiary = YTMusicTertiary,
    background = YTMusicBackground,
    onBackground = YTMusicOnSurface,
    surface = YTMusicSurface,
    onSurface = YTMusicOnSurface,
    surfaceVariant = YTMusicSurfaceVariant,
    onSurfaceVariant = YTMusicOnSurfaceVariant,
    outline = YTMusicDivider,
    error = Color(0xFFCF6679),
    onError = Color.Black,
    scrim = Color(0x99000000),
    inverseSurface = Color(0xFFE6E1E5),
    inverseOnSurface = Color(0xFF1C1B1F),
    inversePrimary = YTMusicRedDark
)

@Composable
fun YTMusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = YTMusicColorScheme,
        typography = YTMusicTypography,
        content = content
    )
}
