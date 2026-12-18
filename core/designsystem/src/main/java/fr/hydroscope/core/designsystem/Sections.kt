package fr.hydroscope.core.designsystem

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.hydroscope.core.hydrology.FlowState

/** Carte de section à la manière de Débits Doubs-Loue : titre marine + liseré ondulé canard. */
@Composable
fun SectionCard(
    title: String?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                WaveLine(MaterialTheme.colorScheme.secondary, Modifier.padding(top = 2.dp, bottom = 8.dp))
            }
            content()
        }
    }
}

@Composable
fun KeyValue(key: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Color.Unspecified) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Text(key, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor.readable(),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.3f),
        )
    }
}

/** Ligne de tableau : première colonne large, autres alignées à droite. */
@Composable
fun TableRow(cells: List<String>, header: Boolean = false, weights: List<Float>? = null, highlight: Boolean = false) {
    val style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium
    val color = when {
        header -> MaterialTheme.colorScheme.onSurfaceVariant
        highlight -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cells.forEachIndexed { i, c ->
            Text(
                c,
                style = if (i > 0 && !header) style.copy(fontWeight = FontWeight.SemiBold) else style,
                color = color,
                textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                modifier = Modifier.weight(weights?.getOrNull(i) ?: if (i == 0) 1.4f else 1f),
            )
        }
    }
}

fun FlowState.color(): Color = when (this) {
    FlowState.BELOW_QMNA5 -> EtatColors.Critique
    FlowState.LOW -> EtatColors.Basses
    FlowState.NORMAL -> EtatColors.Normal
    FlowState.HIGH -> EtatColors.Hautes
    FlowState.FLOOD -> EtatColors.Crue
}

/** Pastille d'état hydrologique calculé (repère statistique, pas une vigilance officielle). */
@Composable
fun FlowStatePill(state: FlowState, modifier: Modifier = Modifier, background: Color? = null) {
    val c = state.color()
    Row(
        modifier
            .background(background ?: c.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = tr("État calculé : ${state.label}", "Computed state: ${state.label}") },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(c, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(state.label, style = MaterialTheme.typography.labelMedium, color = if (background != null) Palette.Encre else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun FlowStateDot(state: FlowState?, size: Dp = 10.dp) {
    Box(Modifier.size(size).background(state?.color() ?: Color.Transparent, CircleShape))
}
