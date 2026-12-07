package com.cyj4215.libretvmobile.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.cyj4215.libretvmobile.data.local.ThemeMode

private val Paper = Color(0xFFF4F1E8)
private val Ink = Color(0xFF111111)
private val PaperSurface = Color(0xFFFBFAF6)
private val PaperMuted = Color(0xFF686868)
private val PaperLine = Color(0xFFC8C4BA)
private val InkBackground = Color(0xFF0B0B0B)
private val InkText = Color(0xFFF3F1EA)
private val InkSurface = Color(0xFF141414)
private val InkMuted = Color(0xFFA6A39B)
private val InkLine = Color(0xFF2D2D2A)
private val Error = Color(0xFFB3261E)

private val PaperColors = lightColorScheme(
    primary = Ink,
    onPrimary = Paper,
    secondary = PaperMuted,
    onSecondary = Paper,
    background = Paper,
    onBackground = Ink,
    surface = PaperSurface,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE7E3D9),
    onSurfaceVariant = PaperMuted,
    outline = PaperLine,
    error = Error,
)

private val InkColors = darkColorScheme(
    primary = InkText,
    onPrimary = Ink,
    secondary = InkMuted,
    onSecondary = Ink,
    background = InkBackground,
    onBackground = InkText,
    surface = InkSurface,
    onSurface = InkText,
    surfaceVariant = Color(0xFF20201D),
    onSurfaceVariant = InkMuted,
    outline = InkLine,
    error = Color(0xFFFFB4AB),
)

private val PaperTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = FontFamily.Serif),
        displayMedium = displayMedium.copy(fontFamily = FontFamily.Serif),
        displaySmall = displaySmall.copy(fontFamily = FontFamily.Serif),
        headlineLarge = headlineLarge.copy(fontFamily = FontFamily.Serif),
        headlineMedium = headlineMedium.copy(fontFamily = FontFamily.Serif),
        headlineSmall = headlineSmall.copy(fontFamily = FontFamily.Serif),
        titleLarge = titleLarge.copy(fontFamily = FontFamily.Serif),
        titleMedium = titleMedium.copy(fontFamily = FontFamily.SansSerif),
        titleSmall = titleSmall.copy(fontFamily = FontFamily.SansSerif),
        bodyLarge = bodyLarge.copy(fontFamily = FontFamily.SansSerif),
        bodyMedium = bodyMedium.copy(fontFamily = FontFamily.SansSerif),
        bodySmall = bodySmall.copy(fontFamily = FontFamily.SansSerif),
        labelLarge = labelLarge.copy(fontFamily = FontFamily.SansSerif),
        labelMedium = labelMedium.copy(fontFamily = FontFamily.SansSerif),
        labelSmall = labelSmall.copy(fontFamily = FontFamily.SansSerif),
    )
}

@Composable
fun LibreTvMobileTheme(
    themeMode: ThemeMode = ThemeMode.PAPER,
    content: @Composable () -> Unit,
) {
    val useInk = when (themeMode) {
        ThemeMode.PAPER -> false
        ThemeMode.INK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useInk) InkColors else PaperColors,
        typography = PaperTypography,
        content = content,
    )
}
