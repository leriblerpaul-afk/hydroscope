package fr.hydroscope.app.feature.station

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.ui.ScreenScaffold
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Freshness
import fr.hydroscope.core.common.Glossary
import fr.hydroscope.core.data.QuantitySituation
import fr.hydroscope.core.designsystem.ChartBand
import fr.hydroscope.core.designsystem.ChartColors
import fr.hydroscope.core.designsystem.ChartPoint
import fr.hydroscope.core.designsystem.ChartSeries
import fr.hydroscope.core.designsystem.ChartThreshold
import fr.hydroscope.core.designsystem.CollapsibleSection
import fr.hydroscope.core.designsystem.ErrorState
import fr.hydroscope.core.designsystem.HydroCard
import fr.hydroscope.core.designsystem.HydroLineChart
import fr.hydroscope.core.designsystem.LoadingState
import fr.hydroscope.core.designsystem.LocalDarkTheme
import fr.hydroscope.core.designsystem.SeasonalPill
import fr.hydroscope.core.designsystem.Spacing
import fr.hydroscope.core.designsystem.TermWithDefinition
import fr.hydroscope.core.designsystem.TrendLabel
import fr.hydroscope.core.hydrology.SeasonalAssessment
import fr.hydroscope.core.hydrology.SeasonalIndex
import fr.hydroscope.core.hydrology.SeriesTools
import fr.hydroscope.core.hydrology.TrendEngine
import fr.hydroscope.core.model.DataSources
import fr.hydroscope.core.model.Forecast
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.ReadingMode
import fr.hydroscope.core.model.StationId
import fr.hydroscope.core.model.TimePoint
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Period(val label: String, val duration: Duration) {
    H6("6 h", Duration.ofHours(6)),
    H12("12 h", Duration.ofHours(12)),
    H24("24 h", Duration.ofHours(24)),
    H48("48 h", Duration.ofHours(48)),
    D7("7 j", Duration.ofDays(7)),
    D14("14 j", Duration.ofDays(14)),
    D30("30 j", Duration.ofDays(30)),
}

private enum class HistoryPeriod(val label: String, val years: Long?) {
    Y1("1 an", 1), Y5("5 ans", 5), Y10("10 ans", 10), ALL("Toute la chronique", null)
}

@Composable
fun StationScreen(stationId: String, readingMode: ReadingMode, onToggleReadingMode: () -> Unit, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val id = remember(stationId) { StationId.parse(stationId) }
    if (id == null) {
        ScreenScaffold(title = "Station", onBack = onBack) { p ->
            ErrorState("Identifiant de station invalide.", Modifier.padding(p))
        }
        return
    }
    val vm: StationViewModel = viewModel(key = stationId) { StationViewModel(container, id) }
    val state by vm.state.collectAsStateWithLifecycle()
    val favorite by vm.isFavorite.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val expert = readingMode == ReadingMode.EXPERT
    val station = state.station

    ScreenScaffold(
        title = station?.riverLabel ?: station?.label ?: "Station",
        subtitle = station?.label,
        onBack = onBack,
        actions = {
            IconButton(onClick = onToggleReadingMode) {
                Icon(
                    if (expert) Icons.Outlined.Science else Icons.Outlined.School,
                    contentDescription = if (expert) "Mode expert actif, passer en mode grand public" else "Mode grand public actif, passer en mode expert",
                )
            }
            IconButton(onClick = vm::toggleFavorite, enabled = station != null) {
                Icon(
                    if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                )
            }
            IconButton(onClick = { shareStation(context, state) }, enabled = station != null) {
                Icon(Icons.Outlined.Share, contentDescription = "Partager")
            }
        },
    ) { padding ->
        when {
            state.notFound -> ErrorState("Cette station est introuvable dans le référentiel.", Modifier.padding(padding))
            station == null -> LoadingState("Chargement de la station…", Modifier.padding(padding))
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item { HeaderCard(state, onRefresh = vm::refresh, onOpenMap = { openMap(context, state) }) }
                item { CurrentSituationCard(state, expert) }
                item { RecentChartSection(state) }
                item { HistorySection(state, expert) }
                item { FloodSection(state, expert) }
                item { TechnicalSection(state, expert) }
                item { Disclaimer() }
            }
        }
    }
}

