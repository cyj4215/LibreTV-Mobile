package com.cyj4215.libretvmobile.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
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

/** Paper-cut control geometry shared by filled and outlined actions. */
internal val PaperControlShape = RoundedCornerShape(8.dp)

/** Paper geometry for Material components: 6dp fields/menus, 8dp controls, 10dp cards, 12dp sheets. */
private val PaperShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = PaperControlShape,
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

/**
 * Paper theme fills every Material color role with the warm paper ink family so menus,
 * dialogs, navigation indicators and cards never fall back to the cool default M3 palette.
 */
private val PaperColors = lightColorScheme(
    primary = Ink,
    onPrimary = Paper,
    primaryContainer = Color(0xFFE7E3D9),
    onPrimaryContainer = Ink,
    inversePrimary = Color(0xFFC8C4BA),
    secondary = PaperMuted,
    onSecondary = PaperSurface,
    secondaryContainer = Color(0xFFE7E3D9),
    onSecondaryContainer = Ink,
    tertiary = Color(0xFF5F5C54),
    onTertiary = PaperSurface,
    tertiaryContainer = Color(0xFFE3DFD5),
    onTertiaryContainer = Ink,
    background = Paper,
    onBackground = Ink,
    surface = PaperSurface,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE7E3D9),
    onSurfaceVariant = PaperMuted,
    surfaceTint = PaperMuted,
    inverseSurface = Color(0xFF2B2B27),
    inverseOnSurface = Paper,
    error = Error,
    onError = Color.White,
    errorContainer = Color(0xFFF6DEDB),
    onErrorContainer = Color(0xFF410E0B),
    outline = PaperLine,
    outlineVariant = Color(0xFFDDD9CF),
    scrim = Color.Black,
    surfaceBright = PaperSurface,
    surfaceContainer = Color(0xFFF2EFE6),
    surfaceContainerHigh = Color(0xFFECE8DE),
    surfaceContainerHighest = Color(0xFFE5E1D6),
    surfaceContainerLow = Color(0xFFF8F5EE),
    surfaceContainerLowest = PaperSurface,
    surfaceDim = Color(0xFFE9E5DB),
)

/** Ink theme is the same paper world after dark: warm off-black containers, pale ink type. */
private val InkColors = darkColorScheme(
    primary = InkText,
    onPrimary = Ink,
    primaryContainer = Color(0xFF2B2A26),
    onPrimaryContainer = InkText,
    inversePrimary = Ink,
    secondary = InkMuted,
    onSecondary = Ink,
    secondaryContainer = Color(0xFF2D2B26),
    onSecondaryContainer = InkText,
    tertiary = Color(0xFFCFCABC),
    onTertiary = Color(0xFF1B1A17),
    tertiaryContainer = Color(0xFF3B3833),
    onTertiaryContainer = InkText,
    background = InkBackground,
    onBackground = InkText,
    surface = InkSurface,
    onSurface = InkText,
    surfaceVariant = Color(0xFF20201D),
    onSurfaceVariant = InkMuted,
    surfaceTint = InkText,
    inverseSurface = InkText,
    inverseOnSurface = InkBackground,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = InkLine,
    outlineVariant = Color(0xFF3A3935),
    scrim = Color.Black,
    surfaceBright = Color(0xFF32312D),
    surfaceContainer = Color(0xFF171715),
    surfaceContainerHigh = Color(0xFF1F1E1B),
    surfaceContainerHighest = Color(0xFF272622),
    surfaceContainerLow = Color(0xFF111110),
    surfaceContainerLowest = Color(0xFF080808),
    surfaceDim = InkBackground,
)

/** Every title-level role speaks serif; body, labels and controls stay system sans. */
private val PaperTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = FontFamily.Serif),
        displayMedium = displayMedium.copy(fontFamily = FontFamily.Serif),
        displaySmall = displaySmall.copy(fontFamily = FontFamily.Serif),
        headlineLarge = headlineLarge.copy(fontFamily = FontFamily.Serif),
        headlineMedium = headlineMedium.copy(fontFamily = FontFamily.Serif),
        headlineSmall = headlineSmall.copy(fontFamily = FontFamily.Serif),
        titleLarge = titleLarge.copy(fontFamily = FontFamily.Serif),
        titleMedium = titleMedium.copy(fontFamily = FontFamily.Serif),
        titleSmall = titleSmall.copy(fontFamily = FontFamily.Serif),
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
        shapes = PaperShapes,
        content = content,
    )
}
