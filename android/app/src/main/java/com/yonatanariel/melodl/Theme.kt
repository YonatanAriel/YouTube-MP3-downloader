package com.yonatanariel.melodl

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Night-plum surfaces with one warm amber for "get this song". */
object Palette {
    val Ink = Color(0xFF16121F)
    val Plum = Color(0xFF211B2E)
    val PlumRaised = Color(0xFF2C2440)
    val Line = Color(0xFF3B3252)
    val Amber = Color(0xFFFFB547)
    val Coral = Color(0xFFFF7A59)
    val OnAmber = Color(0xFF2A1700)
    val Lilac = Color(0xFFB4A6FF)
    val Text = Color(0xFFF4EFFF)
    val Muted = Color(0xFFA9A0C0)
    val Error = Color(0xFFFF8A80)
    val Saved = Color(0xFF8BE3B0)
    val AmberLight = Color(0xFFFFC56E)

    /** The logo's amber-to-coral fade, used only where the app says "get this song". */
    val Sunset = Brush.linearGradient(listOf(AmberLight, Coral))
}

/** Rubik covers Hebrew and Latin, so mixed playlists read evenly. */
val Rubik = FontFamily(
    Font(R.font.rubik_regular, FontWeight.Normal),
    Font(R.font.rubik_medium, FontWeight.Medium),
    Font(R.font.rubik_semibold, FontWeight.SemiBold),
)

/** Bricolage Grotesque for the wordmark and headings (Latin only). */
val Bricolage = FontFamily(
    Font(R.font.bricolage_semibold, FontWeight.SemiBold),
    Font(R.font.bricolage_extrabold, FontWeight.ExtraBold),
)

private val type = Typography(
    headlineSmall = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.03).em),
    titleLarge = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.01).em),
    titleMedium = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum"),
    labelSmall = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, fontFeatureSettings = "tnum"),
)

@Composable
fun MelodlTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Amber,
            onPrimary = Palette.OnAmber,
            secondary = Palette.Lilac,
            onSecondary = Palette.Ink,
            background = Palette.Ink,
            onBackground = Palette.Text,
            surface = Palette.Ink,
            onSurface = Palette.Text,
            surfaceVariant = Palette.PlumRaised,
            onSurfaceVariant = Palette.Muted,
            surfaceContainer = Palette.Plum,
            surfaceContainerHigh = Palette.PlumRaised,
            surfaceContainerHighest = Palette.PlumRaised,
            surfaceContainerLow = Palette.Plum,
            outline = Palette.Line,
            outlineVariant = Palette.Line,
            error = Palette.Error,
            inverseSurface = Palette.Text,
            inverseOnSurface = Palette.Ink,
        ),
        typography = type,
        content = content,
    )
}
