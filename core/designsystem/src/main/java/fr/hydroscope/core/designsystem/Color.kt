package fr.hydroscope.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import fr.hydroscope.core.hydrology.SeasonalClass
import fr.hydroscope.core.hydrology.TrendDirection
import fr.hydroscope.core.model.VigilanceLevel

/**
 * Palette PROVISOIRE reprise de Débits Doubs-Loue v3.1.1 (elle-même issue de la charte du
 * Syndicat Mixte Doubs Loue). À remplacer par la charte définitive d'HydroScope : toutes les
 * couleurs de l'application passent par ce fichier.
 */
object Palette {
    val Marine = Color(0xFF084873)
    val Canard = Color(0xFF009BBD)
    val Vert = Color(0xFF95C11F)
    val Turquoise = Color(0xFF11E9BF)
    val Nuit = Color(0xFF211841)
    val Sable = Color(0xFFE5E3DF)
    val Blanc = Color(0xFFFFFFFF)
    val Encre = Color(0xFF1B1F24)
    val Erreur = Color(0xFFB3261E)
}

internal val LightColors: ColorScheme = lightColorScheme(
    primary = Palette.Marine,
    onPrimary = Palette.Blanc,
    primaryContainer = Color(0xFFD3E6F4),
    onPrimaryContainer = Palette.Marine,
    secondary = Palette.Canard,
    onSecondary = Palette.Blanc,
    secondaryContainer = Color(0xFFCDEFF7),
    onSecondaryContainer = Color(0xFF003845),
    tertiary = Color(0xFF5B7A12),
    onTertiary = Palette.Blanc,
    tertiaryContainer = Color(0xFFE3F1C2),
    onTertiaryContainer = Color(0xFF2B3A06),
    background = Color(0xFFF6F5F2),
    onBackground = Palette.Encre,
    surface = Palette.Blanc,
    onSurface = Palette.Encre,
    surfaceVariant = Palette.Sable,
    onSurfaceVariant = Color(0xFF45484C),
    outline = Color(0xFF8A8D91),
    error = Palette.Erreur,
    onError = Palette.Blanc,
)

internal val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFF8CC8EE),
    onPrimary = Color(0xFF00344F),
    primaryContainer = Palette.Marine,
    onPrimaryContainer = Color(0xFFD3E6F4),
    secondary = Palette.Turquoise,
    onSecondary = Color(0xFF00382E),
    secondaryContainer = Color(0xFF00505F),
    onSecondaryContainer = Color(0xFFCDEFF7),
    tertiary = Palette.Vert,
    onTertiary = Color(0xFF1E2A00),
    background = Palette.Nuit,
    onBackground = Color(0xFFE8E6F0),
    surface = Color(0xFF2A2150),
    onSurface = Color(0xFFE8E6F0),
    surfaceVariant = Color(0xFF3A3163),
    onSurfaceVariant = Color(0xFFCAC4DA),
    outline = Color(0xFF948DAA),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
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
        TrendDirection.RISING_FAST, TrendDirection.RISING -> if (dark) Color(0xFF8CC8EE) else Palette.Marine
        TrendDirection.STABLE -> if (dark) Color(0xFFCAC4DA) else Color(0xFF45484C)
        TrendDirection.FALLING, TrendDirection.FALLING_FAST -> if (dark) Color(0xFFE2B77A) else Color(0xFF8A4B12)
    }
}

/** Couleurs des graphiques. */
object ChartColors {
    fun observed(dark: Boolean) = if (dark) Color(0xFF8CC8EE) else Palette.Marine
    fun forecast(dark: Boolean) = if (dark) Palette.Turquoise else Palette.Canard
    fun envelope(dark: Boolean) = forecast(dark).copy(alpha = 0.22f)
    fun grid(dark: Boolean) = if (dark) Color(0x33FFFFFF) else Color(0x22000000)
    fun threshold(dark: Boolean) = if (dark) Color(0xFFF2B8B5) else Color(0xFFB3261E)
}
