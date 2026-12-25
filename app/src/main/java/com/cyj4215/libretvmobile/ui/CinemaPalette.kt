package com.cyj4215.libretvmobile.ui

import androidx.compose.ui.graphics.Color

/**
 * Fixed cinema tokens for content laid over artwork and for the player. DESIGN.md mandates
 * pure white/ink and black scrims in these image-backed areas instead of theme color roles,
 * because the paper/ink palette flips between themes while the artwork does not.
 * Components must pull from here rather than hard-code Color.White / Color.Black / hex values.
 */
object CinemaPalette {
    /** Scrims sit over photography/video and stay black in both themes. */
    val Scrim: Color = Color.Black
    val OnScrim: Color = Color.White
    val OnScrimSecondary: Color = Color.White.copy(alpha = 0.8f)
    val OnScrimMuted: Color = Color.White.copy(alpha = 0.86f)
    val OnScrimDisabled: Color = Color.White.copy(alpha = 0.35f)
    val OnScrimControl: Color = Color.White.copy(alpha = 0.18f)
    val OnScrimControlOutline: Color = Color.White.copy(alpha = 0.4f)
    val TrackBase: Color = Color.White.copy(alpha = 0.26f)
    val TrackBuffered: Color = Color.White.copy(alpha = 0.42f)
    val TrackScrim: Color = Color.Black.copy(alpha = 0.5f)
    val RatingScrim: Color = Color.Black.copy(alpha = 0.68f)
    val SheetScrim: Color = Color.Black.copy(alpha = 0.6f)

    /** Paper-ink call to action placed on top of artwork. */
    val CtaSurface: Color = Color.White
    val CtaContent: Color = Color(0xFF111111)

    /** Banner readability gradient, bottom weighted. */
    val BannerScrimTop: Color = Color.Black.copy(alpha = 0.06f)
    val BannerScrimMid: Color = Color.Black.copy(alpha = 0.24f)
    val BannerScrimLow: Color = Color.Black.copy(alpha = 0.64f)

    /** Player top/bottom control scrims. */
    val PlayerScrimTop: Color = Color.Black.copy(alpha = 0.78f)
    val PlayerScrimMid: Color = Color.Black.copy(alpha = 0.38f)
    val PlayerScrimSoft: Color = Color.Black.copy(alpha = 0.56f)
    val ScrimBottom: Color = Color.Black.copy(alpha = 0.9f)
}
