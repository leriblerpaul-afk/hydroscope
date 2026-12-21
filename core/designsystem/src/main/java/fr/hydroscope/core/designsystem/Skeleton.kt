package fr.hydroscope.core.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Reflet lumineux qui glisse sur un bloc de chargement. Sans animation (réglage ou accessibilité),
 * le bloc reste simplement grisé.
 */
fun Modifier.shimmer(): Modifier = composed {
    if (!LocalMotion.current) return@composed this
    val t = rememberInfiniteTransition(label = "reflet")
    val x by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "reflet-x")
    drawWithContent {
        drawContent()
        val w = size.width
        val start = -w * 0.5f + x * w * 2f
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent),
                start = Offset(start, 0f),
                end = Offset(start + w * 0.5f, size.height),
            ),
        )
    }
}

/** Bloc grisé arrondi (ligne de texte ou zone) en attente de contenu. */
@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, height: Dp = 14.dp, widthFraction: Float = 1f) {
    Box(
        modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .shimmer(),
    )
}

/** Carte fantôme : titre et deux lignes, à la place d'une carte encore en chargement. */
@Composable
fun SkeletonCard(modifier: Modifier = Modifier) {
    HydroCard(modifier) {
        SkeletonBlock(height = 18.dp, widthFraction = 0.55f)
        Spacer(Modifier.height(Spacing.sm))
        SkeletonBlock(widthFraction = 0.9f)
        Spacer(Modifier.height(Spacing.xs))
        SkeletonBlock(widthFraction = 0.7f)
    }
}

/** Plusieurs cartes fantômes empilées. */
@Composable
fun SkeletonCards(count: Int = 3, modifier: Modifier = Modifier) {
    Column(modifier) {
        repeat(count) { SkeletonCard(Modifier.padding(vertical = 6.dp)) }
    }
}
