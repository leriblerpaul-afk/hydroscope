package fr.hydroscope.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import fr.hydroscope.core.hydrology.SeasonalClass
import fr.hydroscope.core.hydrology.TrendDirection
import fr.hydroscope.core.model.VigilanceLevel

/**
 * Charte graphique reprise À L'IDENTIQUE de Débits Doubs-Loue, à la demande de son auteur
 * (propriétaire des deux applications) : mêmes couleurs, mêmes formes, même typographie.
 * Toutes les couleurs de l'application passent par ce fichier.
 */
object Palette {
    val Marine = Color(0xFF084873)
    val Canard = Color(0xFF009BBD)
    val Vert = Color(0xFF95C11F)
    val Turquoise = Color(0xFF11E9BF)
    val Nuit = Color(0xFF211841)
    val Sable = Color(0xFFE5E3DF)
    val Blanc = Color(0xFFFFFFFF)
    val Encre = Color(0xFF0E1B26)
    val Erreur = Color(0xFFB3261E)
}

/** Couleurs des états hydrologiques calculés (jamais celles de la vigilance officielle). */
object EtatColors {
    /** Sous le QMNA5. */
    val Critique = Color(0xFFC62828)
    val Basses = Color(0xFFE39B17)
    val Normal = Palette.Vert
    val Hautes = Palette.Canard
    /** Au-delà de la crue biennale calculée. */
    val Crue = Color(0xFF6A2C91)
}

/** Bandeau d'en-tête ondulé : identique en clair et en sombre (identité visuelle). */
object HeaderColors {
    val Start = Palette.Marine
    val End = Palette.Canard
    val list get() = listOf(Start, End)
}

internal val LightColors: ColorScheme = lightColorScheme(
    primary = Palette.Marine,
    onPrimary = Palette.Blanc,
    primaryContainer = Color(0xFFD3E6F4),
    onPrimaryContainer = Color(0xFF02233A),
    secondary = Palette.Canard,
    onSecondary = Palette.Blanc,
    secondaryContainer = Color(0xFFCDEFF7),
    onSecondaryContainer = Color(0xFF00313D),
    tertiary = Color(0xFF5E7D10),
    onTertiary = Palette.Blanc,
    tertiaryContainer = Color(0xFFE3F2B8),
    onTertiaryContainer = Color(0xFF1C2900),
    background = Color(0xFFF6F5F2),
    onBackground = Palette.Encre,
    surface = Palette.Blanc,
    onSurface = Palette.Encre,
    surfaceVariant = Palette.Sable,
    onSurfaceVariant = Color(0xFF45505A),
    surfaceContainerLowest = Palette.Blanc,
    surfaceContainerLow = Color(0xFFFBFAF8),
    surfaceContainer = Palette.Blanc,
    surfaceContainerHigh = Color(0xFFF1EFEB),
    surfaceContainerHighest = Palette.Sable,
    outline = Color(0xFF8A9198),
    outlineVariant = Palette.Sable,
    error = Palette.Erreur,
)

internal val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFF7FCBEA),
    onPrimary = Color(0xFF00344A),
    primaryContainer = Palette.Marine,
    onPrimaryContainer = Color(0xFFD3E6F4),
    secondary = Palette.Turquoise,
    onSecondary = Color(0xFF00382D),
    secondaryContainer = Color(0xFF00566A),
    onSecondaryContainer = Color(0xFFCDEFF7),
    tertiary = Palette.Vert,
    onTertiary = Color(0xFF1C2900),
    tertiaryContainer = Color(0xFF3F5508),
    onTertiaryContainer = Color(0xFFE3F2B8),
    background = Palette.Nuit,
    onBackground = Color(0xFFEDEAF5),
    surface = Palette.Nuit,
    onSurface = Color(0xFFEDEAF5),
    surfaceVariant = Color(0xFF3A3160),
    onSurfaceVariant = Color(0xFFC9C3DB),
    surfaceContainerLowest = Color(0xFF1A1335),
    surfaceContainerLow = Color(0xFF282050),
    surfaceContainer = Color(0xFF2C2454),
    surfaceContainerHigh = Color(0xFF362D60),
    surfaceContainerHighest = Color(0xFF41386B),
    outline = Color(0xFF948DAA),
    outlineVariant = Color(0xFF41386B),
    error = Color(0xFFFFB4AB),
)

/** Couleur de fond et couleur de texte associée (contraste vérifié ≥ 4,5:1). */
data class StateColor(val background: Color, val content: Color)

/**
 * Couleurs des classes saisonnières : gamme brun → vert → bleu, volontairement distincte des
 * couleurs officielles de vigilance (jaune, orange, rouge) pour éviter toute confusion.
 * Toujours accompagnées d'un texte et d'un pictogramme.
 */
object SeasonalColors {
    fun of(c: SeasonalClass): StateColor = when (c) {
        SeasonalClass.EXCEPTIONALLY_LOW -> StateColor(Color(0xFF6D3A0A), Color.White)
        SeasonalClass.VERY_LOW -> StateColor(Color(0xFF9C5A22), Color.White)
        SeasonalClass.LOW -> StateColor(Color(0xFFE2B77A), Color(0xFF2B1A05))
        SeasonalClass.NORMAL -> StateColor(Color(0xFFB9D77A), Color(0xFF1E2A00))
        SeasonalClass.HIGH -> StateColor(Color(0xFF8FD0E6), Color(0xFF00313F))
        SeasonalClass.VERY_HIGH -> StateColor(Color(0xFF1F6FA8), Color.White)
        SeasonalClass.EXCEPTIONALLY_HIGH -> StateColor(Color(0xFF2E2275), Color.White)
    }

    val Unknown = StateColor(Color(0xFFE0E0E0), Color(0xFF303030))
}

/** Couleurs officielles de vigilance crues (vert, jaune, orange, rouge). */
object VigilanceColors {
    fun of(l: VigilanceLevel): StateColor = when (l) {
        VigilanceLevel.GREEN -> StateColor(Color(0xFF2E9E47), Color.White)
        VigilanceLevel.YELLOW -> StateColor(Color(0xFFFFE135), Color(0xFF1B1F24))
        VigilanceLevel.ORANGE -> StateColor(Color(0xFFF28C1B), Color(0xFF1B1F24))
        VigilanceLevel.RED -> StateColor(Color(0xFFD7191C), Color.White)
    }
}

object TrendColors {
    fun of(d: TrendDirection, dark: Boolean): Color = when (d) {
        TrendDirection.RISING_FAST, TrendDirection.RISING -> if (dark) Palette.Turquoise else Palette.Canard
        TrendDirection.STABLE -> if (dark) Color(0xFFC9C3DB) else Color(0xFF45505A)
        TrendDirection.FALLING, TrendDirection.FALLING_FAST -> EtatColors.Basses
    }
}

/** Couleurs des graphiques. */
object ChartColors {
    fun observed(dark: Boolean) = if (dark) Color(0xFF7FCBEA) else Palette.Marine
    fun forecast(dark: Boolean) = if (dark) Palette.Turquoise else Palette.Canard
    fun envelope(dark: Boolean) = forecast(dark).copy(alpha = 0.22f)
    fun grid(dark: Boolean) = if (dark) Color(0x33FFFFFF) else Color(0x22000000)
    fun threshold(dark: Boolean) = if (dark) Color(0xFFF2B8B5) else Color(0xFFB3261E)
}
