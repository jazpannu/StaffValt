package com.pannulabs.staffvalt.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pannulabs.staffvalt.R

/** Latin letters only; Hindi, Punjabi and other scripts fall back to the phone's own font. */
private val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold)
)

private fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
    fontFamily = PlusJakartaSans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp
)

/** One type scale for the whole app. Nothing is smaller than 12sp. */
val Typography = Typography(
    displayLarge = style(52, 60, FontWeight.Bold, -1.0),
    displayMedium = style(44, 52, FontWeight.Bold, -0.75),
    displaySmall = style(36, 44, FontWeight.Bold, -0.5),
    headlineLarge = style(32, 40, FontWeight.Bold, -0.5),
    headlineMedium = style(26, 34, FontWeight.Bold, -0.4),
    headlineSmall = style(22, 30, FontWeight.Bold, -0.3),
    titleLarge = style(20, 28, FontWeight.Bold, -0.2),
    titleMedium = style(16, 24, FontWeight.Bold),
    titleSmall = style(14, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 21, FontWeight.Normal),
    bodySmall = style(13, 19, FontWeight.Normal),
    labelLarge = style(14, 20, FontWeight.SemiBold),
    labelMedium = style(12, 16, FontWeight.SemiBold),
    labelSmall = style(12, 16, FontWeight.Medium)
)
