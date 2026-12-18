package fr.hydroscope.app.feature.alerts

import fr.hydroscope.core.model.i18n.tr
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.app.alerts.AlertRule
import fr.hydroscope.app.alerts.AlertWorker
import fr.hydroscope.app.alerts.Notifier
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.charts.RefLine
import fr.hydroscope.core.hydrology.AlertLogic
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.Station
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Libellé court d'une alerte : « Débit ≥ 120 m³/s ». */
internal fun AlertRule.summary(): String =
    "${quantityEnum.label} ${directionEnum.symbol} ${FrenchFormat.valueWithUnit(quantityEnum, threshold)}"

/** Parse « 12,5 » ou « 12.5 » ; null si invalide ou négatif. */
internal fun parseThreshold(s: String): Double? =
    s.filter { it.isDigit() || it == ',' || it == '.' }.replace(',', '.').toDoubleOrNull()?.takeIf { !it.isNaN() }

/**
 * Carte « Alertes » d'une fiche station : seuils personnels sur le débit ou la hauteur, au-dessus
 * (crue) ou au-dessous (étiage). Repères proposés : valeurs de référence calculées et crues
 * historiques Vigicrues, jamais des valeurs inventées.
 */
@Composable
fun AlertSection(station: Station, available: List<Quantity>, suggestions: (Quantity) -> List<RefLine>) {
    if (available.isEmpty()) return
    val container = LocalAppContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = station.id.toString()
    val rulesFlow = remember(id) { container.alerts.observe().map { list -> list.filter { it.stationId == id } } }
    val rules by rulesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeIds by remember { container.premium.activeAlerts }.collectAsStateWithLifecycle(initialValue = null)

    var adding by rememberSaveable { mutableStateOf(false) }
    var quantityName by rememberSaveable { mutableStateOf(available.first().name) }
    val quantity = available.firstOrNull { it.name == quantityName } ?: available.first()
    var directionName by rememberSaveable { mutableStateOf(AlertLogic.Direction.ABOVE.name) }
    val direction = AlertLogic.Direction.valueOf(directionName)
    var value by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }
    var notifAllowed by remember { mutableStateOf(Notifier.allowed(ctx)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifAllowed = Notifier.allowed(ctx) }

    SectionCard(tr("Alertes", "Alerts"), subtitle = tr("Notification quand la mesure franchit votre seuil (contrôle environ toutes les 15 min)", "Notification when the measurement crosses your threshold (checked about every 15 min)")) {
        if (rules.isEmpty() && !adding) {
            Text(tr("Aucune alerte pour cette station.", "No alert for this station."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        rules.forEach { r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (r.enabled) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsNone,
                    contentDescription = null,
                    tint = if (r.active && r.enabled) EtatColors.Critique else MaterialTheme.colorScheme.secondary,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.summary(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        listOfNotNull(
                            r.label.takeIf { it.isNotBlank() },
                            if (r.active && r.enabled) tr("condition remplie actuellement", "condition currently met") else null,
                            if (r.enabled && activeIds?.let { r.id !in it } == true) tr("suspendue (version gratuite)", "suspended (free version)") else null,
                        ).joinToString(" · ").ifEmpty { if (r.directionEnum == AlertLogic.Direction.ABOVE) tr("crue", "flood") else tr("basses eaux", "low water") },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (r.active && r.enabled) EtatColors.Critique else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = r.enabled,
                    onCheckedChange = { on -> scope.launch { if (!on || container.premium.guardAlertEnable()) container.alerts.setEnabled(r.id, on) } },
                )
                IconButton(onClick = { scope.launch { container.alerts.remove(r.id) } }) {
                    Icon(Icons.Outlined.Delete, contentDescription = tr("Supprimer l'alerte ${r.summary()}", "Delete the alert ${r.summary()}"))
                }
            }
        }
        if (!adding) {
            OutlinedButton(onClick = { scope.launch { if (container.premium.guardAlertEnable()) adding = true } }, modifier = Modifier.padding(top = 8.dp)) { Text(tr("Ajouter une alerte", "Add an alert")) }
        } else {
            if (available.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    available.forEach { q ->
                        FilterChip(
                            selected = q == quantity,
                            onClick = { quantityName = q.name },
                            label = { Text("${q.label} (${q.unit.symbol})") },
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                FilterChip(
                    selected = direction == AlertLogic.Direction.ABOVE,
                    onClick = { directionName = AlertLogic.Direction.ABOVE.name },
                    label = { Text(tr("Au-dessus (crue)", "Above (flood)")) },
                )
                FilterChip(
                    selected = direction == AlertLogic.Direction.BELOW,
                    onClick = { directionName = AlertLogic.Direction.BELOW.name },
                    label = { Text(tr("Au-dessous (étiage)", "Below (low flow)")) },
                )
            }
            val marks = suggestions(quantity)
            if (marks.isNotEmpty()) {
                Text(tr("Repères :", "Benchmarks:"), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    marks.sortedBy { it.y }.forEach { m ->
                        SuggestionChip(
                            onClick = {
                                value = FrenchFormat.value(quantity, m.y).filter { it.isDigit() || it == ',' || it == '.' }
                                label = m.label
                            },
                            label = { Text("${m.label} · ${FrenchFormat.valueWithUnit(quantity, m.y)}") },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                label = { Text(tr("Seuil (${quantity.unit.symbol})", "Threshold (${quantity.unit.symbol})")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            OutlinedTextField(
                value = label,
                onValueChange = { label = it.take(40) },
                singleLine = true,
                label = { Text(tr("Nom (facultatif), ex. « route inondée »", "Name (optional), e.g. “flooded road”")) },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            val v = parseThreshold(value)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = v != null,
                    onClick = {
                        val threshold = v ?: return@Button
                        scope.launch {
                            if (!container.premium.guardAlertEnable()) return@launch
                            container.alerts.add(
                                AlertRule(
                                    stationId = id,
                                    stationName = station.riverLabel?.let { "${FrenchFormat.placeName(it)} – ${station.label}" } ?: station.label,
                                    quantity = quantity.name,
                                    direction = direction.name,
                                    threshold = threshold,
                                    label = label.trim(),
                                ),
                            )
                            AlertWorker.runNow(ctx)
                        }
                        if (Build.VERSION.SDK_INT >= 33 && !Notifier.allowed(ctx)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        adding = false
                        value = ""
                        label = ""
                    },
                ) { Text(tr("Enregistrer", "Save")) }
                OutlinedButton(onClick = { adding = false }) { Text(tr("Annuler", "Cancel")) }
            }
        }
        if (rules.any { it.enabled } && !notifAllowed) {
            Text(
                tr("Les notifications d'HydroScope sont désactivées : autorisez-les dans les réglages Android pour recevoir les alertes.", "HydroScope notifications are turned off: allow them in Android settings to receive alerts."),
                style = MaterialTheme.typography.bodySmall,
                color = EtatColors.Basses.readable(),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Text(
            tr("Alerte personnelle calculée sur le téléphone à partir des mesures Hub'Eau : ce n'est pas une vigilance officielle.", "Personal alert calculated on the phone from Hub'Eau measurements: it is not an official warning."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
