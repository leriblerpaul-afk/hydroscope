package fr.hydroscope.app.feature.station

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.North
import androidx.compose.material.icons.outlined.South
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.designsystem.SectionCard

/**
 * Stations voisines sur le même cours d'eau, en amont et en aval, avec leur dernière mesure publiée.
 * Rien n'est affiché si la station n'a pas de voisine connue du référentiel.
 */
@Composable
internal fun NeighborsCard(state: StationUiState, onOpenStation: (String) -> Unit) {
    val n = state.neighbors
    if (n.isEmpty) return
    val river = state.station?.riverLabel?.let { FrenchFormat.placeName(it) }
    SectionCard(
        title = tr("Sur le même cours d'eau", "On the same river"),
        subtitle = river?.let { tr("Stations voisines sur $it, de l'amont vers l'aval", "Nearby stations on $it, from upstream to downstream") } ?: tr("Stations voisines, de l'amont vers l'aval", "Nearby stations, from upstream to downstream"),
    ) {
        if (n.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 6.dp))
        val rows = n.upstream + n.downstream
        val firstDownstream = n.upstream.size
        rows.forEachIndexed { i, row ->
            if (i == firstDownstream) {
                // Repère de la station affichée, entre l'amont et l'aval.
                Text(
                    tr("● Cette station", "● This station"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            } else if (i > 0) {
                HorizontalDivider()
            }
            NeighborLine(state, row, onOpenStation)
        }
        if (n.downstream.isEmpty()) {
            Text(
                tr("● Cette station (la plus en aval connue)", "● This station (furthest downstream known)"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 6.dp),
            )
        }
        n.error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
        }
        Text(
            tr("Ordre amont → aval selon le code officiel des stations ; distances à vol d'oiseau. Mesures temps réel brutes (Hub'Eau).", "Upstream → downstream order based on the official station code; straight-line distances. Raw real-time measurements (Hub'Eau)."),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun NeighborLine(state: StationUiState, row: NeighborRow, onOpenStation: (String) -> Unit) {
    val latest = row.latest
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = tr("Ouvrir la station", "Open the station")) { onOpenStation(row.station.id.toString()) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (row.upstream) Icons.Outlined.North else Icons.Outlined.South,
            contentDescription = if (row.upstream) tr("En amont", "Upstream") else tr("En aval", "Downstream"),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(row.station.label, style = MaterialTheme.typography.bodyLarge)
            val where = listOfNotNull(
                if (row.upstream) tr("En amont", "Upstream") else tr("En aval", "Downstream"),
                row.distanceKm?.let { tr("à ${FrenchFormat.number(it, if (it < 10) 1 else 0)} km", "${FrenchFormat.number(it, if (it < 10) 1 else 0)} km away") },
            ).joinToString(" ")
            Text(where, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val measure = when {
                latest != null -> buildString {
                    append(FrenchFormat.valueWithUnit(latest.quantity, latest.value))
                    row.change24h?.let { append(tr(" · ${FrenchFormat.signedPercent(it)} en 24 h", " · ${FrenchFormat.signedPercent(it)} in 24 h")) }
                    append(" · ${FrenchDates.relative(latest.time, state.now, state.zone)}")
                }
                state.neighbors.loading -> tr("Recherche de la dernière mesure…", "Looking for the latest measurement…")
                else -> tr("Aucune mesure sur les dernières 24 h", "No measurement in the last 24 h")
            }
            Text(measure, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
}
