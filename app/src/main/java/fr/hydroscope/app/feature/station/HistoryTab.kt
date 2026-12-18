package fr.hydroscope.app.feature.station

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.outlined.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.app.util.CsvExport
import fr.hydroscope.app.premium.LimitPrompt
import fr.hydroscope.core.model.premium.PremiumFeature
import fr.hydroscope.app.util.imageColors
import fr.hydroscope.app.util.rememberChartCapture
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.designsystem.KeyValue
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.TableRow
import fr.hydroscope.core.designsystem.charts.LineChart
import fr.hydroscope.core.designsystem.charts.TimeAxis
import fr.hydroscope.core.designsystem.charts.XY
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthLabel = DateTimeFormatter.ofPattern("MMMM yyyy", fr.hydroscope.core.model.i18n.Lang.locale)

@Composable
internal fun HistoryTab(vm: StationViewModel, station: StationUiState) {
    val s by vm.history.collectAsStateWithLifecycle()
    val container = fr.hydroscope.app.ui.LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val kind = s.kind
    val isQ = kind?.isDischarge ?: true
    val fmt: (Double) -> String = if (isQ) FrenchFormat::discharge else FrenchFormat::height
    val unit = if (isQ) "m³/s" else "m"
    fun dateLabel(d: LocalDate) = if (kind?.monthly == true) d.format(monthLabel) else FrenchDates.day(d)
    var picking by remember { mutableStateOf<Boolean?>(null) } // true = début, false = fin
    val today = LocalDate.now(station.zone)
    val kinds = remember(station.station, station.daily.isNotEmpty()) { vm.elabKinds() }
    val capture = rememberChartCapture()
    val colors = imageColors()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(kinds) { k ->
                    FilterChip(selected = kind == k, onClick = { vm.selectKind(k) }, label = { Text(k.code) })
                }
            }
            if (kind != null) {
                Text(
                    kind.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DateButton("Du", FrenchDates.day(s.from.coerceAtLeast(s.bounds?.first ?: s.from)), Modifier.weight(1f)) { picking = true }
                DateButton("Au", FrenchDates.day(s.to), Modifier.weight(1f)) { picking = false }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { AssistChip(onClick = { vm.setHistoryRange(today.withDayOfMonth(1), today) }, label = { Text(tr("Ce mois", "This month")) }) }
                item { AssistChip(onClick = { vm.setHistoryRange(today.withDayOfYear(1), today) }, label = { Text(tr("Cette année", "This year")) }) }
                item { AssistChip(onClick = { vm.setHistoryRange(today.minusYears(1).withDayOfYear(1), today.minusYears(1).withMonth(12).withDayOfMonth(31)) }, label = { Text(tr("Année ${today.year - 1}", "Year ${today.year - 1}")) }) }
                item { AssistChip(onClick = { vm.setHistoryRange(today.minusYears(1), today) }, label = { Text(tr("12 derniers mois", "Last 12 months")) }) }
                item { AssistChip(onClick = { vm.setWholeChronicle() }, label = { Text(tr("Toute la chronique", "Whole record")) }) }
            }
            if (s.loading != null) {
                Column(Modifier.padding(16.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(s.loading!!, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                }
            }
            s.error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses.readable(), modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            }
            s.bounds?.let { (a, b) ->
                Text(
                    tr("Chronique disponible : ${dateLabel(a)} → ${dateLabel(b)}", "Available record: ${dateLabel(a)} → ${dateLabel(b)}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }
            s.freeFrom?.let { ff ->
                fr.hydroscope.app.feature.premium.PremiumHint(
                    tr("Version gratuite : historique affiché depuis le ${FrenchDates.day(ff)} (12 derniers mois). ", "Free version: history shown since ${FrenchDates.day(ff)} (last 12 months). ") +
                        tr("Chronique complète avec HydroScope Premium.", "Full record with HydroScope Premium."),
                    fr.hydroscope.app.premium.LimitPrompt.HISTORY,
                )
            }
        }
        item {
            val pts = remember(s.points) { s.points.map { XY(it.day.toEpochDay() * 86400.0, it.value) } }
            LineChart(
                points = pts,
                xAxis = remember { TimeAxis(ZoneOffset.UTC, withTime = false) },
                gapThreshold = if (kind?.monthly == true) 62 * 86400.0 else 3 * 86400.0,
                yFormatter = fmt,
                unit = unit,
                modifier = capture.modifier.padding(horizontal = 8.dp),
                height = 260.dp,
                description = tr("Graphique ${kind?.label ?: ""}", "${kind?.label ?: ""} chart"),
            )
        }
        if (s.points.isNotEmpty()) {
            item {
                val min = s.points.minBy { it.value }
                val max = s.points.maxBy { it.value }
                SectionCard(tr("Synthèse", "Summary"), subtitle = "${dateLabel(s.points.first().day)} → ${dateLabel(s.points.last().day)}") {
                    KeyValue(tr("Moyenne", "Mean"), "${fmt(s.points.map { it.value }.average())} $unit")
                    KeyValue(tr("Minimum", "Minimum"), "${fmt(min.value)} $unit · ${dateLabel(min.day)}")
                    KeyValue(tr("Maximum", "Maximum"), "${fmt(max.value)} $unit · ${dateLabel(max.day)}")
                    KeyValue(tr("Nombre de valeurs", "Number of values"), "${s.points.size}")
                    val validated = s.points.count { it.statusCode == 16 }
                    KeyValue(tr("Valeurs validées", "Validated values"), "${validated * 100 / s.points.size} %")
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val st = station.station ?: return@launch
                            val validated = s.points.count { it.statusCode == 16 } * 100 / s.points.size
                            capture.share(
                                context,
                                colors,
                                title = chartTitle(station),
                                subtitle = "${kind?.label ?: ""} (${unit}) · ${dateLabel(s.points.first().day)} → ${dateLabel(s.points.last().day)}",
                                source = chartSource(station, tr("élaborées (${kind?.code}), $validated % validées", "processed (${kind?.code}), $validated% validated")),
                                fileName = "${st.id.code}_${kind?.code}_${s.from}_${s.to}.png",
                            )
                        }
                    },
                ) {
                    Icon(Icons.Outlined.Image, null)
                    Text(tr("  Partager l'image", "  Share image"))
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val st = station.station ?: return@launch
                            if (!container.premium.guard(PremiumFeature.CSV_EXPORT, LimitPrompt.CSV_EXPORT)) return@launch
                            val f = CsvExport.write(
                                context,
                                "${st.id.code}_${kind?.code}_${s.from}_${s.to}.csv",
                                listOf("date", "${kind?.code}_${if (isQ) "m3s" else "m"}", "statut", "qualification"),
                                s.points.asSequence().map {
                                    listOf(
                                        it.day.toString(),
                                        CsvExport.number(it.value),
                                        statutLabel(it.statusCode),
                                        qualificationLabel(it.qualificationCode),
                                    )
                                },
                            )
                            CsvExport.share(context, f, "${st.label} – ${kind?.label}")
                        }
                    },
                ) {
                    Icon(Icons.Outlined.FileDownload, null)
                    Text(tr("  Exporter en CSV", "  Export as CSV"))
                    fr.hydroscope.app.feature.premium.PremiumLabel()
                }
                }
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(tr("Tableau (le plus récent en premier)", "Table (most recent first)"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    TableRow(listOf(tr("Date", "Date"), unit, tr("Statut", "Status"), "Qualif."), header = true, weights = listOf(1.2f, 1f, 1f, 0.9f))
                    HorizontalDivider()
                }
            }
            val rows = s.points.asReversed()
            items(rows.size, key = { rows[it].day.toEpochDay() }) { i ->
                val p = rows[i]
                Column(Modifier.padding(horizontal = 20.dp)) {
                    TableRow(
                        listOf(
                            dateLabel(p.day),
                            fmt(p.value),
                            statutLabel(p.statusCode),
                            qualificationLabel(p.qualificationCode),
                        ),
                        weights = listOf(1.2f, 1f, 1f, 0.9f),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    picking?.let { start ->
        DateDialog(
            initial = if (start) s.from.coerceAtLeast(s.bounds?.first ?: s.from) else s.to,
            minYear = s.bounds?.first?.year ?: 1900,
            onDismiss = { picking = null },
            onPick = { d ->
                picking = null
                if (start) vm.setHistoryRange(d, s.to) else vm.setHistoryRange(s.from.coerceAtLeast(s.bounds?.first ?: s.from), d)
            },
        )
    }
}

@Composable
private fun DateButton(label: String, date: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
        Icon(Icons.Outlined.CalendarMonth, null, Modifier.padding(end = 8.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(date, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: LocalDate, minYear: Int, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = minYear..LocalDate.now().year,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Annuler", "Cancel")) } },
    ) {
        DatePicker(state = state, showModeToggle = true)
    }
}
