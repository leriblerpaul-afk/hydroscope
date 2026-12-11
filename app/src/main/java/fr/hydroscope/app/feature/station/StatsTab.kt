package fr.hydroscope.app.feature.station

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.data.StationStats
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.designsystem.FlowStatePill
import fr.hydroscope.core.designsystem.KeyValue
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.TableRow
import fr.hydroscope.core.designsystem.charts.BarChart
import fr.hydroscope.core.designsystem.charts.LineChart
import fr.hydroscope.core.designsystem.charts.LinearAxis
import fr.hydroscope.core.designsystem.charts.RefLine
import fr.hydroscope.core.designsystem.charts.XY
import fr.hydroscope.core.hydrology.DischargeStats
import fr.hydroscope.core.hydrology.DurationStats
import fr.hydroscope.core.hydrology.FloodStats
import fr.hydroscope.core.hydrology.FlowState
import fr.hydroscope.core.hydrology.HeightStats
import fr.hydroscope.core.hydrology.HydroStats
import fr.hydroscope.core.hydrology.ReturnValue
import java.time.LocalDate
import java.util.Locale

private fun pct(x: Double) = "%.0f %%".format(Locale.FRANCE, x * 100)
private fun q(v: Double?) = v?.let { FrenchFormat.discharge(it) } ?: FrenchFormat.MISSING

