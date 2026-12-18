package fr.hydroscope.app.feature.station

import fr.hydroscope.core.model.i18n.tr
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.KeyValue
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.TableRow
import fr.hydroscope.core.designsystem.charts.ForecastSeries
import fr.hydroscope.core.designsystem.charts.LineChart
import fr.hydroscope.core.designsystem.charts.RefLine
import fr.hydroscope.core.designsystem.charts.TimeAxis
import fr.hydroscope.core.designsystem.charts.XY
import fr.hydroscope.core.hydrology.SeasonalAssessment
import fr.hydroscope.core.hydrology.SeriesTools
import fr.hydroscope.core.model.DataSources
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.TimePoint
import java.time.Duration

enum class DirectRange(val label: String, val duration: Duration) {
    H24("24 h", Duration.ofHours(24)),
    D3(tr("3 j", "3 d"), Duration.ofDays(3)),
    D7(tr("7 j", "7 d"), Duration.ofDays(7)),
    D30(tr("30 j", "30 d"), Duration.ofDays(30)),
}

internal fun unitOf(q: Quantity) = q.unit.symbol

internal fun fmtOf(q: Quantity): (Double) -> String = when (q) {
    Quantity.DISCHARGE -> FrenchFormat::discharge
    Quantity.HEIGHT -> FrenchFormat::height
}

/** Mesures temps réel de la grandeur sur la période, les plus récentes à la fin. */
internal fun StationUiState.seriesFor(q: Quantity, range: DirectRange): List<TimePoint> {
    val all = (if (q == Quantity.DISCHARGE) discharge else height)?.series.orEmpty()
    val end = all.lastOrNull()?.time ?: return emptyList()
    return all.filter { !it.time.isBefore(end.minus(range.duration)) }
}

/** Prévision officielle Vigicrues de cette grandeur, si publiée. */
internal fun StationUiState.forecastSeries(q: Quantity, color: Color): ForecastSeries? {
    val f = listOfNotNull(forecastH, forecastQ).firstOrNull { it.quantity == q && it.points.isNotEmpty() } ?: return null
    val pts = f.points.sortedBy { it.time }
    val withRange = pts.all { it.min != null && it.max != null }
    return ForecastSeries(
        mean = pts.map { XY(it.time.epochSecond.toDouble(), it.mean) },
        low = if (withRange) pts.map { it.min!! } else null,
        high = if (withRange) pts.map { it.max!! } else null,
        color = color,
    )
}

/** Graphique des mesures récentes (dégradé, infobulle au toucher, zoom à deux doigts). */
@Composable
internal fun RecentChart(
    state: StationUiState,
    quantity: Quantity,
    points: List<TimePoint>,
    modifier: Modifier = Modifier,
    refLines: List<RefLine> = emptyList(),
    forecast: ForecastSeries? = null,
    height: Dp = 260.dp,
    highlightLast: Boolean = false,
) {
    val xy = remember(points) { points.map { XY(it.time.epochSecond.toDouble(), it.value) } }
    val gap = remember(points) { SeriesTools.gapThreshold(points).seconds.toDouble() }
    val axis = remember(state.zone) { TimeAxis(state.zone, withTime = true) }
    LineChart(
        points = xy,
        xAxis = axis,
        yFormatter = fmtOf(quantity),
        unit = unitOf(quantity),
        refLines = refLines,
        forecast = forecast,
        modifier = modifier.padding(horizontal = 8.dp),
        height = height,
        gapThreshold = gap,
        highlightLast = highlightLast,
        description = tr("Graphique ${if (quantity == Quantity.DISCHARGE) "des débits" else "des hauteurs"}", "${if (quantity == Quantity.DISCHARGE) "Flow" else "Level"} chart"),
    )
}

private val tileTime = java.time.format.DateTimeFormatter.ofPattern(if (fr.hydroscope.core.model.i18n.Lang.isEnglish) "dd/MM HH:mm" else "dd/MM HH'h'mm", fr.hydroscope.core.model.i18n.Lang.locale)

/** Trois chiffres clés de la période, en tuiles. */
@Composable
internal fun PeriodTiles(points: List<TimePoint>, quantity: Quantity, state: StationUiState) {
    if (points.isEmpty()) return
    val fmt = fmtOf(quantity)
    val unit = unitOf(quantity)
    val min = points.minBy { it.value }
    val max = points.maxBy { it.value }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile(tr("Minimum", "Minimum"), "${fmt(min.value)} $unit", min.time.atZone(state.zone).format(tileTime), Modifier.weight(1f))
        StatTile(tr("Moyenne", "Mean"), "${fmt(points.map { it.value }.average())} $unit", tr("${points.size} mesures", "${points.size} measurements"), Modifier.weight(1f))
        StatTile(tr("Maximum", "Maximum"), "${fmt(max.value)} $unit", max.time.atZone(state.zone).format(tileTime), Modifier.weight(1f))
    }
}

