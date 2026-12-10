package fr.hydroscope.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Raleway (SIL Open Font License 1.1), chiffres alignés forcés (« lnum ») pour la lisibilité des valeurs. */
val Raleway = FontFamily(
    Font(R.font.raleway_regular, FontWeight.Normal),
    Font(R.font.raleway_medium, FontWeight.Medium),
    Font(R.font.raleway_semibold, FontWeight.SemiBold),
    Font(R.font.raleway_bold, FontWeight.Bold),
)

private fun style(size: Int, weight: FontWeight, line: Int) = TextStyle(
    fontFamily = Raleway,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontFeatureSettings = "lnum",
)

internal val HydroTypography = Typography(
    displayLarge = style(52, FontWeight.Bold, 60),
    displayMedium = style(42, FontWeight.Bold, 50),
    displaySmall = style(34, FontWeight.Bold, 42),
    headlineLarge = style(30, FontWeight.SemiBold, 38),
    headlineMedium = style(26, FontWeight.SemiBold, 34),
    headlineSmall = style(22, FontWeight.SemiBold, 30),
    titleLarge = style(20, FontWeight.SemiBold, 28),
    titleMedium = style(16, FontWeight.SemiBold, 24),
    titleSmall = style(14, FontWeight.SemiBold, 20),
    bodyLarge = style(16, FontWeight.Normal, 24),
    bodyMedium = style(14, FontWeight.Normal, 20),
    bodySmall = style(12, FontWeight.Normal, 16),
    labelLarge = style(14, FontWeight.SemiBold, 20),
    labelMedium = style(12, FontWeight.SemiBold, 16),
    labelSmall = style(11, FontWeight.Medium, 16),
)
