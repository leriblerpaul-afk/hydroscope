package fr.hydroscope.app.feature.station

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.unit.dp
import fr.hydroscope.app.util.CsvExport
import fr.hydroscope.app.util.imageColors
import fr.hydroscope.app.util.rememberChartCapture
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Glossary
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.designsystem.KeyValue
import fr.hydroscope.core.designsystem.SeasonalPill
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.TermWithDefinition
import fr.hydroscope.core.designsystem.TrendLabel
import fr.hydroscope.core.hydrology.RefValues
import fr.hydroscope.core.hydrology.SeasonalAssessment
import fr.hydroscope.core.hydrology.SeasonalIndex
import fr.hydroscope.core.model.Quantity
import kotlinx.coroutines.launch

@Composable
internal fun DirectTab(vm: StationViewModel, state: StationUiState, ref: RefValues, onOpenStation: (String) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val premiumAccess = fr.hydroscope.app.ui.LocalAppContainer.current.premium
    val available = listOfNotNull(
        Quantity.DISCHARGE.takeIf { state.discharge?.series?.isNotEmpty() == true },
        Quantity.HEIGHT.takeIf { state.height?.series?.isNotEmpty() == true },
    )
    var quantityName by rememberSaveable { mutableStateOf(Quantity.DISCHARGE.name) }
    val quantity = available.firstOrNull { it.name == quantityName } ?: available.firstOrNull() ?: Quantity.DISCHARGE
    var range by rememberSaveable { mutableStateOf(DirectRange.D3) }
    var shown by rememberSaveable { mutableStateOf(listOf<String>()) }
    val isQ = quantity == Quantity.DISCHARGE
    val fmt = fmtOf(quantity)
    val unit = unitOf(quantity)
    val candidates = (if (isQ) refCandidates(ref) else emptyList()) + state.historicFloodLines(quantity)
    val points = remember(state.discharge, state.height, quantity, range) { state.seriesFor(quantity, range) }
    val capture = rememberChartCapture()
    val colors = imageColors()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (available.size > 1) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                available.forEachIndexed { i, q ->
                    SegmentedButton(selected = q == quantity, onClick = { quantityName = q.name }, shape = SegmentedButtonDefaults.itemShape(i, available.size)) {
                        Text(if (q == Quantity.DISCHARGE) tr("Débit", "Flow") else tr("Hauteur", "Level"))
                    }
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DirectRange.entries.forEach { r -> FilterChip(selected = range == r, onClick = { range = r }, label = { Text(r.label) }) }
        }
        if (state.realtimeLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
        else Spacer(Modifier.height(12.dp))

        if (available.isEmpty() && !state.realtimeLoading) {
            Text(
                state.realtimeError ?: tr("Aucune mesure temps réel publiée sur les 30 derniers jours.", "No real-time measurement published over the last 30 days."),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        RecentChart(
            state = state,
            quantity = quantity,
            points = points,
            modifier = capture.modifier,
            refLines = candidates.filter { it.label in shown },
            forecast = state.forecastSeries(quantity, MaterialTheme.colorScheme.primary),
            height = 280.dp,
        )
        Text(
            tr("Toucher ou glisser un doigt : valeur · deux doigts : zoom", "Tap or drag one finger: value · two fingers: zoom"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        if (candidates.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                candidates.forEach { c ->
                    FilterChip(
                        selected = c.label in shown,
                        onClick = { shown = if (c.label in shown) shown - c.label else shown + c.label },
                        label = { Text(c.label) },
                    )
                }
            }
        } else if (isQ) {
            Text(
                tr("Lignes de référence disponibles après le calcul des statistiques (onglet Statistiques).", "Reference lines available once statistics are calculated (Statistics tab)."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }
        state.realtimeError?.takeIf { available.isNotEmpty() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses.readable(), modifier = Modifier.padding(horizontal = 20.dp))
        }

        if (points.isNotEmpty()) {
            val min = points.minBy { it.value }
            val max = points.maxBy { it.value }
            val last = points.last()
            SectionCard(tr("Sur la période", "Over the period")) {
                KeyValue(tr("Dernière valeur", "Latest value"), "${fmt(last.value)} $unit · ${FrenchDates.dateTime(last.time, state.zone)}")
                KeyValue(tr("Minimum", "Minimum"), "${fmt(min.value)} $unit · ${FrenchDates.dateTime(min.time, state.zone)}")
                KeyValue(tr("Maximum", "Maximum"), "${fmt(max.value)} $unit · ${FrenchDates.dateTime(max.time, state.zone)}")
                KeyValue(tr("Moyenne", "Mean"), "${fmt(points.map { it.value }.average())} $unit")
                KeyValue(tr("Nombre de mesures", "Number of measurements"), "${points.size}")
            }
        }
        TrendCard(state, quantity)
        if (isQ) SeasonalCard(state)
        FloodCard(state, expert = true)
        StationAlerts(state, ref)
        NeighborsCard(state, onOpenStation)
        Text(
            tr("Hub'Eau ne conserve qu'environ 30 jours de temps réel : au-delà, consultez l'onglet Historique (valeurs élaborées).", "Hub'Eau keeps only about 30 days of real-time data: beyond that, see the History tab (processed values)."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = {
                scope.launch {
                    val st = state.station ?: return@launch
                    capture.share(
                        context,
                        colors,
                        title = chartTitle(state),
                        subtitle = tr("${if (isQ) "Débit (m³/s)" else "Hauteur (m)"} · ${range.label} · mesures temps réel brutes", "${if (isQ) "Flow (m³/s)" else "Level (m)"} · ${range.label} · raw real-time measurements"),
                        source = chartSource(state, tr("temps réel brutes, non validées", "raw real-time, not validated")),
                        fileName = "${st.id.code}_${quantity.symbol}_${range.name}.png",
                    )
                }
            },
            enabled = points.isNotEmpty(),
        ) {
            Icon(Icons.Outlined.Image, null)
            Text(tr("  Partager l'image", "  Share image"))
        }
        OutlinedButton(
            onClick = {
                scope.launch {
                    val st = state.station ?: return@launch
                    if (!premiumAccess.guard(fr.hydroscope.core.model.premium.PremiumFeature.CSV_EXPORT, fr.hydroscope.app.premium.LimitPrompt.CSV_EXPORT)) return@launch
                    val f = CsvExport.write(
                        context,
                        "${st.id.code}_${quantity.symbol}_${range.name}.csv",
                        listOf("date_heure_locale", if (isQ) "debit_m3s" else "hauteur_m"),
                        points.asSequence().map { listOf(FrenchDates.dateTime(it.time, state.zone), CsvExport.number(it.value)) },
                    )
                    CsvExport.share(context, f, "${st.label} – ${if (isQ) "débits" else "hauteurs"} ${range.label}")
                }
            },
            enabled = points.isNotEmpty(),
        ) {
            Icon(Icons.Outlined.FileDownload, null)
            Text(tr("  Exporter en CSV", "  Export as CSV"))
            fr.hydroscope.app.feature.premium.PremiumLabel()
        }
        }
        SourcesNote(state)
        Spacer(Modifier.height(16.dp).navigationBarsPadding())
    }
}

@Composable
private fun TrendCard(state: StationUiState, quantity: Quantity) {
    val q = (if (quantity == Quantity.DISCHARGE) state.discharge else state.height) ?: return
    val trend = q.trend ?: return
    val main = trend.main
    SectionCard(tr("Tendance", "Trend"), subtitle = tr("Calculée sur les mesures temps réel brutes", "Calculated on raw real-time measurements")) {
        if (main != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrendLabel(main.direction)
                Spacer(Modifier.width(8.dp))
                Text(
                    "${FrenchFormat.signedValueWithUnit(quantity, main.absolute)}" + (main.relative?.let { " (${FrenchFormat.signedPercent(it)})" } ?: "") +
                        tr(" en ${FrenchDates.duration(main.horizon)}", " in ${FrenchDates.duration(main.horizon)}"),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        trend.changes.values.sortedBy { it.horizon }.forEach { ch ->
            KeyValue(
                tr("Sur ${FrenchDates.duration(ch.horizon)}", "Over ${FrenchDates.duration(ch.horizon)}"),
                FrenchFormat.signedValueWithUnit(quantity, ch.absolute) + (ch.relative?.let { " · ${FrenchFormat.signedPercent(it)}" } ?: "") + " · ${ch.direction.label}",
            )
        }
        Text(
            tr("Bruit de mesure estimé : ${FrenchFormat.valueWithUnit(quantity, trend.noise)} (médiane des écarts successifs sur 24 h).", "Estimated measurement noise: ${FrenchFormat.valueWithUnit(quantity, trend.noise)} (median of successive differences over 24 h)."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SeasonalCard(state: StationUiState) {
    val q = state.discharge ?: return
    val a = q.seasonal
    SectionCard(tr("Situation saisonnière", "Seasonal situation"), subtitle = tr("Indicateur HydroScope, pas une vigilance officielle", "HydroScope indicator, not an official warning")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TermWithDefinition(tr("Percentile saisonnier", "Seasonal percentile"), Glossary.terms.getValue(fr.hydroscope.core.model.i18n.tr("Situation saisonnière", "Seasonal situation")), Modifier.weight(1f))
            SeasonalPill((a as? SeasonalAssessment.Available)?.seasonalClass)
        }
        when (a) {
            is SeasonalAssessment.Available -> {
                val v = FrenchFormat::discharge
                val month = q.latest?.time?.atZone(state.zone)?.monthValue ?: 1
                Text(SeasonalIndex.publicSentence(a, month), style = MaterialTheme.typography.bodyMedium)
                KeyValue(tr("Percentile", "Percentile"), "${FrenchFormat.number(a.percentile, 1)} (${a.seasonalClass.label})")
                KeyValue(tr("Valeur comparée", "Compared value"), "${v(a.currentValue)} m³/s (${a.currentAggregation.label.lowercase()})")
                KeyValue(tr("Médiane saisonnière", "Seasonal median"), "${v(a.median)} m³/s")
                KeyValue(
                    tr("Écart à la médiane", "Difference from median"),
                    FrenchFormat.signedValueWithUnit(Quantity.DISCHARGE, a.deviationFromMedian) + (a.relativeDeviationFromMedian?.let { " (${FrenchFormat.signedPercent(it)})" } ?: ""),
                )
                KeyValue(tr("Quantiles", "Quantiles"), a.quantiles.entries.sortedBy { it.key }.joinToString(" · ") { (p, x) -> "P${(p * 100).toInt()} ${v(x)}" })
                KeyValue(tr("Min – max de la fenêtre", "Window min – max"), "${v(a.min)} – ${v(a.max)} m³/s")
                KeyValue(tr("Valeurs journalières", "Daily values"), "${a.valueCount}")
                KeyValue(tr("Robustesse", "Robustness"), a.robustness.label)
                a.validatedShare?.let { KeyValue(tr("Données validées", "Validated data"), "${FrenchFormat.number(it * 100, 0)} %") }
                Text(SeasonalIndex.methodSummary(a), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is SeasonalAssessment.Unavailable -> Text(
                a.reason.message + if (a.reason == SeasonalAssessment.Unavailable.Reason.INSUFFICIENT_HISTORY) tr(" (${a.yearCount} années exploitables, 10 requises)", " (${a.yearCount} usable years, 10 required)") else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            null -> Text(
                when {
                    state.dailyLoading && state.daily.isEmpty() -> tr("Chargement de l'historique pour situer le débit dans la saison…", "Loading the history to place the flow in the season…")
                    state.daily.isEmpty() -> tr("Pas d'historique de débits journaliers disponible pour cette station.", "No daily flow history available for this station.")
                    else -> tr("Calcul impossible sans mesure récente.", "Calculation impossible without a recent measurement.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