@Composable
internal fun StatTile(label: String, value: String, detail: String?, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** Vigicrues : statut de prévision, crues historiques de référence (données officielles). */
@Composable
internal fun FloodCard(state: StationUiState, expert: Boolean) {
    val flood = state.flood
    SectionCard(tr("Crues et prévisions officielles", "Floods and official forecasts"), subtitle = tr("Source : Vigicrues", "Source: Vigicrues")) {
        when {
            state.floodLoading && flood == null -> {
                Text(tr("Interrogation de Vigicrues…", "Querying Vigicrues…"), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            flood == null && state.floodError != null -> Text(state.floodError, style = MaterialTheme.typography.bodySmall)
            flood == null || !flood.isForecastStation -> Text(
                tr("Cette station ne bénéficie actuellement d'aucune prévision officielle Vigicrues.", "This station currently has no official Vigicrues forecast."),
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> {
                val forecast = listOfNotNull(state.forecastH, state.forecastQ).firstOrNull { it.points.isNotEmpty() }
                when {
                    forecast == null && state.floodLoading ->
                        Text(tr("Station de prévision Vigicrues : récupération des prévisions…", "Vigicrues forecast station: retrieving forecasts…"), style = MaterialTheme.typography.bodyMedium)
                    forecast == null -> Text(
                        tr("Station de prévision Vigicrues : aucune prévision n'est publiée en ce moment (en dehors des épisodes de crue, c'est la situation habituelle).", "Vigicrues forecast station: no forecast is published right now (outside flood events, this is the usual situation)."),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    else -> {
                        Text(
                            tr("Prévision officielle publiée : elle apparaît en pointillés sur le graphique, avec sa fourchette d'incertitude.", "Official forecast published: it appears as a dotted line on the chart, with its uncertainty range."),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            tr("Produite par ${forecast.producer}", "Produced by ${forecast.producer}") + (forecast.producedAt?.let { tr(" le ${FrenchDates.dateTime(it, state.zone)}", " on ${FrenchDates.dateTime(it, state.zone)}") } ?: "") +
                                (forecast.horizon?.let { tr(", échéance ${FrenchDates.dateTime(it, state.zone)}", ", horizon ${FrenchDates.dateTime(it, state.zone)}") } ?: "") + ".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        forecast.comment?.let { Text(tr("Commentaire du prévisionniste : $it", "Forecaster's comment: $it"), style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
        val floods = flood?.historicFloods.orEmpty()
        if (floods.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(tr("Crues historiques de référence", "Historical reference floods"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            TableRow(listOf(tr("Crue", "Flood"), tr("Hauteur", "Level"), tr("Débit", "Flow")), header = true, weights = listOf(1.4f, 0.8f, 1f))
            HorizontalDivider()
            floods.forEach { f ->
                TableRow(
                    listOf(
                        f.label,
                        f.heightM?.let { "${FrenchFormat.height(it)} m" } ?: FrenchFormat.MISSING,
                        f.dischargeM3s?.let { "${FrenchFormat.discharge(it)} m³/s" } ?: FrenchFormat.MISSING,
                    ),
                    weights = listOf(1.4f, 0.8f, 1f),
                )
            }
            if (expert) {
                Text(
                    tr("Hauteurs exprimées à l'échelle de la station au moment de chaque crue : un changement d'échelle ou de zéro peut rendre la comparaison approximative.", "Levels expressed on the station's gauge at the time of each flood: a change of gauge or zero may make the comparison approximate."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            tr("Vigilance officielle et bulletins : www.vigicrues.gouv.fr. HydroScope ne déduit jamais une vigilance d'un débit.", "Official warnings and bulletins: www.vigicrues.gouv.fr. HydroScope never derives a warning from a flow."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Crues historiques Vigicrues de la grandeur, utilisables comme lignes de repère. */
internal fun StationUiState.historicFloodLines(q: Quantity): List<RefLine> =
    flood?.historicFloods.orEmpty().mapNotNull { f ->
        val v = if (q == Quantity.DISCHARGE) f.dischargeM3s else f.heightM
        val year = Regex("(1[89]|20)\\d{2}").findAll(f.label).lastOrNull()?.value
        v?.let { RefLine(year?.let { y -> tr("Crue $y", "Flood $y") } ?: f.label.take(18), it, EtatColors.Critique) }
    }.take(3)

@Composable
internal fun Disclaimer() {
    Text(
        tr("HydroScope n'est pas un service officiel d'alerte. En cas de crue, suivez les consignes des autorités et consultez Vigicrues.", "HydroScope is not an official alert service. In case of flooding, follow the authorities' instructions and check Vigicrues."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Start,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

@Composable
internal fun SourcesNote(state: StationUiState) {
    Text(
        tr("Sources : ${DataSources.HUBEAU_HYDROMETRIE.attribution}", "Sources: ${DataSources.HUBEAU_HYDROMETRIE.attribution}") + (if (state.flood != null) " · ${DataSources.VIGICRUES.attribution}" else "") +
            tr(". Mesures « brutes » : transmises automatiquement, susceptibles d'être corrigées par le producteur.", ". “Raw” measurements: sent automatically, may be corrected by the producer."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
    )
}

internal fun statutLabel(code: Int?): String = when (code) {
    0 -> tr("Provisoire", "Provisional")
    4 -> tr("Brute", "Raw")
    8 -> tr("Corrigée", "Corrected")
    12 -> tr("Pré-validée", "Pre-validated")
    16 -> tr("Validée", "Validated")
    null -> FrenchFormat.MISSING
    else -> "code $code"
}

internal fun qualificationLabel(code: Int?): String = when (code) {
    0, 16 -> tr("Non qualifiée", "Not qualified")
    8 -> tr("Incorrecte", "Incorrect")
    12 -> tr("Douteuse", "Doubtful")
    20 -> tr("Bonne", "Good")
    null -> FrenchFormat.MISSING
    else -> "code $code"
}

internal fun shareStation(context: Context, state: StationUiState) {
    val s = state.station ?: return
    val q = state.discharge?.takeIf { it.latest != null } ?: state.height
    val text = buildString {
        append(s.label)
        q?.latest?.let { l ->
            append(tr(" : ${FrenchFormat.valueWithUnit(q.quantity, l.value)} (mesure du ${FrenchDates.dateTime(l.time, state.zone)})", ": ${FrenchFormat.valueWithUnit(q.quantity, l.value)} (measured ${FrenchDates.dateTime(l.time, state.zone)})"))
            q.trend?.main?.let { append(", ${it.direction.label.lowercase()}") }
            append('.')
        }
        (state.discharge?.seasonal as? SeasonalAssessment.Available)?.let {
            append(tr(" Situation saisonnière : ${it.seasonalClass.label.lowercase()} (indicateur HydroScope, pas une vigilance officielle).", " Seasonal situation: ${it.seasonalClass.label.lowercase()} (HydroScope indicator, not an official warning)."))
        }
        append(tr(" Source : Hub'Eau. Partagé avec HydroScope.", " Source: Hub'Eau. Shared with HydroScope."))
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, tr("Partager la situation", "Share the situation"))) }
}

internal fun openInMaps(context: Context, state: StationUiState) {
    val s = state.station ?: return
    val loc = s.location ?: return
    val label = android.net.Uri.encode(s.label)
    val uri = "geo:${loc.latitude},${loc.longitude}?q=${loc.latitude},${loc.longitude}($label)".toUri()
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}

@Composable
internal fun SectionKeyValues(items: List<Pair<String, String?>>) {
    items.forEach { (k, v) -> if (!v.isNullOrBlank()) KeyValue(k, v) }
}

/** Grandeurs sur lesquelles une alerte a du sens (mesures temps réel publiées). */
internal fun StationUiState.alertQuantities(): List<Quantity> = listOfNotNull(
    Quantity.DISCHARGE.takeIf { discharge?.series?.isNotEmpty() == true },
    Quantity.HEIGHT.takeIf { height?.series?.isNotEmpty() == true },
)

/** Carte d'alertes de la fiche, avec les repères disponibles (références calculées, crues historiques). */
@Composable
internal fun StationAlerts(state: StationUiState, ref: fr.hydroscope.core.hydrology.RefValues) {
    val st = state.station ?: return
    fr.hydroscope.app.feature.alerts.AlertSection(
        station = st,
        available = state.alertQuantities(),
        suggestions = { q -> (if (q == Quantity.DISCHARGE) refCandidates(ref) else emptyList()) + state.historicFloodLines(q) },
    )
}

/** Titre de l'image partagée : « Loue – Chenecey-Buillon ». */
internal fun chartTitle(state: StationUiState): String {
    val st = state.station ?: return "Station"
    return st.riverLabel?.let { "${FrenchFormat.placeName(it)} – ${st.label}" } ?: st.label
}

/** Mention de source de l'image partagée (producteur, nature des données, date de consultation). */
internal fun chartSource(state: StationUiState, nature: String): String {
    val code = state.station?.id?.code.orEmpty()
    return tr("Source : Hub'Eau Hydrométrie (station $code), données $nature. Consulté le ${FrenchDates.dateTime(state.now, state.zone)}.", "Source: Hub'Eau Hydrometry (station $code), $nature data. Accessed on ${FrenchDates.dateTime(state.now, state.zone)}.")
}
