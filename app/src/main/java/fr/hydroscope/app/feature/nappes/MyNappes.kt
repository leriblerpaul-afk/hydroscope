package fr.hydroscope.app.feature.nappes

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.piezo.PiezoLatest
import fr.hydroscope.app.piezo.PiezoSituation
import fr.hydroscope.app.piezo.Piezometer
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.designsystem.HydroCard
import fr.hydroscope.core.designsystem.WaveLine
import fr.hydroscope.core.designsystem.charts.Sparkline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

data class NappeSummary(
    val piezo: Piezometer,
    val latest: PiezoLatest?,
    val situation: PiezoSituation?,
    /** Niveaux journaliers des 120 derniers jours (pour la petite courbe). */
    val recent: List<Pair<Long, Double>>,
)

data class MyNappesState(val items: List<NappeSummary> = emptyList(), val refreshing: Boolean = false)

class MyNappesViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(MyNappesState())
    val state: StateFlow<MyNappesState> = _state

    init {
        viewModelScope.launch {
            c.piezo.observeFollowed().distinctUntilChanged().collect { ids ->
                publish(ids)
                if (ids.isEmpty()) return@collect
                _state.update { it.copy(refreshing = true) }
                ids.forEach { id ->
                    c.piezo.refreshDays(id)
                    c.piezo.realtime(id)
                }
                _state.update { it.copy(refreshing = false) }
                publish(ids)
            }
        }
    }

    private suspend fun publish(ids: List<String>) {
        val items = ids.mapNotNull { id ->
            val p = c.piezo.get(id) ?: return@mapNotNull null
            val days = c.piezo.days(id)
            val latest = c.piezo.latest(days, c.piezo.cachedRealtime(id))
            val stats = c.piezo.stats(id, days)
            val from = LocalDate.now(ZoneOffset.UTC).minusDays(120)
            NappeSummary(p, latest, c.piezo.situation(latest, stats), days.filter { it.day >= from }.map { it.day.toEpochDay() * 86400 to it.level })
        }
        _state.update { it.copy(items = items) }
    }
}

/** Section « Mes nappes » de l'accueil (affichée seulement si au moins un piézomètre est suivi). */
@Composable
fun MyNappes(onOpenPiezo: (String) -> Unit, emptyText: String? = null) {
    val container = LocalAppContainer.current
    val vm: MyNappesViewModel = viewModel { MyNappesViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    if (state.items.isEmpty() && emptyText == null) return
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp)) {
        Text(tr("Mes nappes", "My aquifers"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        WaveLine(MaterialTheme.colorScheme.secondary, Modifier.padding(top = 2.dp))
        if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
        if (state.items.isEmpty() && emptyText != null) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }
    }
    val now = Instant.now()
    state.items.forEach { n ->
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            HydroCard(onClick = { onOpenPiezo(n.piezo.bssId) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            n.piezo.name + (n.piezo.departement?.let { " ($it)" } ?: ""),
                            style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        fr.hydroscope.app.feature.premium.InactiveFavoriteBadge("n:${n.piezo.bssId}")
                        n.piezo.nappeShort?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val l = n.latest
                        Text(
                            when {
                                l == null -> tr("Aucune mesure enregistrée", "No measurement recorded")
                                l.depth != null -> tr("${FrenchFormat.height(l.depth)} m sous le sol · ${FrenchFormat.height(l.level)} m NGF", "${FrenchFormat.height(l.depth)} m below ground · ${FrenchFormat.height(l.level)} m NGF")
                                else -> "${FrenchFormat.height(l.level)} m NGF"
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        l?.let {
                            Text(
                                if (it.realtime) tr("Mesure ${FrenchDates.relative(it.time, now, Zones.PARIS)}", "Reading ${FrenchDates.relative(it.time, now, Zones.PARIS)}")
                                else tr("Niveau journalier du ${FrenchDates.day(it.time.atZone(ZoneOffset.UTC).toLocalDate())}", "Daily level of ${FrenchDates.day(it.time.atZone(ZoneOffset.UTC).toLocalDate())}"),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    n.situation?.let { NappePill(it.cls) }
                }
                if (n.recent.size >= 2) {
                    Sparkline(
                        points = n.recent.map { fr.hydroscope.core.designsystem.charts.XY(it.first.toDouble(), it.second) },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        description = tr("Niveau de la nappe sur 4 mois", "Groundwater level over 4 months"),
                    )
                }
            }
        }
    }
}
