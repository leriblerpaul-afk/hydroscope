package fr.hydroscope.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect

/**
 * Animations de l'interface (graphiques qui se dessinent, transitions). Fournies par l'application :
 * désactivées si l'utilisateur les coupe ou si Android a supprimé les animations (accessibilité).
 */
val LocalMotion = staticCompositionLocalOf { false }

/** Le contenu se dévoile de gauche à droite à sa première apparition (graphiques). */
fun Modifier.revealOnAppear(durationMs: Int = 750): Modifier = composed {
    val motion = LocalMotion.current
    val p = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) { if (motion) p.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing)) }
    drawWithContent {
        val v = p.value
        if (v >= 1f) drawContent() else clipRect(right = size.width * v) { this@drawWithContent.drawContent() }
    }
}
