package fr.hydroscope.app.feature.station

import fr.hydroscope.core.model.i18n.tr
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
                    tr("La première fois, toute la chronique (parfois plus d'un siècle de données) est téléchargée : comptez de quelques secondes à une minute.", "The first time, the whole record (sometimes more than a century of data) is downloaded: allow from a few seconds to a minute."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        s.error?.let {
            Column(Modifier.padding(16.dp)) {
                Text(it, color = EtatColors.Critique.readable(), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { vm.loadStats() }, modifier = Modifier.padding(top = 8.dp)) { Text(tr("Réessayer", "Retry")) }
            }
        }
        if (s.noData && s.loading == null) {
            SectionCard(tr("Statistiques", "Statistics")) {
                Text(
                    tr("Aucune chronique de débits ou de hauteurs n'est publiée par Hub'Eau pour cette station : pas de statistique calculable.", "Hub'Eau publishes no flow or level record for this station: no statistic can be calculated."),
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
                tr("Statistiques calculées par HydroScope à partir des données Hub'Eau le ${FrenchDates.dateTime(st.computedAt, state.zone)} ; ", "Statistics calculated by HydroScope from Hub'Eau data on ${FrenchDates.dateTime(st.computedAt, state.zone)}; ") +
                    tr("elles peuvent différer légèrement des valeurs officielles de l'Hydroportail. Valeurs de qualification « incorrecte » exclues.", "they may differ slightly from the official Hydroportail values. Values qualified as “incorrect” are excluded."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
            OutlinedButton(onClick = { vm.loadStats(force = true) }, enabled = s.loading == null, modifier = Modifier.padding(horizontal = 16.dp)) {
                Icon(Icons.Outlined.Refresh, null)
                Text(tr("  Recalculer", "  Recalculate"))
            }
        }
        Spacer(Modifier.height(32.dp).navigationBarsPadding())
    }
}

@Composable
private fun DischargeContent(d: DischargeStats, s: StatsState, current: Double?, state: FlowState?, ui: StationUiState, adv: Boolean) {
    SectionCard(tr("Situation actuelle", "Current situation")) {
        if (current == null) {
            Text(tr("Pas de mesure de débit récente.", "No recent flow measurement."), style = MaterialTheme.typography.bodyMedium)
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
                    tr("Situation saisonnière : ${HydroStats.INSUFFICIENT.lowercase()} (moins de ${HydroStats.MIN_YEARS} années complètes).", "Seasonal situation: ${HydroStats.INSUFFICIENT.lowercase()} (fewer than ${HydroStats.MIN_YEARS} complete years)."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            s.situation?.let { sit ->
                Spacer(Modifier.height(6.dp))
                Text(tr("Ce débit est dépassé ${pct(sit.exceedanceGlobal)} du temps.", "This flow is exceeded ${pct(sit.exceedanceGlobal)} of the time."), style = MaterialTheme.typography.bodyLarge)
                sit.exceedanceSeason?.let {
                    val today = LocalDate.now(ui.zone)
                    Text(
                        tr("À cette saison (±15 jours autour du ${today.dayOfMonth} ${FrenchDates.monthName(today.monthValue)}), il est dépassé ${pct(it)} du temps.", "At this season (±15 days around ${today.dayOfMonth} ${FrenchDates.monthName(today.monthValue)}), it is exceeded ${pct(it)} of the time."),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                sit.ratioToModule?.let {
                    Text(
                        tr("Soit ${"%.2f".format(fr.hydroscope.core.model.i18n.Lang.locale, it).trimEnd('0').trimEnd(',', '.')} × le module.", "That is ${"%.2f".format(fr.hydroscope.core.model.i18n.Lang.locale, it).trimEnd('0').trimEnd(',', '.')} × the mean annual flow."),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
            state?.let {
                Text(
                    tr("${it.description} Repère statistique calculé par HydroScope, pas une vigilance officielle.", "${it.description} Statistical benchmark calculated by HydroScope, not an official warning."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }

    SectionCard(tr("Valeurs caractéristiques", "Characteristic values"), subtitle = tr("Années complètes : ${d.period.label}", "Complete years: ${d.period.label}")) {
        TableRow(listOf("", "m³/s"), header = true)
        HorizontalDivider()
        TableRow(listOf(tr("Module (moyen interannuel)", "Mean annual flow (interannual)"), qs(d.module)))
        d.lowFlow?.let { lf ->
            TableRow(listOf(tr("QMNA2 (médian)", "QMNA2 (median)"), qs(lf.qmna2)))
            if (adv) {
                TableRow(listOf(tr("QMNA5 (quinquennal sec)", "QMNA5 (5-year dry)"), qs(lf.qmna5)))
                listOf(2, 5).forEach { t -> TableRow(listOf(tr("VCN3 – $t ans", "VCN3 – $t years"), qs(lf.vcn3.firstOrNull { it.period == t }?.value))) }
                listOf(2, 5).forEach { t -> TableRow(listOf(tr("VCN10 – $t ans", "VCN10 – $t years"), qs(lf.vcn10.firstOrNull { it.period == t }?.value))) }
            } else {
                TableRow(listOf("QMNA5, VCN3, VCN10", LOCKED))
            }
            Text(
                tr("Étiage : QMNA ajusté par une loi log-normale (Galton) sur ${lf.period.label}. ", "Low flow: QMNA fitted with a log-normal (Galton) distribution over ${lf.period.label}. ") +
                    tr("Minimum ${HydroStats.MIN_YEARS} années pour les valeurs biennales, ${HydroStats.MIN_YEARS_RARE} pour les valeurs quinquennales.", "Minimum ${HydroStats.MIN_YEARS} years for 2-year values, ${HydroStats.MIN_YEARS_RARE} for 5-year values."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (!adv && d.lowFlow != null) {
            fr.hydroscope.app.feature.premium.PremiumHint(
                tr("Débits d'étiage de référence (QMNA5, VCN3, VCN10) avec HydroScope Premium.", "Reference low flows (QMNA5, VCN3, VCN10) with HydroScope Premium."),
                fr.hydroscope.app.premium.LimitPrompt.ADVANCED_STATS,
                Modifier.padding(top = 4.dp),
            )
        }
        if (d.period.years < 5) {
            Text(
                tr("Moins de ${HydroStats.MIN_YEARS} années complètes : module, débits caractéristiques, moyennes mensuelles, ", "Fewer than ${HydroStats.MIN_YEARS} complete years: mean annual flow, characteristic flows, monthly means, ") +
                    tr("débits classés et situation saisonnière ne sont pas calculés (${HydroStats.INSUFFICIENT.lowercase()}).", "flow duration curve and seasonal situation are not calculated (${HydroStats.INSUFFICIENT.lowercase()})."),
                style = MaterialTheme.typography.bodySmall,
                color = EtatColors.Basses.readable(),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }

    FloodStatsCard(d.floodDaily, d.floodInstant, adv)

    if (d.monthlyMeans.any { it != null } && !adv) {
        SectionCard(tr("Débits mensuels moyens et débits classés", "Mean monthly flows and flow duration curve")) {
            fr.hydroscope.app.feature.premium.PremiumHint(
                tr("Moyennes mensuelles interannuelles détaillées et courbe des débits classés avec HydroScope Premium.", "Detailed interannual monthly means and flow duration curve with HydroScope Premium."),
                fr.hydroscope.app.premium.LimitPrompt.ADVANCED_STATS,
            )
        }
    }
    if (d.monthlyMeans.any { it != null } && adv) {
        SectionCard(tr("Débits mensuels moyens", "Mean monthly flows"), subtitle = tr("Moyennes interannuelles (m³/s) – mois en cours en couleur", "Interannual means (m³/s) – current month in colour")) {
            BarChart(
                values = d.monthlyMeans,
                labels = MONTH_INITIALS,
                valueFormatter = { FrenchFormat.discharge(it) },
                highlight = LocalDate.now(ui.zone).monthValue - 1,
                description = tr("Débits mensuels moyens interannuels", "Interannual mean monthly flows"),
            )
        }
    }

    if (adv) {
        val dur = d.duration
        if (dur != null) {
            DurationCard(dur, tr("Débits classés", "Flow duration curve"), "m³/s", FrenchFormat::discharge, current)
        } else {
            SectionCard(tr("Débits classés", "Flow duration curve")) { Text(HydroStats.INSUFFICIENT + tr(" (moins de ${HydroStats.MIN_YEARS} années complètes).", " (fewer than ${HydroStats.MIN_YEARS} complete years)."), style = MaterialTheme.typography.bodyMedium) }
        }
        if (d.monthlyMeans.all { it == null }) {
            SectionCard(tr("Débits mensuels moyens", "Mean monthly flows")) { Text(HydroStats.INSUFFICIENT + tr(" (moins de ${HydroStats.MIN_YEARS} années complètes).", " (fewer than ${HydroStats.MIN_YEARS} complete years)."), style = MaterialTheme.typography.bodyMedium) }
        }
    }

    SectionCard(tr("Chronique utilisée", "Record used"), subtitle = tr("Débits moyens journaliers (QmnJ)", "Daily mean flows (QmnJ)")) {
        KeyValue("Du", d.firstDate?.let { FrenchDates.day(it) } ?: FrenchFormat.MISSING)
        KeyValue("Au", d.lastDate?.let { FrenchDates.day(it) } ?: FrenchFormat.MISSING)
        KeyValue(tr("Valeurs journalières", "Daily values"), "${d.valueCount}")
        d.validatedShare?.let { KeyValue(tr("Valeurs validées", "Validated values"), "${FrenchFormat.number(it * 100, 0)} %") }
        KeyValue(tr("Années complètes (≤ 10 % de lacunes)", "Complete years (≤ 10% gaps)"), d.period.label)
    }
}

@Composable
private fun FloodStatsCard(daily: FloodStats?, inst: FloodStats?, adv: Boolean) {
    if (daily == null && inst == null) return
    val period = (inst ?: daily)?.period ?: return
    SectionCard(tr("Crues", "Floods"), subtitle = tr("Ajustement de Gumbel (L-moments), intervalle de confiance à 95 % · ${period.label}", "Gumbel fit (L-moments), 95% confidence interval · ${period.label}")) {
        val hasInst = inst != null && inst.quantiles.isNotEmpty()
        val hasDaily = daily != null && daily.quantiles.isNotEmpty()
        if (!hasInst && !hasDaily) {
            Text(tr("Moins de 5 maxima annuels : ajustement impossible.", "Fewer than 5 annual maxima: fit impossible."), style = MaterialTheme.typography.bodySmall)
        } else {
            TableRow(
                buildList {
                    add(tr("Période de retour", "Return period"))
                    if (hasInst) add(tr("Instantané", "Instantaneous"))
                    if (hasDaily) add(tr("Journalier", "Daily"))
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
                        add(tr("$t ans", "$t years") + if (extrapolated && !locked) " ⚠" else "")
                        if (hasInst) add(if (locked) LOCKED else fmtReturn(i))
                        if (hasDaily) add(if (locked) LOCKED else fmtReturn(j))
                    },
                )
            }
            if (!adv) {
                fr.hydroscope.app.feature.premium.PremiumHint(
                    tr("Crues de période de retour 5 à 50 ans avec HydroScope Premium.", "Floods with a 5 to 50-year return period with HydroScope Premium."),
                    fr.hydroscope.app.premium.LimitPrompt.ADVANCED_STATS,
                    Modifier.padding(top = 4.dp),
                )
            }
            Text(
                tr("Périodes de retour limitées à deux fois le nombre d'années de la chronique (${period.years} ans) : ", "Return periods limited to twice the number of years in the record (${period.years} years): ") +
                    tr("au-delà, « ${HydroStats.INSUFFICIENT} ».", "beyond that, “${HydroStats.INSUFFICIENT}”."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (anyExtrapolated) {
                Text(
                    tr("⚠ Extrapolation : période de retour supérieure à deux fois la longueur de la chronique.", "⚠ Extrapolation: return period longer than twice the length of the record."),
                    style = MaterialTheme.typography.bodySmall,
                    color = EtatColors.Basses.readable(),
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        inst?.annualMax?.maxByOrNull { it.value }?.let { KeyValue(tr("Plus fort maximum annuel instantané", "Highest instantaneous annual maximum"), "${q(it.value)} m³/s (${it.key})") }
        daily?.annualMax?.maxByOrNull { it.value }?.let { KeyValue(tr("Plus fort débit journalier", "Highest daily flow"), "${q(it.value)} m³/s (${it.key})") }
        if (inst == null) {
            Text(
                tr("Maxima instantanés (QIXnJ) non publiés pour ce site : seules les crues journalières sont ajustées.", "Instantaneous maxima (QIXnJ) not published for this site: only daily floods are fitted."),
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
    SectionCard(title, subtitle = tr("Valeur dépassée x % du temps · ${d.count} valeurs journalières", "Value exceeded x% of the time · ${d.count} daily values")) {
        TableRow(listOf(tr("Dépassé", "Exceeded"), unit), header = true)
        HorizontalDivider()
        d.table.forEach { (p, v) -> TableRow(listOf(if (p == 50) tr("50 % (médiane)", "50% (median)") else tr("$p % du temps", "$p% of the time"), fmt(v))) }
        Spacer(Modifier.height(8.dp))
        LineChart(
            points = d.curve.map { XY(it.first, it.second) },
            xAxis = LinearAxis(label = { "${it.toInt()} %" }, tooltipLabel = { tr("dépassé ${it.toInt()} % du temps", "exceeded ${it.toInt()}% of the time") }),
            yFormatter = fmt,
            unit = unit,
            logY = true,
            zoomable = false,
            height = 220.dp,
            refLines = listOfNotNull(current?.let { RefLine(tr("Actuel", "Current"), it, EtatColors.Crue) }),
            description = tr("Courbe des valeurs classées", "Flow duration curve"),
        )
    }
}

@Composable
private fun HeightContent(h: HeightStats) {
    SectionCard(tr("Hauteurs", "Levels"), subtitle = tr("Station de hauteur – pas de débit publié", "Level station – no flow published")) {
        val maxValue = h.maxValue
        if (maxValue == null) {
            Text(tr("Aucune donnée de hauteur élaborée disponible pour cette station.", "No processed level data available for this station."), style = MaterialTheme.typography.bodyMedium)
            return@SectionCard
        }
        KeyValue(tr("Chronique", "Record"), "${h.firstDate?.let { FrenchDates.day(it) }} → ${h.lastDate?.let { FrenchDates.day(it) }}")
        KeyValue(tr("Années complètes", "Complete years"), h.period.label)
        KeyValue(tr("Plus haute valeur", "Highest value"), "${FrenchFormat.height(maxValue)} m (${h.maxDate?.let { FrenchDates.day(it) }})")
        h.meanAnnualMax?.let { KeyValue(tr("Moyenne des maxima annuels", "Mean of annual maxima"), "${FrenchFormat.height(it)} m") }
    }
    if (h.annualMax.isNotEmpty()) {
        SectionCard(tr("Maxima annuels (HIXnJ)", "Annual maxima (HIXnJ)")) {
            LineChart(
                points = h.annualMax.map { XY(it.key.toDouble(), it.value) },
                xAxis = LinearAxis(label = { it.toInt().toString() }),
                yFormatter = FrenchFormat::height,
                unit = "m",
                height = 200.dp,
                description = tr("Maxima annuels de hauteur", "Annual level maxima"),
            )
        }
    }
    h.duration?.let { DurationCard(it, tr("Hauteurs classées (max journaliers)", "Level duration curve (daily max)"), "m", FrenchFormat::height, null) }
}
