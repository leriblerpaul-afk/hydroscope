package fr.hydroscope.app.feature.map

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Satellite
import androidx.compose.material.icons.outlined.Water
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Panneau « Fond de carte et calques » : trois grands boutons pour le fond (un toucher suffit,
 * le choix est mémorisé), puis les calques posés par-dessus.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapLayersSheet(
    base: BaseLayer,
    onBase: (BaseLayer) -> Unit,
    vigilance: Boolean,
    onVigilance: (Boolean) -> Unit,
    rivers: Boolean,
    onRivers: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(tr("Fond de carte", "Base map"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BaseLayer.entries.forEach { b ->
                    BaseTile(b, selected = b == base, modifier = Modifier.weight(1f)) { onBase(b) }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Par-dessus", style = MaterialTheme.typography.titleMedium)
            OverlayRow(Icons.Outlined.Warning, tr("Vigilance crues", "Flood warning"), tr("Couleurs officielles Vigicrues des tronçons surveillés", "Official Vigicrues colours of monitored sections"), vigilance, onVigilance)
            OverlayRow(Icons.Outlined.Water, tr("Cours d'eau", "Rivers"), tr("Rivières et ruisseaux de l'IGN, plus visibles", "IGN rivers and streams, more visible"), rivers, onRivers)
        }
    }
}

private fun BaseLayer.icon(): ImageVector = when (this) {
    BaseLayer.GRIS, BaseLayer.PLAN -> Icons.Outlined.Map
    BaseLayer.PHOTO -> Icons.Outlined.Satellite
}

private fun BaseLayer.hint(): String = when (this) {
    BaseLayer.GRIS -> tr("Discret, met les stations en valeur", "Subtle, highlights the stations")
    BaseLayer.PLAN -> tr("Plan IGN en couleurs", "IGN map in colour")
    BaseLayer.PHOTO -> tr("Vue aérienne", "Aerial view")
}

@Composable
private fun BaseTile(b: BaseLayer, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = if (selected) scheme.primaryContainer else scheme.surfaceVariant,
        border = if (selected) BorderStroke(2.dp, scheme.primary) else null,
    ) {
        Column(Modifier.padding(vertical = 14.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                b.icon(), contentDescription = null, modifier = Modifier.size(30.dp),
                tint = when {
                    b == BaseLayer.GRIS -> Color(0xFF8A8F94)
                    selected -> scheme.primary
                    else -> scheme.onSurfaceVariant
                },
            )
            Spacer(Modifier.height(6.dp))
            Text(b.label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            Text(b.hint(), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun OverlayRow(icon: ImageVector, title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
