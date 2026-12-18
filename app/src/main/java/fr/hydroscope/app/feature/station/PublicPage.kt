package fr.hydroscope.app.feature.station

import fr.hydroscope.core.model.i18n.tr
import fr.hydroscope.app.feature.restrictions.RestrictionsCard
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
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import fr.hydroscope.app.util.imageColors
import fr.hydroscope.app.util.rememberChartCapture
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Freshness
import fr.hydroscope.core.data.StationStats
import fr.hydroscope.core.designsystem.FlowStatePill
import fr.hydroscope.core.designsystem.KeyValue
import fr.hydroscope.core.designsystem.SeasonalPill
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.TrendLabel
import fr.hydroscope.core.designsystem.charts.BarChart
import fr.hydroscope.core.hydrology.FlowState
import fr.hydroscope.core.hydrology.RefValues
import fr.hydroscope.core.hydrology.SeasonalAssessment
import fr.hydroscope.core.hydrology.SeasonalIndex
import fr.hydroscope.core.hydrology.TrendEngine
import fr.hydroscope.core.model.Quantity
import kotlinx.coroutines.launch
import java.time.LocalDate

internal val MONTH_INITIALS = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")

/** Fiche station simplifiée (mode grand public) : l'essentiel, en phrases, avec des graphiques lisibles. */
@Composable
internal fun PublicStationPage(
    vm: StationViewModel,
    state: StationUiState,
    stats: StatsState,
    ref: RefValues,
    flowState: FlowState?,
    onOpenStation: (String) -> Unit = {},
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        NowCard(state, stats, flowState)
        EvolutionCard(state, ref)
        YearCard(state, stats)
        FloodCard(state, expert = false)
        StationAlerts(state, ref)
        NeighborsCard(state, onOpenStation)
        RestrictionsCard(state.station?.location?.latitude, state.station?.location?.longitude)
        PlaceCard(state)
        Disclaimer()
        SourcesNote(state)
        Spacer(Modifier.height(16.dp).navigationBarsPadding())
    }
}

