package com.pannulabs.staffvalt

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.pannulabs.staffvalt.data.model.DocFolder
import com.pannulabs.staffvalt.ui.theme.BackgroundDark
import com.pannulabs.staffvalt.ui.theme.BackgroundLight
import com.pannulabs.staffvalt.ui.theme.DarkVaultColors
import com.pannulabs.staffvalt.ui.theme.LightVaultColors
import com.pannulabs.staffvalt.ui.theme.OnSurfaceVariantDark
import com.pannulabs.staffvalt.ui.theme.OnSurfaceVariantLight
import com.pannulabs.staffvalt.ui.theme.SurfaceDark
import com.pannulabs.staffvalt.ui.theme.SurfaceLight
import com.pannulabs.staffvalt.ui.theme.TINT_ALPHA
import com.pannulabs.staffvalt.ui.theme.VaultColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every colour used for text stays readable (WCAG AA, 4.5:1) in both themes. */
class VaultColorsTest {
    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun check(name: String, colors: VaultColors, secondaryText: Color, backgrounds: List<Color>) {
        assertEquals(DocFolder.entries.size, colors.folders.size)
        val accents = colors.folders + colors.success + colors.warning
        backgrounds.forEach { background ->
            assertTrue("$name secondary text", contrast(secondaryText, background) >= 4.5f)
            accents.forEachIndexed { i, accent ->
                val tint = accent.copy(alpha = TINT_ALPHA).compositeOver(background)
                assertTrue("$name accent $i on background", contrast(accent, background) >= 4.5f)
                assertTrue("$name accent $i on its tint: ${contrast(accent, tint)}", contrast(accent, tint) >= 4.5f)
            }
        }
        colors.folders.forEachIndexed { i, folder ->
            assertTrue("$name icon on folder $i", contrast(colors.onFolder, folder) >= 4.5f)
        }
    }

    @Test
    fun lightThemeIsReadable() =
        check("light", LightVaultColors, OnSurfaceVariantLight, listOf(SurfaceLight, BackgroundLight))

    @Test
    fun darkThemeIsReadable() =
        check("dark", DarkVaultColors, OnSurfaceVariantDark, listOf(SurfaceDark, BackgroundDark))
}
