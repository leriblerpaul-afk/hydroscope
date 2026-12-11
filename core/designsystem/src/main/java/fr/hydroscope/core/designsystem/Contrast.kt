package fr.hydroscope.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Lisibilité en mode clair ET sombre.
 *
 * Beaucoup de couleurs de la charte (violet « crue », bleu marine, jaune « modérément bas »,
 * orange « basses eaux »…) sont choisies pour un fond blanc : sur le fond nuit du mode sombre,
 * elles deviennent illisibles (et l'inverse pour le jaune sur fond blanc). Ces fonctions gardent
 * la teinte mais l'éclaircissent ou l'assombrissent juste assez pour atteindre le contraste
 * minimal recommandé (WCAG : 4,5:1 pour un texte, 3:1 pour un trait de graphique).
 */
fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return if (la > lb) la / lb else lb / la
}

/** [this] éclairci (fond sombre) ou assombri (fond clair) jusqu'au contraste [min] sur [background]. */
fun Color.readableOn(background: Color, min: Float = 4.5f): Color {
    if (this == Color.Unspecified) return this
    val opaque = copy(alpha = 1f)
    if (contrastRatio(opaque, background) >= min) return this
    val target = if (background.luminance() < 0.4f) Color.White else Color.Black
    var f = 0.1f
    while (f < 1f) {
        val c = lerp(opaque, target, f)
        if (contrastRatio(c, background) >= min) return c.copy(alpha = alpha)
        f += 0.1f
    }
    return target.copy(alpha = alpha)
}

/**
 * Fond de référence pour le calcul : en sombre, le plus clair des fonds de cartes (pire cas pour
 * un texte éclairci) ; en clair, le blanc des cartes.
 */
@Composable
@ReadOnlyComposable
fun readableBackground(): Color = MaterialTheme.colorScheme.surfaceContainerHigh

/** Version lisible d'une couleur de texte sur les fonds de l'application (thème courant). */
@Composable
@ReadOnlyComposable
fun Color.readable(min: Float = 4.5f): Color = readableOn(readableBackground(), min)
