package fr.hydroscope.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Raleway (SIL Open Font License 1.1), comme Débits Doubs-Loue. */
val Raleway = FontFamily(
    Font(R.font.raleway_regular, FontWeight.Normal),
    Font(R.font.raleway_medium, FontWeight.Medium),
    Font(R.font.raleway_semibold, FontWeight.SemiBold),
    Font(R.font.raleway_bold, FontWeight.Bold),
)

/** Raleway dessine par défaut des chiffres « elzéviriens » : on force les chiffres alignés. */
private const val LINING = "lnum"

private fun TextStyle.raleway(weight: FontWeight) =
    copy(fontFamily = Raleway, fontWeight = weight, fontFeatureSettings = LINING)

private val base = Typography()

/** Typographie identique à Débits Doubs-Loue (tailles Material 3, graisses Raleway). */
internal val HydroTypography = Typography(
    displayLarge = base.displayLarge.raleway(FontWeight.Bold),
    displayMedium = base.displayMedium.raleway(FontWeight.Bold),
    displaySmall = base.displaySmall.raleway(FontWeight.Bold),
    headlineLarge = base.headlineLarge.raleway(FontWeight.Bold),
    headlineMedium = base.headlineMedium.raleway(FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.raleway(FontWeight.SemiBold),
    titleLarge = base.titleLarge.raleway(FontWeight.SemiBold),
    titleMedium = base.titleMedium.raleway(FontWeight.SemiBold),
    titleSmall = base.titleSmall.raleway(FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.raleway(FontWeight.Normal),
    bodyMedium = base.bodyMedium.raleway(FontWeight.Normal),
    bodySmall = base.bodySmall.raleway(FontWeight.Medium),
    labelLarge = base.labelLarge.raleway(FontWeight.SemiBold),
    labelMedium = base.labelMedium.raleway(FontWeight.SemiBold),
    labelSmall = base.labelSmall.raleway(FontWeight.SemiBold),
)

/** Style des grands chiffres (débit principal). */
val BigNumberStyle = TextStyle(
    fontFamily = Raleway,
    fontWeight = FontWeight.Bold,
    fontSize = 34.sp,
    lineHeight = 38.sp,
    fontFeatureSettings = LINING,
)
