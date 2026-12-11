package fr.hydroscope.app.feature.station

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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

/** Petit bandeau rappelant que l'onglet regroupe des fonctions en test (version perso uniquement). */
@Composable
internal fun LabsBanner() {
    Text(
        "Nouveautés en test, visibles seulement dans ta version perso. Elles ne sont pas encore dans la version Play Store.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@Composable
internal fun AnalysesTab(vm: StationViewModel) {
    val a by vm.analyses.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        LabsBanner()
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