@Composable
internal fun StatsTab(vm: StationViewModel, state: StationUiState, flowState: FlowState?) {
    val s by vm.stats.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        s.loading?.let {
            Column(Modifier.padding(16.dp)) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                Text(
                    "La première fois, toute la chronique (parfois plus d'un siècle de données) est téléchargée : comptez de quelques secondes à une minute.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        s.error?.let {
            Column(Modifier.padding(16.dp)) {
                Text(it, color = EtatColors.Critique.readable(), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { vm.loadStats() }, modifier = Modifier.padding(top = 8.dp)) { Text("Réessayer") }
            }
        }
        if (s.noData && s.loading == null) {
            SectionCard("Statistiques") {
                Text(
                    "Aucune chronique de débits ou de hauteurs n'est publiée par Hub'Eau pour cette station : pas de statistique calculable.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        when (val st = s.stats) {
            is StationStats.Discharge -> DischargeContent(st.stats, s, state.discharge?.latest?.value, flowState, state)
            is StationStats.Height -> HeightContent(st.stats)
            null -> {}
        }
        s.stats?.let { st ->
            Text(
                "Statistiques calculées par HydroScope à partir des données Hub'Eau le ${FrenchDates.dateTime(st.computedAt, state.zone)} ; " +
                    "elles peuvent différer légèrement des valeurs officielles de l'Hydroportail. Valeurs de qualification « incorrecte » exclues.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
            OutlinedButton(onClick = { vm.loadStats(force = true) }, enabled = s.loading == null, modifier = Modifier.padding(horizontal = 16.dp)) {
                Icon(Icons.Outlined.Refresh, null)
                Text("  Recalculer")
            }
        }
        Spacer(Modifier.height(32.dp).navigationBarsPadding())
    }
}

@Composable
private fun DischargeContent(d: DischargeStats, s: StatsState, current: Double?, state: FlowState?, ui: StationUiState) {
    SectionCard("Situation actuelle") {
        if (current == null) {
            Text("Pas de mesure de débit récente.", style = MaterialTheme.typography.bodyMedium)
        } else {
            Row {
                Text(
                    "${FrenchFormat.discharge(current)} m³/s",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                state?.let { FlowStatePill(it) }
            }
            s.situation?.let { sit ->
                Spacer(Modifier.height(6.dp))
                Text("Ce débit est dépassé ${pct(sit.exceedanceGlobal)} du temps.", style = MaterialTheme.typography.bodyLarge)
                sit.exceedanceSeason?.let {
                    val today = LocalDate.now(ui.zone)
                    Text(
                        "À cette saison (±15 jours autour du ${today.dayOfMonth} ${FrenchDates.monthName(today.monthValue)}), il est dépassé ${pct(it)} du temps.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                sit.ratioToModule?.let {
                    Text(
                        "Soit ${"%.2f".format(Locale.FRANCE, it).trimEnd('0').trimEnd(',')} × le module.",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
            state?.let {
                Text(
                    "${it.description} Repère statistique calculé par HydroScope, pas une vigilance officielle.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }

    SectionCard("Valeurs caractéristiques", subtitle = "Années complètes : ${d.period.label}") {
        TableRow(listOf("", "m³/s"), header = true)
        HorizontalDivider()
        TableRow(listOf("Module (moyen interannuel)", q(d.module)))
        d.lowFlow?.let { lf ->
            TableRow(listOf("QMNA2 (médian)", q(lf.qmna2)))
            TableRow(listOf("QMNA5 (quinquennal sec)", q(lf.qmna5)))
            lf.vcn3.forEach { TableRow(listOf("VCN3 – ${it.period} ans", q(it.value))) }
            lf.vcn10.forEach { TableRow(listOf("VCN10 – ${it.period} ans", q(it.value))) }
            Text(
                "Étiage : QMNA ajusté par une loi log-normale (Galton) sur ${lf.period.label}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (d.period.years < 5) {
            Text(
                "Moins de 5 années complètes : les lois statistiques ne sont pas ajustées (valeurs « — »).",
                style = MaterialTheme.typography.bodySmall,
                color = EtatColors.Basses.readable(),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }

    FloodStatsCard(d.floodDaily, d.floodInstant)

    if (d.monthlyMeans.any { it != null }) {
        SectionCard("Débits mensuels moyens", subtitle = "Moyennes interannuelles (m³/s) – mois en cours en couleur") {
            BarChart(
                values = d.monthlyMeans,
                labels = MONTH_INITIALS,
                valueFormatter = { FrenchFormat.discharge(it) },
                highlight = LocalDate.now(ui.zone).monthValue - 1,
                description = "Débits mensuels moyens interannuels",
            )
        }
    }

    d.duration?.let { DurationCard(it, "Débits classés", "m³/s", FrenchFormat::discharge, current) }

    SectionCard("Chronique utilisée", subtitle = "Débits moyens journaliers (QmnJ)") {
        KeyValue("Du", d.firstDate?.let { FrenchDates.day(it) } ?: FrenchFormat.MISSING)
        KeyValue("Au", d.lastDate?.let { FrenchDates.day(it) } ?: FrenchFormat.MISSING)
        KeyValue("Valeurs journalières", "${d.valueCount}")
        d.validatedShare?.let { KeyValue("Valeurs validées", "${FrenchFormat.number(it * 100, 0)} %") }
        KeyValue("Années complètes (≤ 10 % de lacunes)", d.period.label)
    }
}

@Composable
private fun FloodStatsCard(daily: FloodStats?, inst: FloodStats?) {
    if (daily == null && inst == null) return
    val period = (inst ?: daily)?.period ?: return
    SectionCard("Crues", subtitle = "Ajustement de Gumbel (L-moments), intervalle de confiance à 95 % · ${period.label}") {
        val hasInst = inst != null && inst.quantiles.isNotEmpty()
        val hasDaily = daily != null && daily.quantiles.isNotEmpty()
        if (!hasInst && !hasDaily) {
            Text("Moins de 5 maxima annuels : ajustement impossible.", style = MaterialTheme.typography.bodySmall)
        } else {
            TableRow(
                buildList {
                    add("Période de retour")
                    if (hasInst) add("Instantané")
                    if (hasDaily) add("Journalier")
                },
                header = true,
            )
            HorizontalDivider()
            var anyExtrapolated = false
            HydroStats.RETURN_PERIODS.forEach { t ->
                val i = inst?.quantiles?.firstOrNull { it.period == t }
                val j = daily?.quantiles?.firstOrNull { it.period == t }
                val extrapolated = i?.extrapolated == true || j?.extrapolated == true
                if (extrapolated) anyExtrapolated = true
                TableRow(
                    buildList {
                        add("$t ans" + if (extrapolated) " ⚠" else "")
                        if (hasInst) add(fmtReturn(i))
                        if (hasDaily) add(fmtReturn(j))
                    },
                )
            }
            if (anyExtrapolated) {
                Text(
                    "⚠ Extrapolation : période de retour supérieure à deux fois la longueur de la chronique.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EtatColors.Basses.readable(),
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        inst?.annualMax?.maxByOrNull { it.value }?.let { KeyValue("Plus fort maximum annuel instantané", "${q(it.value)} m³/s (${it.key})") }
        daily?.annualMax?.maxByOrNull { it.value }?.let { KeyValue("Plus fort débit journalier", "${q(it.value)} m³/s (${it.key})") }
        if (inst == null) {
            Text(
                "Maxima instantanés (QIXnJ) non publiés pour ce site : seules les crues journalières sont ajustées.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun fmtReturn(r: ReturnValue?): String {
    if (r == null) return FrenchFormat.MISSING
    val lo = r.low
    val hi = r.high
    val ic = if (lo != null && hi != null) "\n[${FrenchFormat.discharge(lo)} – ${FrenchFormat.discharge(hi)}]" else ""
    return FrenchFormat.discharge(r.value) + ic
}

@Composable
private fun DurationCard(d: DurationStats, title: String, unit: String, fmt: (Double) -> String, current: Double?) {
    SectionCard(title, subtitle = "Valeur dépassée x % du temps · ${d.count} valeurs journalières") {
        TableRow(listOf("Dépassé", unit), header = true)
        HorizontalDivider()
        d.table.forEach { (p, v) -> TableRow(listOf(if (p == 50) "50 % (médiane)" else "$p % du temps", fmt(v))) }
        Spacer(Modifier.height(8.dp))
        LineChart(
            points = d.curve.map { XY(it.first, it.second) },
            xAxis = LinearAxis(label = { "${it.toInt()} %" }, tooltipLabel = { "dépassé ${it.toInt()} % du temps" }),
            yFormatter = fmt,
            unit = unit,
            logY = true,
            zoomable = false,
            height = 220.dp,
            refLines = listOfNotNull(current?.let { RefLine("Actuel", it, EtatColors.Crue) }),
            description = "Courbe des valeurs classées",
        )
    }
}

@Composable
private fun HeightContent(h: HeightStats) {
    SectionCard("Hauteurs", subtitle = "Station de hauteur – pas de débit publié") {
        val maxValue = h.maxValue
        if (maxValue == null) {
            Text("Aucune donnée de hauteur élaborée disponible pour cette station.", style = MaterialTheme.typography.bodyMedium)
            return@SectionCard
        }
        KeyValue("Chronique", "${h.firstDate?.let { FrenchDates.day(it) }} → ${h.lastDate?.let { FrenchDates.day(it) }}")
        KeyValue("Années complètes", h.period.label)
        KeyValue("Plus haute valeur", "${FrenchFormat.height(maxValue)} m (${h.maxDate?.let { FrenchDates.day(it) }})")
        h.meanAnnualMax?.let { KeyValue("Moyenne des maxima annuels", "${FrenchFormat.height(it)} m") }
    }
    if (h.annualMax.isNotEmpty()) {
        SectionCard("Maxima annuels (HIXnJ)") {
            LineChart(
                points = h.annualMax.map { XY(it.key.toDouble(), it.value) },
                xAxis = LinearAxis(label = { it.toInt().toString() }),
                yFormatter = FrenchFormat::height,
                unit = "m",
                height = 200.dp,
                description = "Maxima annuels de hauteur",
            )
        }
    }
    h.duration?.let { DurationCard(it, "Hauteurs classées (max journaliers)", "m", FrenchFormat::height, null) }
}
