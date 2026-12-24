package com.pannulabs.staffvalt.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Brand: deep indigo to violet, on soft cool neutrals.
val PrimaryBlue = Color(0xFF4F46E5)
val SecondaryTeal = Color(0xFF0F766E)
val TertiaryAmber = Color(0xFF9A4A07)
val BackgroundLight = Color(0xFFF5F6FB)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFEEF0F7)
val OnPrimaryLight = Color(0xFFFFFFFF)
val OnSurfaceLight = Color(0xFF0F172A)
val OnSurfaceVariantLight = Color(0xFF535C70)
val OutlineLight = Color(0xFF7C859B)
val OutlineVariantLight = Color(0xFFE1E5EF)

val PrimaryBlueDark = Color(0xFFA5B4FC)
val SecondaryTealDark = Color(0xFF5EEAD4)
val TertiaryAmberDark = Color(0xFFFBBF24)
val BackgroundDark = Color(0xFF0B0D17)
val SurfaceDark = Color(0xFF151827)
val SurfaceVariantDark = Color(0xFF1F2335)
val OnPrimaryDark = Color(0xFF1E1B4B)
val OnSurfaceDark = Color(0xFFF1F3FA)
val OnSurfaceVariantDark = Color(0xFFA7B0C4)
val OutlineDark = Color(0xFF6B7490)
val OutlineVariantDark = Color(0xFF2A2F45)

/** The gradient behind the home header, onboarding and the lock screen. White text goes on it. */
val HeroGradient = Brush.linearGradient(
    listOf(Color(0xFF312E81), Color(0xFF4F46E5), Color(0xFF6D35E0))
)

/** How strongly an accent colour tints the area behind its own icon or text. */
const val TINT_ALPHA = 0.12f

/**
 * Colours Material's scheme has no role for. Each is readable (4.5:1) as text on a card and on its
 * own tint, which is why light and dark themes have separate values.
 */
@Immutable
class VaultColors(
    val success: Color,
    val warning: Color,
    /** What goes on top of a solid folder colour. */
    val onFolder: Color,
    /** One accent for each folder, in the order the folders are declared. */
    val folders: List<Color>
)

val LightVaultColors = VaultColors(
    success = Color(0xFF046C4E),
    warning = Color(0xFF9A4A07),
    onFolder = Color.White,
    folders = listOf(
        Color(0xFF4338CA), // indigo
        Color(0xFF0369A1), // sky
        Color(0xFF046C4E), // emerald
        Color(0xFF6D28D9), // violet
        Color(0xFF9A4A07), // amber
        Color(0xFF0F6B64), // teal
        Color(0xFF0E6A85), // cyan
        Color(0xFF475569), // slate
        Color(0xFFBE185D), // pink
        Color(0xFF1D4ED8), // blue
        Color(0xFFAF3A0A), // orange
        Color(0xFF166534), // green
        Color(0xFFB91C1C), // red
        Color(0xFF4B5563) // grey
    )
)

val DarkVaultColors = VaultColors(
    success = Color(0xFF6EE7B7),
    warning = Color(0xFFFCD34D),
    onFolder = Color(0xFF0B0D17),
    folders = listOf(
        Color(0xFFA5B4FC),
        Color(0xFF7DD3FC),
        Color(0xFF6EE7B7),
        Color(0xFFC4B5FD),
        Color(0xFFFCD34D),
        Color(0xFF5EEAD4),
        Color(0xFF67E8F9),
        Color(0xFFCBD5E1),
        Color(0xFFF9A8D4),
        Color(0xFF93C5FD),
        Color(0xFFFDBA74),
        Color(0xFF86EFAC),
        Color(0xFFFCA5A5),
        Color(0xFFD1D5DB)
    )
)
