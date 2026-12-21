package fr.hydroscope.core.designsystem

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardDoubleArrowDown
import androidx.compose.material.icons.filled.KeyboardDoubleArrowUp
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.hydroscope.core.hydrology.SeasonalClass
import fr.hydroscope.core.hydrology.TrendDirection
import fr.hydroscope.core.model.VigilanceLevel

/** Pastille : couleur + pictogramme + texte (jamais la couleur seule). */
@Composable
fun StatePill(text: String, color: StateColor, icon: ImageVector?, modifier: Modifier = Modifier, contentDescription: String? = null) {
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(color.background)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
            .semantics(mergeDescendants = true) { if (contentDescription != null) this.contentDescription = contentDescription },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color.content, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(Spacing.xs))
        }
        Text(text, color = color.content, style = MaterialTheme.typography.labelMedium)
    }
}

fun seasonalIcon(c: SeasonalClass): ImageVector = when (c) {
    SeasonalClass.EXCEPTIONALLY_LOW, SeasonalClass.VERY_LOW -> Icons.Filled.KeyboardDoubleArrowDown
    SeasonalClass.LOW -> Icons.AutoMirrored.Filled.TrendingDown
    SeasonalClass.NORMAL -> Icons.Outlined.WaterDrop
    SeasonalClass.HIGH -> Icons.AutoMirrored.Filled.TrendingUp
    SeasonalClass.VERY_HIGH, SeasonalClass.EXCEPTIONALLY_HIGH -> Icons.Filled.KeyboardDoubleArrowUp
}

@Composable
fun SeasonalPill(c: SeasonalClass?, modifier: Modifier = Modifier, loading: Boolean = false) {
    if (c == null && loading) {
        StatePill(tr("Saison : calcul en cours…", "Season: computing…"), SeasonalColors.Unknown, Icons.Outlined.Info, modifier, tr("Situation saisonnière en cours de calcul", "Seasonal situation being computed"))
    } else if (c == null) {
        StatePill(tr("Saison : non calculée", "Season: not computed"), SeasonalColors.Unknown, Icons.Outlined.Info, modifier, tr("Situation saisonnière non calculée", "Seasonal situation not computed"))
    } else {
        StatePill(c.label, SeasonalColors.of(c), seasonalIcon(c), modifier, tr("Situation saisonnière : {0}", "Seasonal situation: {0}", c.label))
    }
}

fun trendIcon(d: TrendDirection): ImageVector = when (d) {
    TrendDirection.RISING_FAST -> Icons.Filled.KeyboardDoubleArrowUp
    TrendDirection.RISING -> Icons.AutoMirrored.Filled.TrendingUp
    TrendDirection.STABLE -> Icons.AutoMirrored.Filled.TrendingFlat
    TrendDirection.FALLING -> Icons.AutoMirrored.Filled.TrendingDown
    TrendDirection.FALLING_FAST -> Icons.Filled.KeyboardDoubleArrowDown
}

@Composable
fun TrendLabel(d: TrendDirection, modifier: Modifier = Modifier) {
    val color = TrendColors.of(d, LocalDarkTheme.current).readable()
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = tr("Tendance : {0}", "Trend: {0}", d.label) }, verticalAlignment = Alignment.CenterVertically) {
        Icon(trendIcon(d), contentDescription = null, tint = color)
        Spacer(Modifier.width(Spacing.xs))
        Text(d.label, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun VigilancePill(level: VigilanceLevel, modifier: Modifier = Modifier) {
    StatePill(
        tr("Vigilance {0}", "{1} warning", (level.label.lowercase()), level.label),
        VigilanceColors.of(level),
        if (level == VigilanceLevel.GREEN) Icons.Outlined.Info else Icons.Outlined.Warning,
        modifier,
        tr("Vigilance crues officielle : {0}. {1}", "Official flood warning: {0}. {1}", level.label, level.meaning),
    )
}

@Composable
fun HydroCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier.fillMaxWidth(), colors = colors, shape = MaterialTheme.shapes.medium) {
            Column(Modifier.padding(Spacing.lg)) { content() }
        }
    } else {
        Card(modifier = modifier.fillMaxWidth(), colors = colors, shape = MaterialTheme.shapes.medium) {
            Column(Modifier.padding(Spacing.lg)) { content() }
        }
    }
}

/** Section repliable de la fiche station. */
@Composable
fun CollapsibleSection(title: String, modifier: Modifier = Modifier, initiallyExpanded: Boolean = true, content: @Composable () -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Spacing.touchTarget)
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                .semantics { heading(); stateDescription = if (expanded) tr("déplié", "expanded") else tr("replié", "collapsed") },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                WaveLine(MaterialTheme.colorScheme.secondary, Modifier.padding(top = 2.dp))
            }
            Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.lg)) { content() }
        }
    }
}

/** Terme technique : pression → définition accessible. */
@Composable
fun TermWithDefinition(term: String, definition: String, modifier: Modifier = Modifier) {
    var open by rememberSaveable(term) { mutableStateOf(false) }
    Row(
        modifier
            .heightIn(min = Spacing.touchTarget)
            .clickable(role = Role.Button, onClickLabel = tr("Afficher la définition", "Show the definition")) { open = true },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(term, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(Spacing.xs))
        Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false }) { Text(tr("Fermer", "Close")) } },
            title = { Text(term) },
            text = { Text(definition) },
        )
    }
}

@Composable
fun LoadingState(message: String, modifier: Modifier = Modifier) {
    // Cartes fantômes animées plutôt qu'une roue : l'écran prend déjà sa forme pendant le chargement.
    Column(modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.padding(Spacing.xs))
        SkeletonCards(3)
    }
}

@Composable
fun ErrorState(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(Spacing.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.padding(Spacing.xs))
        Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Spacer(Modifier.padding(Spacing.xs))
            Button(onClick = onRetry) { Text(tr("Réessayer", "Retry")) }
        }
    }
}

@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Box(modifier.fillMaxSize().padding(Spacing.xl), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Icon(Icons.Outlined.WaterDrop, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(48.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (action != null) action()
        }
    }
}
