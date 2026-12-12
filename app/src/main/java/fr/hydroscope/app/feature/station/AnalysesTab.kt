package fr.hydroscope.app.feature.station

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import fr.hydroscope.app.feature.nappes.NappeColors
import fr.hydroscope.core.hydrology.HydroCalendar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import fr.hydroscope.core.designsystem.KeyValue
import fr.hydroscope.core.designsystem.TableRow
import fr.hydroscope.core.designsystem.charts.BarChart
import fr.hydroscope.core.hydrology.Distributions
import fr.hydroscope.core.hydrology.ThresholdAnalysis
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.app.feature.nappes.NappeLegend
import fr.hydroscope.app.feature.nappes.SituationChart
import fr.hydroscope.app.feature.nappes.YearCurve
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.hydrology.HydroStats
import fr.hydroscope.core.hydrology.Interannual
import fr.hydroscope.core.hydrology.PiezoStats
import java.time.LocalDate

private val YEAR_COLORS = listOf(
    Color(0xFF1565C0), Color(0xFFC2185B), Color(0xFF6D4C41), Color(0xFF00897B),
    Color(0xFF7B1FA2), Color(0xFFEF6C00), Color(0xFF546E7A), Color(0xFF2E7D32),
)

/** Version gratuite : présentation des outils, sans aucune valeur calculée ni fictive. */
@Composable
private fun AnalysesLocked() {
    val c = fr.hydroscope.app.ui.LocalAppContainer.current
    SectionCard("Outils d'analyse", subtitle = "Réservés à HydroScope Premium") {
        listOf(
            "Comparaison interannuelle" to "L'année en cours face aux années passées, aux années les plus sèches et les plus humides.",
            "Seuils et épisodes" to "Jours au-dessus ou en dessous d'un débit, épisodes, déficit d'étiage, saisons et période au choix.",
            "Calendrier hydrologique" to "Chaque jour ou chaque mois coloré selon sa position par rapport aux autres années.",
            "Comparateur multistation" to "Jusqu'à 10 stations superposées, module, débit spécifique et décalage temporel.",
        ).forEach { (t, d) ->
            Text(t, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
            Text(d, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = { c.premium.prompt(fr.hydroscope.app.premium.LimitPrompt.ANALYSES) }, modifier = Modifier.padding(top = 10.dp)) {
            Text("Découvrir Premium")
        }
    }
}

@Composable
internal fun AnalysesTab(vm: StationViewModel) {
    val a by vm.analyses.collectAsStateWithLifecycle()
    val entitlement by fr.hydroscope.app.ui.LocalAppContainer.current.premium.entitlement.collectAsStateWithLifecycle()
    val allowed = entitlement.allows(fr.hydroscope.core.model.premium.PremiumFeature.ANALYSIS_TOOLS)
    androidx.compose.runtime.LaunchedEffect(allowed) { if (allowed) vm.loadAnalyses() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (!allowed) {
            AnalysesLocked()
            Spacer(Modifier.height(32.dp).navigationBarsPadding())
            return@Column
        }
        a.loading?.let {
            Column(Modifier.padding(16.dp)) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            }
        }
        a.error?.let {
            Column(Modifier.padding(16.dp)) {
                Text(it, color = EtatColors.Critique.readable(), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = vm::retryAnalyses, modifier = Modifier.padding(top = 8.dp)) { Text("Réessayer") }
            }
        }
        if (a.noDischarge) {
            SectionCard("Analyses") {
                Text("Cette station ne publie pas de débits journaliers : pas d'analyse possible.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (a.inter != null) InterannualCard(a, vm::toggleAnalysisYear)
        if (a.inter != null) ThresholdCard(a, vm::setThresholdQuery)
        if (a.inter != null) CalendarCard(a)
        if (a.inter != null) CompareCard(vm)
        Spacer(Modifier.height(32.dp).navigationBarsPadding())
    }
}

@Composable
private fun InterannualCard(a: AnalysesState, onToggle: (Int) -> Unit) {
    val inter = a.inter ?: return
    var log by rememberSaveable { mutableStateOf(true) }
    SectionCard(
        "Comparaison interannuelle",
        subtitle = "Débits moyens journaliers, année civile · enveloppe des années passées",
    ) {
        if (!inter.hasEnvelope) {
            Text(
                HydroStats.INSUFFICIENT + " : il faut au moins ${PiezoStats.MIN_YEARS} années de mesures pour dessiner l'enveloppe. Les années choisies restent affichées.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val onSurface = MaterialTheme.colorScheme.onSurface
        val curves = remember(a.daily, a.selectedYears, onSurface) {
            a.selectedYears.sortedDescending().mapIndexed { i, y ->
                val emph = y == a.currentYear
                YearCurve(y, Interannual.yearCurve(a.daily, y), if (emph) onSurface else YEAR_COLORS[i % YEAR_COLORS.size], emphasized = emph)
            }
        }
        val today = LocalDate.now()
        SituationChart(
            envelope = inter.envelope,
            curves = curves,
            thresholds = emptyList(),
            todayKey = PiezoStats.dayKey(today),
            valueText = { FrenchFormat.discharge(it) + " m³/s" },
            logY = log,
            description = "Débits de l'année comparés aux années passées",
        )
        Text("Toucher ou glisser : débit de chaque année à cette date.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        Text("Couleurs : position par rapport aux années passées à la même date (percentiles), pas une vigilance officielle.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        NappeLegend(Modifier.padding(top = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text("Échelle logarithmique", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = log, onCheckedChange = { log = it })
        }

        val colorOf = curves.associate { it.year to it.color }
        Text("Années remarquables", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        val dry = inter.driest
        val wet = inter.wettest
        if (dry == null || wet == null) {
            Text(
                HydroStats.INSUFFICIENT + " (moins de ${HydroStats.MIN_YEARS} années complètes).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Plus sèche" to dry, "Plus humide" to wet).forEach { (label, ry) ->
                    FilterChip(
                        selected = ry.year in a.selectedYears,
                        onClick = { onToggle(ry.year) },
                        label = { Text("$label : ${ry.year}") },
                    )
                }
            }
            Text(
                "Classement sur la moyenne annuelle des ${inter.completeYears.years} années complètes (${inter.completeYears.firstYear}–${inter.completeYears.lastYear}). " +
                    "Plus sèche : ${FrenchFormat.discharge(dry.annualMean)} m³/s · plus humide : ${FrenchFormat.discharge(wet.annualMean)} m³/s.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text("Années affichées (${a.selectedYears.size}/$MAX_YEARS_SHOWN)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            inter.years.forEach { y ->
                FilterChip(
                    selected = y in a.selectedYears,
                    onClick = { onToggle(y) },
                    label = { Text(y.toString(), color = colorOf[y]?.takeIf { y != a.currentYear } ?: Color.Unspecified) },
                )
            }
        }
        Text(
            "Valeurs de qualification « incorrecte » exclues ; les jours sans mesure ne sont pas tracés.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

private val dayFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRANCE)
private val MONTH_LETTERS = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")
private fun pct(x: Double?) = x?.let { "%.1f %%".format(Locale.FRANCE, it * 100) } ?: FrenchFormat.MISSING
private fun m3s(v: Double) = FrenchFormat.discharge(v) + " m³/s"

/** Volume lisible : m³, milliers ou millions de m³. */
private fun volume(m3: Double): String = when {
    m3 >= 1e6 -> FrenchFormat.number(m3 / 1e6, 2) + " million(s) de m³"
    m3 >= 1e3 -> FrenchFormat.number(m3 / 1e3, 1) + " millier(s) de m³"
    else -> FrenchFormat.number(m3, 0) + " m³"
}

@Composable
private fun ThresholdCard(a: AnalysesState, onQuery: (ThresholdQuery) -> Unit) {
    val q = a.query
    val sorted = remember(a.daily) { Interannual.usable(a.daily).map { it.value }.sorted() }
    if (sorted.isEmpty()) return
    var text by rememberSaveable { mutableStateOf(q.value?.let { FrenchFormat.discharge(it) } ?: "") }
    fun submit(next: ThresholdQuery) = onQuery(next)
    fun parsed() = text.replace(" ", "").replace("\u00A0", "").replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }

    SectionCard(
        "Seuils et épisodes",
        subtitle = "Jours au-dessus ou en dessous d'un débit, épisodes, saisons, évolution d'une année à l'autre",
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = q.above, onClick = { submit(q.copy(above = true)) }, label = { Text("Au-dessus (connexion, crue)") })
            FilterChip(selected = !q.above, onClick = { submit(q.copy(above = false)) }, label = { Text("En dessous (étiage)") })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Seuil (m³/s)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { submit(q.copy(value = parsed())) }, enabled = parsed() != null) { Text("Calculer") }
        }
        Text("Ou partir d'une valeur de la chronique :", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "Dépassé 10 % du temps" to Distributions.quantileSorted(sorted, 0.90),
                "Médiane" to Distributions.quantileSorted(sorted, 0.50),
                "Dépassé 90 % du temps" to Distributions.quantileSorted(sorted, 0.10),
            ).forEach { (label, v) ->
                FilterChip(
                    selected = q.value == v,
                    onClick = { text = FrenchFormat.discharge(v); submit(q.copy(value = v)) },
                    label = { Text("$label : ${m3s(v)}") },
                )
            }
        }
        val first = remember(a.daily) { Interannual.usable(a.daily).firstOrNull()?.day }
        val last = remember(a.daily) { Interannual.usable(a.daily).lastOrNull()?.day }
        var picking by remember { mutableStateOf(false) }
        Text("Période", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Du ${(q.from ?: first)?.format(dayFmt) ?: "début"} au ${(q.to ?: last)?.format(dayFmt) ?: "dernier jour mesuré"}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.OutlinedButton(onClick = { picking = true }) { Text("Choisir les dates") }
        }
        val maxY = last?.year ?: a.currentYear
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf<Pair<Int?, String>>(null to "Toute la chronique", maxY - 29 to "30 dernières années", maxY - 9 to "10 dernières années").forEach { (y, label) ->
                val f = y?.let { LocalDate.of(it, 1, 1) }?.takeIf { first == null || it.isAfter(first) }
                FilterChip(selected = q.from == f && q.to == null, onClick = { submit(q.copy(from = f, to = null)) }, label = { Text(label) })
            }
        }
        if (picking) {
            PeriodPickerDialog(
                initialFrom = q.from ?: first,
                initialTo = q.to ?: last,
                firstYear = first?.year ?: a.currentYear,
                lastYear = maxY,
                onDismiss = { picking = false },
                onPicked = { f, t ->
                    picking = false
                    submit(q.copy(from = f?.takeIf { first == null || it.isAfter(first) }, to = t?.takeIf { last == null || it.isBefore(last) }))
                },
            )
        }
        Text("Saison (mois retenus)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(selected = q.months == null, onClick = { submit(q.copy(months = null)) }, label = { Text("Toute l'année") })
            (1..12).forEach { m ->
                val on = q.months?.contains(m) == true
                FilterChip(
                    selected = on,
                    onClick = {
                        val cur = q.months ?: emptySet()
                        val next = if (on) cur - m else cur + m
                        submit(q.copy(months = next.takeIf { it.isNotEmpty() }))
                    },
                    label = { Text(MONTH_LETTERS[m - 1]) },
                )
            }
        }
        a.threshold?.takeIf { it.threshold == q.value }?.let { ThresholdResult(it) }
        Text(
            "Le dépassement d'un seuil à la station ne prouve pas à lui seul une connexion hydraulique réelle : elle dépend de la topographie, " +
                "des conditions hydrauliques locales et de la représentativité de la station. Seuls les jours mesurés comptent ; un jour manquant coupe un épisode.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun ThresholdResult(t: ThresholdAnalysis) {
    val word = if (t.above) "au-dessus" else "en dessous"
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    if (t.daysMeasured == 0) {
        Text("Aucun jour mesuré sur cette période et cette saison.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    KeyValue("Période analysée", "${t.firstDay?.format(dayFmt)} → ${t.lastDay?.format(dayFmt)}")
    KeyValue("Jours mesurés", FrenchFormat.number(t.daysMeasured.toDouble(), 0))
    KeyValue("Jours $word de ${m3s(t.threshold)}", "${FrenchFormat.number(t.daysMatching.toDouble(), 0)} (${pct(t.share)})")
    KeyValue("Nombre d'épisodes", FrenchFormat.number(t.episodes.size.toDouble(), 0))
    t.meanEpisodeDays?.let { KeyValue("Durée moyenne d'un épisode", FrenchFormat.number(it, 1) + " j") }
    t.longest?.let { KeyValue("Épisode le plus long", "${it.days} j, du ${it.start.format(dayFmt)} au ${it.end.format(dayFmt)}") }
    t.totalDeficitM3?.takeIf { it > 0 }?.let { tot ->
        val years = t.byYear.count { it.daysMeasured > 0 }
        KeyValue("Déficit total sous le seuil", volume(tot))
        if (years > 0) KeyValue("Déficit moyen par an", volume(tot / years))
    }

    Text("Part du temps $word du seuil, par mois", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
    BarChart(
        values = t.byMonth.map { it?.times(100) },
        labels = MONTH_LETTERS,
        valueFormatter = { FrenchFormat.number(it, 0) },
        height = 160.dp,
        description = "Part du temps $word du seuil, mois par mois, en pourcentage",
    )

    val recent = t.byYear.takeLast(30)
    if (recent.size >= 2) {
        Text("Jours $word du seuil, par année", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
        BarChart(
            values = recent.map { it.daysMatching.toDouble() },
            labels = recent.map { if (recent.size > 12) "’" + (it.year % 100).toString().padStart(2, '0') else it.year.toString() },
            valueFormatter = { FrenchFormat.number(it, 0) },
            height = 180.dp,
            description = "Nombre de jours $word du seuil pour chacune des ${recent.size} dernières années",
        )
        Text(
            "Une année incomplète (année en cours, lacunes de mesure) compte moins de jours mesurés : comparer avec prudence.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }

    if (t.episodes.isNotEmpty()) {
        val ranked = if (t.above) t.episodes.sortedWith(compareByDescending<fr.hydroscope.core.hydrology.ThresholdEpisode> { it.days }.thenByDescending { it.extreme })
        else t.episodes.sortedWith(compareByDescending<fr.hydroscope.core.hydrology.ThresholdEpisode> { it.deficitM3 ?: 0.0 })
        Text(
            if (t.above) "Épisodes les plus longs" else "Étiages les plus marqués (déficit)",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 10.dp),
        )
        TableRow(listOf("Début", "Durée", if (t.above) "Pic" else "Minimum"), header = true, weights = listOf(1.4f, 0.8f, 1.2f))
        ranked.take(10).forEach { e ->
            TableRow(listOf(e.start.format(dayFmt), "${e.days} j", m3s(e.extreme)), weights = listOf(1.4f, 0.8f, 1.2f))
        }
    }
}

private val MONTH_SHORT = listOf("janv", "févr", "mars", "avr", "mai", "juin", "juil", "août", "sept", "oct", "nov", "déc")

@Composable
private fun CalendarCard(a: AnalysesState) {
    val inter = a.inter ?: return
    var multi by rememberSaveable { mutableStateOf(false) }
    var year by rememberSaveable { mutableStateOf(inter.years.firstOrNull() ?: a.currentYear) }
    var allYears by rememberSaveable { mutableStateOf(false) }
    val t = a.threshold?.takeIf { it.threshold == a.query.value }
    SectionCard(
        "Calendrier hydrologique",
        subtitle = "Chaque case colorée selon le débit comparé aux autres années à la même période",
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = !multi, onClick = { multi = false }, label = { Text("Une année, jour par jour") })
            FilterChip(selected = multi, onClick = { multi = true }, label = { Text("Toutes les années, par mois") })
        }
        if (!multi) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                inter.years.forEach { y -> FilterChip(selected = y == year, onClick = { year = y }, label = { Text(y.toString()) }) }
            }
            val days = remember(a.daily, inter, year) { HydroCalendar.year(a.daily, inter.envelope, year) }
            DayCalendar(days, t)
            if (t != null) {
                Text(
                    "Point : jour ${if (t.above) "au-dessus" else "en dessous"} du seuil de ${FrenchFormat.discharge(t.threshold)} m³/s choisi plus haut.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        } else {
            val grid = remember(a.daily) { HydroCalendar.months(a.daily) }
            val years = grid.keys.sortedDescending().let { if (allYears) it else it.take(40) }
            MonthGrid(years.associateWith { grid.getValue(it) })
            if (grid.size > 40) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Afficher les ${grid.size} années", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = allYears, onCheckedChange = { allYears = it })
                }
            }
            Text(
                "Mois classé selon le rang de son débit moyen parmi le même mois des autres années (au moins ${HydroStats.MIN_YEARS} années, mois mesuré à 80 % au moins).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        NappeLegend(Modifier.padding(top = 6.dp))
        Text(
            "Case vide : pas de mesure, ou pas assez d'années pour comparer. Ce n'est pas une vigilance officielle.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun DayCalendar(days: List<fr.hydroscope.core.hydrology.CalendarDay>, t: ThresholdAnalysis?) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val dot = MaterialTheme.colorScheme.onSurface
    fun hit(v: Double?) = t != null && v != null && (if (t.above) v > t.threshold else v < t.threshold)
    Canvas(
        Modifier.fillMaxWidth().height((12 * 15 + 4).dp)
            .semantics { contentDescription = "Calendrier jour par jour, coloré selon le débit comparé aux autres années" },
    ) {
        val left = 30.dp.toPx()
        val cell = (size.width - left) / 31f
        val rowH = 15.dp.toPx()
        days.forEach { d ->
            val x = left + (d.day.dayOfMonth - 1) * cell
            val y = (d.day.monthValue - 1) * rowH
            val col = d.cls?.let { NappeColors.of(it) } ?: empty
            drawRoundRect(col, Offset(x + 0.5f, y + 1f), Size(cell - 1f, rowH - 2f), CornerRadius(2.dp.toPx()))
            if (hit(d.value)) drawCircle(dot, minOf(cell, rowH) * 0.18f, Offset(x + cell / 2, y + rowH / 2))
        }
        MONTH_SHORT.forEachIndexed { i, m ->
            val tl = measurer.measure(m, style)
            drawText(tl, topLeft = Offset(0f, i * rowH + (rowH - tl.size.height) / 2))
        }
    }
}

@Composable
private fun MonthGrid(rows: Map<Int, List<fr.hydroscope.core.hydrology.NappeClass?>>) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val years = rows.keys.toList()
    Canvas(
        Modifier.fillMaxWidth().height((years.size * 12 + 16).dp)
            .semantics { contentDescription = "Calendrier pluriannuel : une ligne par année, une case par mois" },
    ) {
        val left = 34.dp.toPx()
        val top = 14.dp.toPx()
        val cell = (size.width - left) / 12f
        val rowH = 12.dp.toPx()
        MONTH_LETTERS.forEachIndexed { i, m ->
            val tl = measurer.measure(m, style)
            drawText(tl, topLeft = Offset(left + i * cell + (cell - tl.size.width) / 2, 0f))
        }
        years.forEachIndexed { r, y ->
            val yy = top + r * rowH
            rows.getValue(y).forEachIndexed { m, c ->
                drawRoundRect(c?.let { NappeColors.of(it) } ?: empty, Offset(left + m * cell + 0.5f, yy + 1f), Size(cell - 1f, rowH - 2f), CornerRadius(2.dp.toPx()))
            }
            if (r % 5 == 0 || years.size <= 15) {
                val tl = measurer.measure(y.toString(), style)
                drawText(tl, topLeft = Offset(0f, yy + (rowH - tl.size.height) / 2))
            }
        }
    }
}

private val UTC = java.time.ZoneOffset.UTC

/** Choix libre d'une période sur calendrier (Material 3). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PeriodPickerDialog(
    initialFrom: LocalDate?,
    initialTo: LocalDate?,
    firstYear: Int,
    lastYear: Int,
    onDismiss: () -> Unit,
    onPicked: (LocalDate?, LocalDate?) -> Unit,
) {
    val state = androidx.compose.material3.rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialFrom?.atStartOfDay(UTC)?.toInstant()?.toEpochMilli(),
        initialSelectedEndDateMillis = initialTo?.atStartOfDay(UTC)?.toInstant()?.toEpochMilli(),
        yearRange = firstYear..lastYear,
    )
    fun toDate(ms: Long?) = ms?.let { java.time.Instant.ofEpochMilli(it).atZone(UTC).toLocalDate() }
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = { onPicked(toDate(state.selectedStartDateMillis), toDate(state.selectedEndDateMillis ?: state.selectedStartDateMillis)) },
                enabled = state.selectedStartDateMillis != null,
            ) { Text("Valider") }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Annuler") } },
    ) {
        androidx.compose.material3.DateRangePicker(
            state = state,
            title = { Text("Période analysée", modifier = Modifier.padding(start = 24.dp, top = 16.dp)) },
            modifier = Modifier.weight(1f),
        )
    }
}
