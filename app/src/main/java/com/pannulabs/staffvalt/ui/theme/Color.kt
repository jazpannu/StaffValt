package com.pannulabs.staffvalt.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Brand: deep indigo to violet, on soft cool neutrals.
val PrimaryBlue = Color(0xFF4F46E5)
val PrimaryBlueVariant = Color(0xFF4338CA)
val SecondaryTeal = Color(0xFF0D9488)
val TertiaryAmber = Color(0xFFD97706)
val BackgroundLight = Color(0xFFF5F6FB)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFEEF0F7)
val OnPrimaryLight = Color(0xFFFFFFFF)
val OnSurfaceLight = Color(0xFF0F172A)
val OnSurfaceVariantLight = Color(0xFF5B6478)
val OutlineLight = Color(0xFFD5D9E5)

val PrimaryBlueDark = Color(0xFFA5B4FC)
val SecondaryTealDark = Color(0xFF5EEAD4)
val TertiaryAmberDark = Color(0xFFFBBF24)
val BackgroundDark = Color(0xFF0B0D17)
val SurfaceDark = Color(0xFF151827)
val SurfaceVariantDark = Color(0xFF1F2335)
val OnPrimaryDark = Color(0xFF1E1B4B)
val OnSurfaceDark = Color(0xFFF1F3FA)
val OnSurfaceVariantDark = Color(0xFF9AA3B8)
val OutlineDark = Color(0xFF2E3348)

// Status
val StatusSuccess = Color(0xFF10B981)
val StatusWarning = Color(0xFFF59E0B)
val StatusError = Color(0xFFEF4444)
val StatusInfo = Color(0xFF3B82F6)

// Categories
val PersonalCatColor = Color(0xFFDB2777)
val ServiceCatColor = Color(0xFF4F46E5)

/** The hero gradient used on the home header and the lock screen. */
val HeroGradient = Brush.linearGradient(
    listOf(Color(0xFF312E81), Color(0xFF4F46E5), Color(0xFF7C3AED))
)

/** Each folder's accent colour, looked up by its position in a palette. */
val FolderPalette = listOf(
    Color(0xFF4F46E5), // indigo
    Color(0xFF0EA5E9), // sky
    Color(0xFF10B981), // emerald
    Color(0xFF8B5CF6), // violet
    Color(0xFFF59E0B), // amber
    Color(0xFF14B8A6), // teal
    Color(0xFF6366F1), // periwinkle
    Color(0xFF64748B), // slate
    Color(0xFFEC4899), // pink
    Color(0xFF3B82F6), // blue
    Color(0xFFF97316), // orange
    Color(0xFF22C55E), // green
    Color(0xFFEF4444), // red
    Color(0xFF94A3B8)  // grey
)