@Composable
private fun HeaderCard(state: StationUiState, onRefresh: () -> Unit, onOpenMap: () -> Unit) {
    val s = state.station ?: return
    HydroCard {
        val place = listOfNotNull(
            s.communeLabel?.let { FrenchFormat.placeName(it) },
            s.departmentLabel?.let { FrenchFormat.placeName(it) }?.let { d -> s.departmentCode?.let { "$d ($it)" } ?: d },
        ).joinToString(", ")
        Text(s.label, style = MaterialTheme.typography.titleLarge)
        if (place.isNotBlank()) Text(place, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (s.active == false) {
            Text(
                "Station fermée" + (s.closedOn?.let { " depuis le ${FrenchDates.day(it)}" } ?: "") + " : seules des données historiques peuvent être disponibles.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        val sync = state.lastRealtimeSync
        Text(
            when {
                state.realtimeLoading -> "Actualisation en cours…"
                sync != null -> "Données récupérées ${FrenchDates.relative(sync, state.now, state.zone)}"
                else -> "Aucune donnée récupérée pour l'instant"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.realtimeError?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onRefresh, enabled = !state.refreshing) {
                Icon(Icons.Outlined.Refresh, contentDescription = null)
                Spacer(Modifier.width(Spacing.xs))
                Text("Actualiser")
            }
            if (s.location != null) {
                TextButton(onClick = onOpenMap) {
                    Icon(Icons.Outlined.Place, contentDescription = null)
                    Spacer(Modifier.width(Spacing.xs))
                    Text("Localiser")
                }
            }
        }
    }
}

@Composable
private fun CurrentSituationCard(state: StationUiState, expert: Boolean) {
    val main = state.discharge?.takeIf { it.latest != null } ?: state.height
    HydroCard {
        Text("Situation actuelle", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(Spacing.sm))
        if (main?.latest == null) {
            Text(
                when {
                    state.realtimeLoading -> "Recherche des mesures récentes…"
                    state.realtimeError != null -> "Mesures récentes indisponibles pour le moment."
                    else -> "Aucune mesure récente n'est disponible pour cette station sur les 30 derniers jours."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (state.realtimeLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.sm))
            return@HydroCard
        }
        QuantityBlock(main, state, expert, primary = true)
        val secondary = if (main.quantity == Quantity.DISCHARGE) state.height else null
        if (secondary?.latest != null) {
            HorizontalDivider(Modifier.padding(vertical = Spacing.md))
            QuantityBlock(secondary, state, expert, primary = false)
        }
        if (state.discharge != null) {
            HorizontalDivider(Modifier.padding(vertical = Spacing.md))
            SeasonalBlock(state, expert)
        }
    }
}

@Composable
private fun QuantityBlock(q: QuantitySituation, state: StationUiState, expert: Boolean, primary: Boolean) {
    val latest = q.latest ?: return
    val freshness = q.freshness
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            FrenchFormat.valueWithUnit(q.quantity, latest.value),
            style = if (primary) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { contentDescription = "${q.quantity.label} : ${FrenchFormat.valueWithUnit(q.quantity, latest.value)}" },
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(q.quantity.label.lowercase(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
    }
    val time = "Dernière mesure : ${FrenchDates.relative(latest.time, state.now, state.zone)}"
    if (freshness == Freshness.OLD || freshness == Freshness.VERY_OLD) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(Spacing.xs))
            Text(
                "${freshness.label}. $time. Cette valeur ne reflète peut-être plus la situation actuelle.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    } else {
        Text(time, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val trend = q.trend
    val mainChange = trend?.main
    if (trend != null && mainChange != null) {
        Spacer(Modifier.height(Spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TrendLabel(mainChange.direction)
            Spacer(Modifier.width(Spacing.sm))
            val rel = mainChange.relative?.let { " (${FrenchFormat.signedPercent(it)})" } ?: ""
            Text(
                "${FrenchFormat.signedValueWithUnit(q.quantity, mainChange.absolute)}$rel en ${FrenchDates.duration(mainChange.horizon)}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (primary) {
            TrendEngine.publicSentences(trend, state.now, state.zone).forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (expert) {
            Spacer(Modifier.height(Spacing.xs))
            trend.changes.values.sortedBy { it.horizon }.forEach { ch ->
                val rel = ch.relative?.let { " · ${FrenchFormat.signedPercent(it)}" } ?: ""
                Text(
                    "Sur ${FrenchDates.duration(ch.horizon)} : ${FrenchFormat.signedValueWithUnit(q.quantity, ch.absolute)}$rel · ${ch.direction.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "Bruit de mesure estimé : ${FrenchFormat.valueWithUnit(q.quantity, trend.noise)} (médiane des écarts successifs sur 24 h).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SeasonalBlock(state: StationUiState, expert: Boolean) {
    val q = state.discharge ?: return
    val a = q.seasonal
    Row(verticalAlignment = Alignment.CenterVertically) {
        TermWithDefinition("Situation saisonnière", Glossary.terms.getValue("Situation saisonnière"))
        Spacer(Modifier.width(Spacing.sm))
        SeasonalPill((a as? SeasonalAssessment.Available)?.seasonalClass)
    }
    when (a) {
        is SeasonalAssessment.Available -> {
            val month = q.latest?.time?.atZone(state.zone)?.monthValue ?: 1
            Text(SeasonalIndex.publicSentence(a, month), style = MaterialTheme.typography.bodyMedium)
            Text(
                "Indicateur HydroScope calculé sur ${a.yearCount} années (${a.referenceFirstYear}–${a.referenceLastYear}). Ce n'est pas une vigilance officielle.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (expert) {
                Spacer(Modifier.height(Spacing.xs))
                val v = FrenchFormat::discharge
                Text("Percentile saisonnier : ${FrenchFormat.number(a.percentile, 1)} (${a.seasonalClass.label})", style = MaterialTheme.typography.bodySmall)
                Text("Valeur comparée : ${v(a.currentValue)} m³/s (${a.currentAggregation.label.lowercase()})", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Médiane saisonnière : ${v(a.median)} m³/s · écart : ${FrenchFormat.signedValueWithUnit(Quantity.DISCHARGE, a.deviationFromMedian)}" +
                        (a.relativeDeviationFromMedian?.let { " (${FrenchFormat.signedPercent(it)})" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Quantiles : " + a.quantiles.entries.sortedBy { it.key }.joinToString(" · ") { (p, x) -> "P${(p * 100).toInt()} ${v(x)}" },
                    style = MaterialTheme.typography.bodySmall,
                )
                Text("Min–max de la fenêtre : ${v(a.min)} – ${v(a.max)} m³/s · ${a.valueCount} valeurs journalières", style = MaterialTheme.typography.bodySmall)
                Text("Robustesse : ${a.robustness.label}", style = MaterialTheme.typography.bodySmall)
                a.validatedShare?.let { Text("Part de données validées : ${FrenchFormat.number(it * 100, 0)} %", style = MaterialTheme.typography.bodySmall) }
                Text(SeasonalIndex.methodSummary(a), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        is SeasonalAssessment.Unavailable -> {
            Text(
                a.reason.message + if (a.reason == SeasonalAssessment.Unavailable.Reason.INSUFFICIENT_HISTORY) " (${a.yearCount} années exploitables, 10 requises)" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        null -> Text(
            when {
                state.dailyLoading && state.daily.isEmpty() -> "Chargement de l'historique pour situer le débit dans la saison…"
                state.daily.isEmpty() -> "Pas d'historique de débits journaliers disponible pour cette station."
                else -> "Calcul impossible sans mesure récente."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun TimePoint.toChart() = ChartPoint(time.epochSecond, value)

private fun segmentsOf(points: List<TimePoint>): List<List<ChartPoint>> =
    SeriesTools.segments(points).map { seg -> seg.map { it.toChart() } }

/** Allège une série trop dense pour l'affichage (la résolution s'adapte à la durée). */
private fun decimate(points: List<TimePoint>, max: Int = 600): List<TimePoint> {
    if (points.size <= max) return points
    val step = points.size.toDouble() / max
    return (0 until max).map { points[(it * step).toInt()] } + points.last()
}

@Composable
private fun RecentChartSection(state: StationUiState) {
    var period by rememberSaveable { mutableStateOf(Period.H48) }
    val available = listOfNotNull(state.discharge?.takeIf { it.series.isNotEmpty() }, state.height?.takeIf { it.series.isNotEmpty() })
    if (available.isEmpty()) return
    var quantityName by rememberSaveable { mutableStateOf(available.first().quantity.name) }
    val q = available.firstOrNull { it.quantity.name == quantityName } ?: available.first()
    val dark = LocalDarkTheme.current
    CollapsibleSection("Évolution récente") {
        if (available.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                available.forEach { s ->
                    FilterChip(selected = s.quantity == q.quantity, onClick = { quantityName = s.quantity.name }, label = { Text(s.quantity.label) })
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Period.entries.forEach { p ->
                FilterChip(selected = p == period, onClick = { period = p }, label = { Text(p.label) })
            }
        }
        val end = q.series.last().time
        val pts = decimate(q.series.filter { !it.time.isBefore(end.minus(period.duration)) })
        if (pts.size < 2) {
            Text("Pas assez de mesures sur cette période.", style = MaterialTheme.typography.bodySmall)
            return@CollapsibleSection
        }
        val fmtTime = timeFormatter(period.duration, state.zone)
        val min = pts.minBy { it.value }
        val max = pts.maxBy { it.value }
        HydroLineChart(
            series = listOf(ChartSeries("${q.quantity.label} observé", segmentsOf(pts), ChartColors.observed(dark))),
            summary = "Graphique ${q.quantity.label.lowercase()} sur ${period.label} : minimum ${FrenchFormat.valueWithUnit(q.quantity, min.value)}, " +
                "maximum ${FrenchFormat.valueWithUnit(q.quantity, max.value)}, dernière valeur ${FrenchFormat.valueWithUnit(q.quantity, pts.last().value)}.",
            formatValue = { FrenchFormat.value(q.quantity, it) },
            formatAxisTime = { fmtTime(Instant.ofEpochSecond(it)) },
            formatTooltipTime = { FrenchDates.dateTime(Instant.ofEpochSecond(it), state.zone) },
        )
        Text(
            "Valeurs en ${q.quantity.unit.symbol}, heure locale. Touchez le graphique pour lire une valeur. Les interruptions de mesure ne sont pas reliées.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun timeFormatter(span: Duration, zone: ZoneId): (Instant) -> String {
    val fr = Locale.FRANCE
    val f = when {
        span <= Duration.ofHours(24) -> DateTimeFormatter.ofPattern("HH'h'mm", fr)
        span <= Duration.ofDays(3) -> DateTimeFormatter.ofPattern("EEE HH'h'", fr)
        span <= Duration.ofDays(400) -> DateTimeFormatter.ofPattern("dd/MM", fr)
        else -> DateTimeFormatter.ofPattern("MM/yyyy", fr)
    }
    return { t -> t.atZone(zone).format(f) }
}

@Composable
private fun HistorySection(state: StationUiState, expert: Boolean) {
    val daily = state.daily
    CollapsibleSection("Historique des débits journaliers", initiallyExpanded = false) {
        if (daily.isEmpty() && state.dailyLoading) {
            Text("Chargement de la chronique des débits journaliers…", style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.sm))
            return@CollapsibleSection
        }
        if (daily.isEmpty()) {
            Text(
                state.dailyError ?: if (state.station?.siteCode == null) "Aucun site hydrométrique associé : pas de débits journaliers publiés."
                else "Aucun débit moyen journalier publié pour ce site.",
                style = MaterialTheme.typography.bodySmall,
            )
            return@CollapsibleSection
        }
        var period by rememberSaveable { mutableStateOf(HistoryPeriod.Y1) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            HistoryPeriod.entries.forEach { p -> FilterChip(selected = p == period, onClick = { period = p }, label = { Text(p.label) }) }
        }
        val last = daily.last().day
        val from = period.years?.let { last.minusYears(it) }
        val pts = daily.filter { from == null || !it.day.isBefore(from) }
            .map { TimePoint(it.day.atStartOfDay(java.time.ZoneOffset.UTC).toInstant(), it.value) }
        val dec = decimate(pts, 900)
        val dark = LocalDarkTheme.current
        val spanDays = Duration.between(dec.first().time, dec.last().time)
        val fmt = timeFormatter(spanDays, java.time.ZoneOffset.UTC)
        HydroLineChart(
            series = listOf(ChartSeries("Débit moyen journalier", SeriesTools.segments(dec, Duration.ofDays(3)).map { s -> s.map { it.toChart() } }, ChartColors.observed(dark))),
            summary = "Débits moyens journaliers du ${FrenchDates.day(daily.first { from == null || !it.day.isBefore(from) }.day)} au ${FrenchDates.day(last)}.",
            formatValue = FrenchFormat::discharge,
            formatAxisTime = { fmt(Instant.ofEpochSecond(it)) },
            formatTooltipTime = { FrenchDates.day(Instant.ofEpochSecond(it).atZone(java.time.ZoneOffset.UTC).toLocalDate()) },
        )
        Text(
            "Chronique disponible du ${FrenchDates.day(daily.first().day)} au ${FrenchDates.day(last)} (${daily.size} jours). " +
                "Moyennes journalières publiées par le producteur, distinctes des mesures instantanées.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (expert) {
            val validated = daily.count { it.statusCode == 16 }
            Text(
                "Statut : ${FrenchFormat.number(validated * 100.0 / daily.size, 0)} % de valeurs validées. Graphique allégé à ${dec.size} points pour l'affichage.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FloodSection(state: StationUiState, expert: Boolean) {
    CollapsibleSection("Crues et prévisions officielles") {
        val flood = state.flood
        when {
            state.floodLoading && flood == null -> {
                Text("Interrogation de Vigicrues…", style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.sm))
            }
            flood == null && state.floodError != null -> Text(state.floodError, style = MaterialTheme.typography.bodySmall)
            flood == null || !flood.isForecastStation -> Text(
                "Cette station ne bénéficie actuellement d'aucune prévision officielle Vigicrues.",
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> {
                val forecast = listOfNotNull(state.forecastH, state.forecastQ).firstOrNull { it.points.isNotEmpty() }
                if (forecast == null && state.floodLoading) {
                    Text("Station de prévision Vigicrues : récupération des prévisions…", style = MaterialTheme.typography.bodyMedium)
                } else if (forecast == null) {
                    Text(
                        "Station de prévision Vigicrues : aucune prévision n'est publiée en ce moment (en dehors des épisodes de crue, c'est la situation habituelle).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    ForecastChart(state, forecast)
                }
            }
        }
        val floods = flood?.historicFloods.orEmpty()
        if (floods.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            Text("Crues historiques de référence (Vigicrues)", style = MaterialTheme.typography.titleSmall)
            floods.forEach { f ->
                val parts = listOfNotNull(
                    f.heightM?.let { "hauteur ${FrenchFormat.valueWithUnit(Quantity.HEIGHT, it)}" },
                    f.dischargeM3s?.let { "débit ${FrenchFormat.valueWithUnit(Quantity.DISCHARGE, it)}" },
                )
                Text("• ${f.label}" + if (parts.isNotEmpty()) " : ${parts.joinToString(", ")}" else "", style = MaterialTheme.typography.bodySmall)
            }
            if (expert) {
                Text(
                    "Hauteurs exprimées à l'échelle de la station au moment de chaque crue : un changement d'échelle ou de zéro peut rendre la comparaison approximative.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            "Vigilance officielle et bulletins : www.vigicrues.gouv.fr. HydroScope ne déduit jamais une vigilance d'un débit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ForecastChart(state: StationUiState, forecast: Forecast) {
    val dark = LocalDarkTheme.current
    val q = forecast.quantity
    val observed = (if (q == Quantity.DISCHARGE) state.discharge else state.height)?.series.orEmpty()
        .filter { !it.time.isBefore(Instant.now().minus(Duration.ofHours(48))) }
    val fc = forecast.points.map { ChartPoint(it.time.epochSecond, it.mean) }
    val band = forecast.points.filter { it.min != null && it.max != null }.map { Triple(it.time.epochSecond, it.min!!, it.max!!) }
    val thresholds = state.flood?.historicFloods.orEmpty().mapNotNull { f ->
        val v = if (q == Quantity.DISCHARGE) f.dischargeM3s else f.heightM
        v?.let { ChartThreshold(it, f.label, ChartColors.threshold(dark)) }
    }.take(3)
    HydroLineChart(
        series = listOfNotNull(
            observed.takeIf { it.isNotEmpty() }?.let { ChartSeries("Observé", segmentsOf(decimate(it)), ChartColors.observed(dark)) },
            ChartSeries("Prévision officielle", listOf(fc), ChartColors.forecast(dark), dashed = true),
        ),
        bands = if (band.size >= 2) listOf(ChartBand(band, ChartColors.envelope(dark))) else emptyList(),
        thresholds = thresholds,
        summary = "Prévision officielle Vigicrues de la ${q.label.lowercase()} jusqu'au ${forecast.horizon?.let { FrenchDates.dateTime(it, state.zone) } ?: "—"}.",
        formatValue = { FrenchFormat.value(q, it) },
        formatAxisTime = { timeFormatter(Duration.ofDays(3), state.zone)(Instant.ofEpochSecond(it)) },
        formatTooltipTime = { FrenchDates.dateTime(Instant.ofEpochSecond(it), state.zone) },
    )
    Text("Trait continu : observations. Pointillés : prévision officielle. Zone colorée : fourchette d'incertitude.", style = MaterialTheme.typography.bodySmall)
    Text(
        "Produite par ${forecast.producer}" + (forecast.producedAt?.let { " le ${FrenchDates.dateTime(it, state.zone)}" } ?: "") +
            (forecast.horizon?.let { ", échéance ${FrenchDates.dateTime(it, state.zone)}" } ?: "") + ". Une prévision comporte toujours une part d'incertitude.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    forecast.comment?.let { Text("Commentaire du prévisionniste : $it", style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun TechnicalSection(state: StationUiState, expert: Boolean) {
    val s = state.station ?: return
    CollapsibleSection("Informations techniques et sources", initiallyExpanded = false) {
        InfoLine("Code station", s.id.code)
        InfoLine("Code site", s.siteCode)
        InfoLine("Cours d'eau", s.riverLabel?.let { r -> s.riverCode?.let { "$r ($it)" } ?: r })
        InfoLine("Commune", s.communeLabel?.let { c -> s.communeCode?.let { "${FrenchFormat.placeName(c)} ($it)" } ?: c })
        InfoLine("Région", s.regionLabel?.let { FrenchFormat.placeName(it) })
        state.site?.catchmentAreaKm2?.let { InfoLine("Surface du bassin versant (producteur)", FrenchFormat.areaKm2(it)) }
        InfoLine("En service depuis", s.openedOn?.let { FrenchDates.day(it) })
        InfoLine("Fermée le", s.closedOn?.let { FrenchDates.day(it) })
        if (expert) {
            s.location?.let { InfoLine("Coordonnées (WGS84)", "${FrenchFormat.number(it.latitude, 5)} N, ${FrenchFormat.number(it.longitude, 5)} E") }
            InfoLine("Altitude de référence", s.altitudeM?.let { "${FrenchFormat.number(it, 1)} m" })
            InfoLine("Type de station", s.stationType)
            InfoLine("Code d'influence locale", s.influenceCode?.toString())
            InfoLine("Influence générale du site", state.site?.generalInfluenceComment ?: state.site?.generalInfluenceCode?.toString())
            InfoLine("Début de l'année hydrologique (producteur)", state.site?.hydroYearFirstMonth?.let { FrenchDates.monthName(it) })
            InfoLine("Commentaire du producteur", s.comment)
            state.latestDischargeObs?.let { o ->
                InfoLine("Dernière mesure de débit", listOfNotNull(o.status?.label, o.qualification?.label, o.method?.label).joinToString(" · ") + " · valeur d'origine ${FrenchFormat.number(o.originalValue, 0)} ${o.originalUnit.symbol}")
            }
            state.latestHeightObs?.let { o ->
                InfoLine("Dernière mesure de hauteur", listOfNotNull(o.status?.label, o.qualification?.label, o.method?.label).joinToString(" · ") + " · valeur d'origine ${FrenchFormat.number(o.originalValue, 0)} ${o.originalUnit.symbol}")
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Text("Sources", style = MaterialTheme.typography.titleSmall)
        Text("${DataSources.HUBEAU_HYDROMETRIE.attribution}.", style = MaterialTheme.typography.bodySmall)
        if (state.flood != null) Text("${DataSources.VIGICRUES.attribution}.", style = MaterialTheme.typography.bodySmall)
        Text(
            "Mesures « brutes » : transmises automatiquement, susceptibles d'être corrigées par le producteur.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Text("$label : $value", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Disclaimer() {
    Text(
        "HydroScope n'est pas un service officiel d'alerte. En cas de crue, suivez les consignes des autorités et consultez Vigicrues.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
    )
}

private fun shareStation(context: android.content.Context, state: StationUiState) {
    val s = state.station ?: return
    val q = state.discharge?.takeIf { it.latest != null } ?: state.height
    val text = buildString {
        append(s.label)
        q?.latest?.let { l ->
            append(" : ${FrenchFormat.valueWithUnit(q.quantity, l.value)} (mesure du ${FrenchDates.dateTime(l.time, state.zone)})")
            q.trend?.main?.let { append(", ${it.direction.label.lowercase()}") }
            append('.')
        }
        (state.discharge?.seasonal as? SeasonalAssessment.Available)?.let {
            append(" Situation saisonnière : ${it.seasonalClass.label.lowercase()} (indicateur HydroScope, pas une vigilance officielle).")
        }
        append(" Source : Hub'Eau. Partagé avec HydroScope.")
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Partager la situation"))
}

private fun openMap(context: android.content.Context, state: StationUiState) {
    val s = state.station ?: return
    val loc = s.location ?: return
    val label = Uri.encode(s.label)
    val uri = Uri.parse("geo:${loc.latitude},${loc.longitude}?q=${loc.latitude},${loc.longitude}($label)")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}
