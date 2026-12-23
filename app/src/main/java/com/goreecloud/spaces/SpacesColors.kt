package com.goreecloud.spaces

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Slate and green, from the approved icon. Slate is the page and its text; green marks what can be tapped.
 * Every role the screens use is set, so none falls back to Material's default purple.
 * The window backgrounds in res/values and res/values-night must match `background`.
 */
internal object SpacesColors {
    val light = lightColorScheme(
        primary = Color(0xFF0B6B48), onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFB9F2D6), onPrimaryContainer = Color(0xFF052E1E),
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
}

/** Material draws outlined buttons in gray with a faint border. Here they are green, with a border that is easy to see. */
@Composable
internal fun SecondaryButton(onClick: () -> Unit, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) = OutlinedButton(
    onClick = onClick, enabled = enabled,
    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
    border = if (enabled) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else ButtonDefaults.outlinedButtonBorder(false),
    content = content,
)
