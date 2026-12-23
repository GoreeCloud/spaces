package com.goreecloud.spaces

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Slate and green, from the approved icon. Slate is the page and its text; green marks what can be tapped.
 * Personal follows light or dark. Work is always slate, so the two spaces never look alike.
 * Every role the screens use is set, so none falls back to Material's default purple.
 * The window backgrounds in res/values and res/values-night must match `background`.
 */
internal object SpacesColors {
    val light = lightColorScheme(
        primary = Color(0xFF0B6B48), onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD8F3E5), onPrimaryContainer = Color(0xFF0A5A3C),
        inversePrimary = Color(0xFF35D08F),
        secondary = Color(0xFF4A5B70), onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFDCE4ED), onSecondaryContainer = Color(0xFF1B2430),
        tertiary = Color(0xFF26313F), onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD3DCE6), onTertiaryContainer = Color(0xFF1B2430),
        background = Color(0xFFF6F8FA), onBackground = Color(0xFF1B2430),
        surface = Color(0xFFF6F8FA), onSurface = Color(0xFF1B2430),
        surfaceVariant = Color(0xFFDCE3EA), onSurfaceVariant = Color(0xFF45525F),
        surfaceTint = Color(0xFF0B6B48),
        inverseSurface = Color(0xFF26313F), inverseOnSurface = Color(0xFFEFF3F7),
        outline = Color(0xFF6B7A8C), outlineVariant = Color(0xFFCBD3DC),
        surfaceBright = Color(0xFFF6F8FA), surfaceDim = Color(0xFFD5DCE3),
        surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFEFF3F7),
        surfaceContainer = Color(0xFFE9EEF3), surfaceContainerHigh = Color(0xFFE3E9EF),
        surfaceContainerHighest = Color(0xFFDCE3EA),
    )
    val dark = darkColorScheme(
        primary = Color(0xFF35D08F), onPrimary = Color(0xFF05291A),
        primaryContainer = Color(0xFF0F5137), onPrimaryContainer = Color(0xFFB9F2D6),
        inversePrimary = Color(0xFF0B6B48),
        secondary = Color(0xFFB3C2D3), onSecondary = Color(0xFF1E2936),
        secondaryContainer = Color(0xFF354354), onSecondaryContainer = Color(0xFFDCE4ED),
        tertiary = Color(0xFFCBD6E2), onTertiary = Color(0xFF1E2936),
        tertiaryContainer = Color(0xFF3B4858), onTertiaryContainer = Color(0xFFE3E9F0),
        background = Color(0xFF141B24), onBackground = Color(0xFFE3E9F0),
        surface = Color(0xFF141B24), onSurface = Color(0xFFE3E9F0),
        surfaceVariant = Color(0xFF313D4C), onSurfaceVariant = Color(0xFFB6C2D0),
        surfaceTint = Color(0xFF35D08F),
        inverseSurface = Color(0xFFE3E9F0), inverseOnSurface = Color(0xFF26313F),
        outline = Color(0xFF8296AD), outlineVariant = Color(0xFF3B4858),
        surfaceBright = Color(0xFF354354), surfaceDim = Color(0xFF141B24),
        surfaceContainerLowest = Color(0xFF0F151C), surfaceContainerLow = Color(0xFF19222C),
        surfaceContainer = Color(0xFF1D2733), surfaceContainerHigh = Color(0xFF26313F),
        surfaceContainerHighest = Color(0xFF313D4C),
    )

    val slate = Color(0xFF26313F)
    val deepSlate = Color(0xFF141B24)
    val softSlate = Color(0xFF8296AD)
    val onSlateSoft = Color(0xFFCBD6E2)
    val green = Color(0xFF35D08F)
    val onGreen = Color(0xFF05291A)
    val ink = Color(0xFF1B2430)
    /** Frozen apps. Always shown with a snowflake or the word, never by color alone. */
    val ice = Color(0xFFA9DAF7)
    val onIce = Color(0xFF12344A)

    val work = dark.copy(
        background = slate, surface = slate, onBackground = Color(0xFFFFFFFF), onSurface = Color(0xFFFFFFFF), onSurfaceVariant = onSlateSoft,
        surfaceContainerLow = deepSlate, surfaceContainerHigh = Color(0xFF354354), outlineVariant = Color(0xFF4B6176),
        inverseSurface = Color(0xFFF6F8FA), inverseOnSurface = ink, inversePrimary = Color(0xFF0B6B48),
    )
}

@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: FontWeight) = Font(R.font.figtree, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** Figtree, bundled so nothing is fetched. License: assets/licenses/Figtree-OFL.txt. */
private val Figtree = FontFamily(figtree(FontWeight.Normal), figtree(FontWeight.Medium), figtree(FontWeight.SemiBold), figtree(FontWeight.Bold))
private fun type(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) =
    TextStyle(fontFamily = Figtree, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = (size * tracking).sp)

/** Text and glyphs follow the page, light or dark. */
@Composable
internal fun SpacesTheme(scheme: ColorScheme, content: @Composable () -> Unit) = MaterialTheme(scheme, typography = SpacesType) {
    CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
}

internal val SpacesType = Typography(
    displayLarge = type(56, 60, FontWeight.Bold, -0.03), displayMedium = type(48, 52, FontWeight.Bold, -0.03), displaySmall = type(40, 44, FontWeight.Bold, -0.03),
    headlineLarge = type(32, 38, FontWeight.Bold, -0.02), headlineMedium = type(28, 33, FontWeight.Bold, -0.02), headlineSmall = type(24, 30, FontWeight.Bold, -0.01),
    titleLarge = type(22, 28, FontWeight.Bold), titleMedium = type(17, 23, FontWeight.SemiBold), titleSmall = type(15, 20, FontWeight.SemiBold),
    bodyLarge = type(16, 23, FontWeight.Normal), bodyMedium = type(14, 20, FontWeight.Normal), bodySmall = type(13, 18, FontWeight.Normal),
    labelLarge = type(15, 20, FontWeight.SemiBold), labelMedium = type(13, 18, FontWeight.Medium), labelSmall = type(12, 16, FontWeight.Medium),
)

/** The empty place that the copy will take. */
internal fun Modifier.dashedTile(color: Color) = drawBehind {
    val w = 3.dp.toPx()
    drawRoundRect(color, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(size.width / 3),
        Stroke(w, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 8.dp.toPx()))))
}
