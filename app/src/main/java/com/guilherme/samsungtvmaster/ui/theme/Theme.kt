package com.guilherme.samsungtvmaster.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF07111F)
private val SurfaceDark = Color(0xFF0E1B2C)
private val SurfaceDarkHigh = Color(0xFF16273D)
private val Cyan = Color(0xFF7CD4FD)
private val CyanDeep = Color(0xFF0B6E99)
private val Amber = Color(0xFFFFB86B)
private val Coral = Color(0xFFFF8A80)
private val Mint = Color(0xFF7BE0B8)

private val DarkColors = darkColorScheme(
    primary = Cyan,
    onPrimary = Color(0xFF00283A),
    primaryContainer = Color(0xFF0B4A66),
    onPrimaryContainer = Color(0xFFCDEFFF),
    secondary = Amber,
    onSecondary = Color(0xFF3D2200),
    secondaryContainer = Color(0xFF5A3A12),
    onSecondaryContainer = Color(0xFFFFDDBB),
    tertiary = Mint,
    onTertiary = Color(0xFF003825),
    background = Ink,
    onBackground = Color(0xFFE6F0FA),
    surface = SurfaceDark,
    onSurface = Color(0xFFE6F0FA),
    surfaceVariant = SurfaceDarkHigh,
    onSurfaceVariant = Color(0xFFB5C7DA),
    outline = Color(0xFF3B5168),
    outlineVariant = Color(0xFF24384D),
    error = Coral,
    onError = Color(0xFF3A0906),
    errorContainer = Color(0xFF5C1A14),
    onErrorContainer = Color(0xFFFFDAD5)
)

private val LightColors = lightColorScheme(
    primary = CyanDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC9ECFF),
    onPrimaryContainer = Color(0xFF001E2C),
    secondary = Color(0xFF8A5300),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDDB8),
    onSecondaryContainer = Color(0xFF2C1700),
    tertiary = Color(0xFF006B4A),
    onTertiary = Color.White,
    background = Color(0xFFF3F7FB),
    onBackground = Color(0xFF101820),
    surface = Color.White,
    onSurface = Color(0xFF101820),
    surfaceVariant = Color(0xFFE3EBF3),
    onSurfaceVariant = Color(0xFF42505F),
    outline = Color(0xFF8A99A8),
    outlineVariant = Color(0xFFCDD8E3),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

@Composable
fun TvMasterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