@Composable
private fun NowCard(state: StationUiState, stats: StatsState, flowState: FlowState?) {
    val main = state.discharge?.takeIf { it.latest != null } ?: state.height?.takeIf { it.latest != null }
    SectionCard(tr("En ce moment", "Right now")) {
        val latest = main?.latest
        if (main == null || latest == null) {
            Text(
                when {
                    state.realtimeLoading -> tr("Recherche des mesures récentes…", "Looking for recent measurements…")
                    state.realtimeError != null -> tr("Mesures récentes indisponibles pour le moment.", "Recent measurements unavailable for now.")
                    else -> tr("Aucune mesure récente n'est disponible pour cette station sur les 30 derniers jours.", "No recent measurement is available for this station over the last 30 days.")
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            if (state.realtimeLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            return@SectionCard
        }
        val f = main.freshness
        if (f == Freshness.OLD || f == Freshness.VERY_OLD) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(6.dp))
                Text(
                    tr("${f.label} : dernière mesure ${FrenchDates.relative(latest.time, state.now, state.zone)}. Elle ne reflète peut-être plus la situation.", "${f.label}: latest measurement ${FrenchDates.relative(latest.time, state.now, state.zone)}. It may no longer reflect the situation."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        val trend = main.trend
        val mainChange = trend?.main
        if (trend != null && mainChange != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrendLabel(mainChange.direction)
                Spacer(Modifier.width(8.dp))
                val rel = mainChange.relative?.let { " (${FrenchFormat.signedPercent(it)})" } ?: ""
                Text(
                    tr("${FrenchFormat.signedValueWithUnit(main.quantity, mainChange.absolute)}$rel en ${FrenchDates.duration(mainChange.horizon)}", "${FrenchFormat.signedValueWithUnit(main.quantity, mainChange.absolute)}$rel in ${FrenchDates.duration(mainChange.horizon)}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TrendEngine.publicSentences(trend, state.now, state.zone).forEach {
                Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
            }
        } else {
            Text(tr("Pas assez de mesures récentes pour dire si le niveau monte ou baisse.", "Not enough recent measurements to tell whether the level is rising or falling."), style = MaterialTheme.typography.bodyMedium)
        }

        if (state.discharge?.latest != null) {
            Spacer(Modifier.height(12.dp))
            val a = state.discharge.seasonal
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Pour la saison", "For the season"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                SeasonalPill((a as? SeasonalAssessment.Available)?.seasonalClass)
            }
            when (a) {
                is SeasonalAssessment.Available -> {
                    val month = latest.time.atZone(state.zone).monthValue
                    Text(SeasonalIndex.publicSentence(a, month), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        tr("Comparaison avec ${a.yearCount} années de mesures (${a.referenceFirstYear}–${a.referenceLastYear}).", "Compared with ${a.yearCount} years of measurements (${a.referenceFirstYear}–${a.referenceLastYear})."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is SeasonalAssessment.Unavailable -> Text(a.reason.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                null -> Text(
                    if (state.dailyLoading) tr("Chargement de l'historique pour situer le débit dans la saison…", "Loading the history to place the flow in the season…") else tr("Pas d'historique de débits pour comparer avec les autres années.", "No flow history to compare with other years."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (flowState != null) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Repère hydrologique", "Hydrological benchmark"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    FlowStatePill(flowState)
                }
                Text(flowState.description, style = MaterialTheme.typography.bodyMedium)
                val period = (stats.stats as? StationStats.Discharge)?.stats?.period
                Text(
                    tr("Calculé par HydroScope", "Calculated by HydroScope") + (period?.let { tr(" sur ${it.label}", " over ${it.label}") } ?: "") + tr(". Ce n'est pas une vigilance officielle.", ". This is not an official warning."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EvolutionCard(state: StationUiState, ref: RefValues) {
    val available = listOfNotNull(
        Quantity.DISCHARGE.takeIf { state.discharge?.series?.isNotEmpty() == true },
        Quantity.HEIGHT.takeIf { state.height?.series?.isNotEmpty() == true },
    )
    if (available.isEmpty()) return
    var quantityName by rememberSaveable { mutableStateOf(available.first().name) }
    val quantity = available.firstOrNull { it.name == quantityName } ?: available.first()
    var range by rememberSaveable { mutableStateOf(DirectRange.D3) }
    val candidates = if (quantity == Quantity.DISCHARGE) refCandidates(ref).filter { it.label == tr("Module", "Mean annual flow") || it.label == tr("Crue 2 ans", "2-year flood") } else emptyList()
    var shown by rememberSaveable { mutableStateOf(listOf(tr("Module", "Mean annual flow"))) }
    val points = remember(state.discharge, state.height, quantity, range) { state.seriesFor(quantity, range) }
    val forecastColor = MaterialTheme.colorScheme.primary
    val capture = rememberChartCapture()
    val colors = imageColors()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    SectionCard(tr("Évolution", "Trend"), subtitle = tr("${quantity.label} en ${unitOf(quantity)}, heure locale de la station", "${quantity.label} in ${unitOf(quantity)}, station local time")) {
        if (available.size > 1) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                available.forEachIndexed { i, q ->
                    SegmentedButton(
                        selected = q == quantity,
                        onClick = { quantityName = q.name },
                        shape = SegmentedButtonDefaults.itemShape(i, available.size),
                    ) { Text(q.label) }
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DirectRange.entries.forEach { r -> FilterChip(selected = r == range, onClick = { range = r }, label = { Text(r.label) }) }
        }
        Spacer(Modifier.height(6.dp))
        RecentChart(
            state = state,
            quantity = quantity,
            points = points,
            modifier = capture.modifier,
            refLines = candidates.filter { it.label in shown },
            forecast = state.forecastSeries(quantity, forecastColor),
            height = 240.dp,
            highlightLast = true,
        )
        Text(
            tr("Touchez ou glissez le doigt pour lire une valeur · deux doigts pour zoomer", "Tap or drag your finger to read a value · two fingers to zoom"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
        if (candidates.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                candidates.forEach { c ->
                    FilterChip(
                        selected = c.label in shown,
                        onClick = { shown = if (c.label in shown) shown - c.label else shown + c.label },
                        label = { Text(if (c.label == tr("Module", "Mean annual flow")) tr("Débit moyen", "Mean flow") else c.label) },
                    )
                }
            }
        }
        TextButton(
            onClick = {
                scope.launch {
                    capture.share(
                        context,
                        colors,
                        title = chartTitle(state),
                        subtitle = tr("${quantity.label} (${unitOf(quantity)}) · ${range.label} · mesures temps réel brutes", "${quantity.label} (${unitOf(quantity)}) · ${range.label} · raw real-time measurements"),
                        source = chartSource(state, tr("temps réel brutes, non validées", "raw real-time, not validated")),
                        fileName = "${state.station?.id?.code}_${quantity.symbol}_${range.name}.png",
                    )
                }
            },
            enabled = points.isNotEmpty(),
        ) {
            Icon(Icons.Outlined.Share, contentDescription = null)
            Text(tr("  Partager le graphique", "  Share the chart"))
        }
    }
    PeriodTiles(points, quantity, state)
}

@Composable
private fun YearCard(state: StationUiState, stats: StatsState) {
    val d = (stats.stats as? StationStats.Discharge)?.stats
    if (d == null) {
        if (stats.loading != null && state.discharge?.latest != null) {
            SectionCard(tr("Le débit au fil de l'année", "Flow through the year")) {
                Text(tr("Calcul des moyennes à partir de toute la chronique…", "Calculating the means from the whole record…"), style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
        return
    }
    if (d.monthlyMeans.all { it == null }) return
    val month = LocalDate.now(state.zone).monthValue
    SectionCard(tr("Le débit au fil de l'année", "Flow through the year"), subtitle = tr("Moyennes mensuelles ${d.period.label} · mois en cours en couleur", "Monthly means ${d.period.label} · current month in colour")) {
        BarChart(
            values = d.monthlyMeans,
            labels = MONTH_INITIALS,
            valueFormatter = { FrenchFormat.discharge(it) },
            highlight = month - 1,
            description = tr("Débits mensuels moyens", "Mean monthly flows"),
        )
        d.monthlyMeans[month - 1]?.let { m ->
            Text(
                tr("En ${FrenchDates.monthName(month)}, la rivière débite en moyenne ${FrenchFormat.discharge(m)} m³/s.", "In ${FrenchDates.monthName(month)}, the river flows at ${FrenchFormat.discharge(m)} m³/s on average."),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        state.discharge?.latest?.let { q ->
            Text(
                tr("Aujourd'hui : ${FrenchFormat.discharge(q.value)} m³/s.", "Today: ${FrenchFormat.discharge(q.value)} m³/s."),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            )
        }
        d.module?.let { KeyValue(tr("Débit moyen sur l'année (module)", "Mean flow over the year (mean annual flow)"), "${FrenchFormat.discharge(it)} m³/s") }
    }
}

@Composable
private fun PlaceCard(state: StationUiState) {
    val s = state.station ?: return
    val context = LocalContext.current
    SectionCard(tr("La station", "The station")) {
        SectionKeyValues(
            listOf(
                tr("Cours d'eau", "River") to s.riverLabel?.let { FrenchFormat.placeName(it) },
                tr("Commune", "Town") to s.communeLabel?.let { FrenchFormat.placeName(it) },
                tr("Département", "Département") to s.departmentLabel?.let { d -> FrenchFormat.placeName(d) + (s.departmentCode?.let { " ($it)" } ?: "") },
                tr("Bassin versant", "Catchment area") to state.site?.catchmentAreaKm2?.let { FrenchFormat.areaKm2(it) },
                tr("Code de la station", "Station code") to s.id.code,
            ),
        )
        if (s.active == false) {
            Text(
                tr("Station fermée", "Station closed") + (s.closedOn?.let { tr(" depuis le ${FrenchDates.day(it)}", " since ${FrenchDates.day(it)}") } ?: "") + tr(" : seules des données historiques peuvent être disponibles.", ": only historical data may be available."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (s.location != null) {
            OutlinedButton(onClick = { openInMaps(context, state) }, modifier = Modifier.padding(top = 8.dp)) {
                Icon(Icons.Outlined.Map, null)
                Text(tr("  Ouvrir dans Maps", "  Open in Maps"))
            }
        }
    }
}
