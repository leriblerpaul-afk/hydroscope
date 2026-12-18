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

/** Valeur réservée : jamais une fausse valeur, seulement la mention de l'accès Premium. */
private const val LOCKED = "🔒 Premium"

private fun pct(x: Double) = "%.0f %%".format(fr.hydroscope.core.model.i18n.Lang.locale, x * 100)
private fun q(v: Double?) = v?.let { FrenchFormat.discharge(it) } ?: FrenchFormat.MISSING

/** Valeur statistique non produite faute de chronique suffisante (§ 19). */
private fun qs(v: Double?) = v?.let { FrenchFormat.discharge(it) } ?: HydroStats.INSUFFICIENT

@Composable
internal fun StatsTab(vm: StationViewModel, state: StationUiState, flowState: FlowState?) {
    val s by vm.stats.collectAsStateWithLifecycle()
    val entitlement by fr.hydroscope.app.ui.LocalAppContainer.current.premium.entitlement.collectAsStateWithLifecycle()
    // Statistiques avancées (§ 18) : calculées sur toute la chronique, affichées avec Premium.
    val adv = entitlement.allows(fr.hydroscope.core.model.premium.PremiumFeature.ADVANCED_HYDRO_STATS)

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
            is StationStats.Discharge -> DischargeContent(st.stats, s, state.discharge?.latest?.value, flowState, state, adv)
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
private fun DischargeContent(d: DischargeStats, s: StatsState, current: Double?, state: FlowState?, ui: StationUiState, adv: Boolean) {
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
            if (s.situation == null && s.loading == null) {
                Text(
                    "Situation saisonnière : ${HydroStats.INSUFFICIENT.lowercase()} (moins de ${HydroStats.MIN_YEARS} années complètes).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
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
                        "Soit ${"%.2f".format(fr.hydroscope.core.model.i18n.Lang.locale, it).trimEnd('0').trimEnd(',')} × le module.",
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
        TableRow(listOf("Module (moyen interannuel)", qs(d.module)))
        d.lowFlow?.let { lf ->
            TableRow(listOf("QMNA2 (médian)", qs(lf.qmna2)))
            if (adv) {
                TableRow(listOf("QMNA5 (quinquennal sec)", qs(lf.qmna5)))
                listOf(2, 5).forEach { t -> TableRow(listOf("VCN3 – $t ans", qs(lf.vcn3.firstOrNull { it.period == t }?.value))) }
                listOf(2, 5).forEach { t -> TableRow(listOf("VCN10 – $t ans", qs(lf.vcn10.firstOrNull { it.period == t }?.value))) }
            } else {
                TableRow(listOf("QMNA5, VCN3, VCN10", LOCKED))
            }
            Text(
                "Étiage : QMNA ajusté par une loi log-normale (Galton) sur ${lf.period.label}. " +
                    "Minimum ${HydroStats.MIN_YEARS} années pour les valeurs biennales, ${HydroStats.MIN_YEARS_RARE} pour les valeurs quinquennales.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (!adv && d.lowFlow != null) {
            fr.hydroscope.app.feature.premium.PremiumHint(
                "Débits d'étiage de référence (QMNA5, VCN3, VCN10) avec HydroScope Premium.",
                fr.hydroscope.app.premium.LimitPrompt.ADVANCED_STATS,
                Modifier.padding(top = 4.dp),
            )
        }
        if (d.period.years < 5) {
            Text(
                "Moins de ${HydroStats.MIN_YEARS} années complètes : module, débits caractéristiques, moyennes mensuelles, " +
                    "débits classés et situation saisonnière ne sont pas calculés (${HydroStats.INSUFFICIENT.lowercase()}).",
                style = MaterialTheme.typography.bodySmall,
                color = EtatColors.Basses.readable(),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }

    FloodStatsCard(d.floodDaily, d.floodInstant, adv)

    if (d.monthlyMeans.any { it != null } && !adv) {
        SectionCard("Débits mensuels moyens et débits classés") {
            fr.hydroscope.app.feature.premium.PremiumHint(
                "Moyennes mensuelles interannuelles détaillées et courbe des débits classés avec HydroScope Premium.",
                fr.hydroscope.app.premium.LimitPrompt.ADVANCED_STATS,
            )
        }
    }
    if (d.monthlyMeans.any { it != null } && adv) {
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

    if (adv) {
        val dur = d.duration
        if (dur != null) {
            DurationCard(dur, "Débits classés", "m³/s", FrenchFormat::discharge, current)
        } else {
            SectionCard("Débits classés") { Text(HydroStats.INSUFFICIENT + " (moins de ${HydroStats.MIN_YEARS} années complètes).", style = MaterialTheme.typography.bodyMedium) }
        }
        if (d.monthlyMeans.all { it == null }) {
            SectionCard("Débits mensuels moyens") { Text(HydroStats.INSUFFICIENT + " (moins de ${HydroStats.MIN_YEARS} années complètes).", style = MaterialTheme.typography.bodyMedium) }
        }
    }

    SectionCard("Chronique utilisée", subtitle = "Débits moyens journaliers (QmnJ)") {
        KeyValue("Du", d.firstDate?.let { FrenchDates.day(it) } ?: FrenchFormat.MISSING)
        KeyValue("Au", d.lastDate?.let { FrenchDates.day(it) } ?: FrenchFormat.MISSING)
        KeyValue("Valeurs journalières", "${d.valueCount}")
        d.validatedShare?.let { KeyValue("Valeurs validées", "${FrenchFormat.number(it * 100, 0)} %") }
        KeyValue("Années complètes (≤ 10 % de lacunes)", d.period.label)
    }
}

@Composable
private fun FloodStatsCard(daily: FloodStats?, inst: FloodStats?, adv: Boolean) {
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
                if (extrapolated && (adv || t <= 2)) anyExtrapolated = true
                // Version gratuite : crue biennale (Q2) ; périodes de retour supérieures avec Premium.
                val locked = !adv && t > 2
                TableRow(
                    buildList {
                        add("$t ans" + if (extrapolated && !locked) " ⚠" else "")
                        if (hasInst) add(if (locked) LOCKED else fmtReturn(i))
                        if (hasDaily) add(if (locked) LOCKED else fmtReturn(j))
                    },
                )
            }
            if (!adv) {
                fr.hydroscope.app.feature.premium.PremiumHint(
                    "Crues de période de retour 5 à 50 ans avec HydroScope Premium.",
                    fr.hydroscope.app.premium.LimitPrompt.ADVANCED_STATS,
                    Modifier.padding(top = 4.dp),
                )
            }
            Text(
                "Périodes de retour limitées à deux fois le nombre d'années de la chronique (${period.years} ans) : " +
                    "au-delà, « ${HydroStats.INSUFFICIENT} ».",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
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
    if (r == null) return HydroStats.INSUFFICIENT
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
