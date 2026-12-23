package com.goreecloud.spaces

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpacesColorsTest {
    private fun contrast(a: Color, b: Color): Double {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05) / (dark + 0.05)
    }

    /** WCAG AA: 4.5 for text, 3 for the outline of a button or field. */
    private fun readable(c: ColorScheme) {
        val pages = mapOf("surface" to c.surface, "dialog" to c.surfaceContainerHigh)
        for ((page, back) in pages) {
            for ((name, text) in mapOf("onSurface" to c.onSurface, "onSurfaceVariant" to c.onSurfaceVariant, "primary" to c.primary, "error" to c.error))
                assertTrue("$name on $page is ${contrast(text, back)}", contrast(text, back) >= 4.5)
            assertTrue("outline on $page is ${contrast(c.outline, back)}", contrast(c.outline, back) >= 3.0)
        }
        for ((name, pair) in mapOf(
            "primary" to (c.onPrimary to c.primary), "primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
            "secondary" to (c.onSecondary to c.secondary), "secondaryContainer" to (c.onSecondaryContainer to c.secondaryContainer),
            "tertiary" to (c.onTertiary to c.tertiary), "tertiaryContainer" to (c.onTertiaryContainer to c.tertiaryContainer),
            "inverse" to (c.inverseOnSurface to c.inverseSurface),
        )) assertTrue("text on $name is ${contrast(pair.first, pair.second)}", contrast(pair.first, pair.second) >= 4.5)
    }

    private fun roles(c: ColorScheme) = mapOf(
        "primary" to c.primary, "primaryContainer" to c.primaryContainer, "secondary" to c.secondary,
        "secondaryContainer" to c.secondaryContainer, "tertiary" to c.tertiary, "tertiaryContainer" to c.tertiaryContainer,
        "background" to c.background, "surface" to c.surface, "surfaceVariant" to c.surfaceVariant, "onSurface" to c.onSurface,
        "onSurfaceVariant" to c.onSurfaceVariant, "surfaceTint" to c.surfaceTint, "inversePrimary" to c.inversePrimary,
        "inverseSurface" to c.inverseSurface, "outline" to c.outline, "outlineVariant" to c.outlineVariant,
        "surfaceBright" to c.surfaceBright, "surfaceDim" to c.surfaceDim, "surfaceContainerLow" to c.surfaceContainerLow,
        "surfaceContainer" to c.surfaceContainer, "surfaceContainerHigh" to c.surfaceContainerHigh,
        "surfaceContainerHighest" to c.surfaceContainerHighest,
    )

    private fun noDefaults(ours: ColorScheme, material: ColorScheme) {
        val defaults = roles(material)
        for ((name, color) in roles(ours)) assertTrue("$name is still Material's default", color != defaults[name])
    }

    private fun windowBackground(folder: String, name: String = "spaces_window"): String =
        Regex("""name="$name">(#\w{6})<""").find(File("src/main/res/$folder/spaces_window.xml").readText())!!.groupValues[1]

    private fun hex(color: Color) = "#%06X".format(color.toArgb() and 0xFFFFFF)

    @Test fun lightTextIsReadable() = readable(SpacesColors.light)
    @Test fun darkTextIsReadable() = readable(SpacesColors.dark)
    @Test fun workTextIsReadable() {
        val c = SpacesColors.work
        readable(c)
        assertTrue(contrast(c.onSurfaceVariant, c.surfaceContainerLow) >= 4.5)
        for (page in listOf(c.background, c.surfaceContainerLow)) assertTrue(contrast(SpacesColors.ice, page) >= 4.5)
    }
    @Test fun fixedPairsAreReadable() {
        for ((ink, back) in listOf(SpacesColors.onIce to SpacesColors.ice, SpacesColors.onGreen to SpacesColors.green, SpacesColors.ink to Color.White,
            SpacesColors.onSlateSoft to SpacesColors.deepSlate, SpacesColors.onSlateSoft to SpacesColors.slate))
            assertTrue("${contrast(ink, back)}", contrast(ink, back) >= 4.5)
    }
    @Test fun workHasNoMaterialDefaults() = noDefaults(SpacesColors.work, darkColorScheme())
    @Test fun lightHasNoMaterialDefaults() = noDefaults(SpacesColors.light, lightColorScheme())
    @Test fun darkHasNoMaterialDefaults() = noDefaults(SpacesColors.dark, darkColorScheme())
    @Test fun windowMatchesThePage() {
        assertEquals(hex(SpacesColors.light.background), windowBackground("values"))
        assertEquals(hex(SpacesColors.dark.background), windowBackground("values-night"))
        assertEquals(hex(SpacesColors.work.background), windowBackground("values", "spaces_window_work"))
    }
}
