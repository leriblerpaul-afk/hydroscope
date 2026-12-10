package fr.hydroscope.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.ui.ScreenScaffold
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Freshness
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.data.QuantitySituation
import fr.hydroscope.core.data.SituationCalculator
import fr.hydroscope.core.designsystem.EmptyState
import fr.hydroscope.core.designsystem.HydroCard
import fr.hydroscope.core.designsystem.SeasonalPill
import fr.hydroscope.core.designsystem.Spacing
import fr.hydroscope.core.designsystem.TrendLabel
import fr.hydroscope.core.designsystem.VigilancePill
import fr.hydroscope.core.hydrology.SeasonalAssessment
import fr.hydroscope.core.model.OfficialVigilance
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.Station
import fr.hydroscope.core.model.VigilanceLevel
import fr.hydroscope.core.model.toTimePoint
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

data class FavoriteSummary(
    val station: Station,
    /** Débit si disponible, sinon hauteur. */
    val main: QuantitySituation?,
)

data class HomeState(
    val favoritesLoaded: Boolean = false,
    val favorites: List<FavoriteSummary> = emptyList(),
    val refreshingFavorites: Boolean = false,
    val favoritesError: String? = null,
    val vigilance: List<OfficialVigilance> = emptyList(),
    val vigilanceAcquiredAt: Instant? = null,
    val vigilanceLoading: Boolean = true,
    val vigilanceError: String? = null,
    val now: Instant = Instant.now(),
)

class HomeViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state

    init {
        viewModelScope.launch {
            c.favorites.observe().distinctUntilChanged().collect { ids ->
                val stations = c.stations.getAll(ids).associateBy { it.id }
                val ordered = ids.mapNotNull { stations[it] }
                _state.update { it.copy(favoritesLoaded = true, favorites = ordered.map { s -> FavoriteSummary(s, null) }) }
                publishFavorites(ordered)
                refreshFavorites(ordered)
            }
        }
        refreshVigilance(force = false)
    }

    fun refresh() {
        refreshVigilance(force = true)
        viewModelScope.launch { refreshFavorites(_state.value.favorites.map { it.station }) }
    }

    private fun refreshVigilance(force: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(vigilanceLoading = true) }
            val r = c.floods.refreshVigilance(force)
            val list = c.floods.activeVigilance().sortedWith(compareByDescending<OfficialVigilance> { it.level.code }.thenBy { it.sectionLabel })
            _state.update {
                it.copy(
                    vigilance = list,
                    vigilanceAcquiredAt = c.floods.vigilanceAcquiredAt(),
                    vigilanceLoading = false,
                    vigilanceError = if (r.isFailure) "La vigilance n'a pas pu être actualisée auprès de Vigicrues." else null,
                    now = Instant.now(),
                )
            }
        }
    }

    private suspend fun refreshFavorites(stations: List<Station>) {
        if (stations.isEmpty()) return
        _state.update { it.copy(refreshingFavorites = true) }
        val results = coroutineScope {
            stations.map { s ->
                async {
                    val q = c.observations.refreshRealtime(s.id.code, Quantity.DISCHARGE)
                    val h = c.observations.refreshRealtime(s.id.code, Quantity.HEIGHT)
                    q.isSuccess || h.isSuccess
                }
            }.awaitAll()
        }
        publishFavorites(stations)
        _state.update {
            it.copy(
                refreshingFavorites = false,
                favoritesError = if (results.any { ok -> !ok }) "Certaines stations n'ont pas pu être actualisées : dernières données enregistrées affichées." else null,
            )
        }
    }

    private suspend fun publishFavorites(stations: List<Station>) {
        val now = Instant.now()
        val since = now.minus(Duration.ofDays(8))
        val summaries = stations.map { s ->
            val zone = Zones.forDepartment(s.departmentCode)
            val q = c.observations.realtime(s.id.code, Quantity.DISCHARGE, since)
            val main = if (q.isNotEmpty()) {
                // Situation saisonnière seulement si l'historique est déjà en cache (consultation de la fiche).
                val daily = s.siteCode?.let { c.observations.daily(it, now.atZone(zone).toLocalDate().minusYears(80)) }.orEmpty()
                SituationCalculator.compute(Quantity.DISCHARGE, q.map { it.toTimePoint() }, daily, now, zone)
            } else {
                val h = c.observations.realtime(s.id.code, Quantity.HEIGHT, since)
                if (h.isNotEmpty()) SituationCalculator.compute(Quantity.HEIGHT, h.map { it.toTimePoint() }, emptyList(), now, zone) else null
            }
            FavoriteSummary(s, main)
        }
        _state.update { it.copy(favorites = summaries, now = now) }
    }
}

@Composable
fun HomeScreen(onOpenStation: (String) -> Unit, onSearch: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: HomeViewModel = viewModel { HomeViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()

    ScreenScaffold(
        title = "HydroScope",
        subtitle = "Observer, comprendre, anticiper.",
        actions = {
            IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, contentDescription = "Rechercher une station") }
            IconButton(onClick = vm::refresh) { Icon(Icons.Outlined.Refresh, contentDescription = "Actualiser") }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item { VigilanceCard(state) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Mes stations", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = onSearch) { Text("Ajouter") }
                }
                if (state.refreshingFavorites) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.favoritesError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
            if (state.favoritesLoaded && state.favorites.isEmpty()) {
                item {
                    EmptyState(
                        title = "Aucune station suivie",
                        message = "Recherchez une rivière, une commune ou un code de station, puis touchez l'étoile pour la retrouver ici.",
                        action = { Button(onClick = onSearch) { Text("Rechercher une station") } },
                    )
                }
            }
            items(state.favorites, key = { it.station.id.toString() }) { f ->
                FavoriteCard(f, state.now) { onOpenStation(f.station.id.toString()) }
            }
            item {
                Text(
                    "HydroScope n'est pas un service officiel d'alerte. Données Hub'Eau et Vigicrues.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
            }
        }
    }
}

@Composable
private fun VigilanceCard(state: HomeState) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    HydroCard {
        Text("Vigilance crues officielle", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(Spacing.sm))
        val list = state.vigilance
        val acquired = state.vigilanceAcquiredAt
        when {
            state.vigilanceLoading && acquired == null -> {
                Text("Récupération de la carte de vigilance Vigicrues…", style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.sm))
            }
            acquired == null -> Text(
                state.vigilanceError ?: "Vigilance indisponible pour le moment.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            list.isEmpty() -> Text(
                "Aucun tronçon surveillé n'est en vigilance jaune, orange ou rouge.",
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    listOf(VigilanceLevel.RED, VigilanceLevel.ORANGE, VigilanceLevel.YELLOW).forEach { level ->
                        val n = list.count { it.level == level }
                        if (n > 0) {
                            VigilancePill(level)
                            Text("$n", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.width(Spacing.xs))
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
                val shown = if (expanded) list else list.take(6)
                shown.forEach { v ->
                    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        VigilancePill(v.level)
                        Spacer(Modifier.width(Spacing.sm))
                        Text(v.sectionLabel, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (list.size > 6) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "Réduire" else "Voir les ${list.size} tronçons")
                    }
                }
            }
        }
        if (acquired != null) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "Source : Vigicrues · récupérée ${FrenchDates.relative(acquired, state.now, Zones.PARIS)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.vigilanceError != null) {
                Text(state.vigilanceError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun FavoriteCard(f: FavoriteSummary, now: Instant, onClick: () -> Unit) {
    val s = f.station
    HydroCard(onClick = onClick) {
        Text(s.riverLabel ?: s.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(s.label, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(Spacing.sm))
        val m = f.main
        val latest = m?.latest
        if (m == null || latest == null) {
            Text("Aucune mesure récente disponible.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@HydroCard
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(FrenchFormat.valueWithUnit(m.quantity, latest.value), style = MaterialTheme.typography.headlineSmall)
                val zone = Zones.forDepartment(s.departmentCode)
                val old = m.freshness == Freshness.OLD || m.freshness == Freshness.VERY_OLD
                Text(
                    "${m.quantity.label} · ${FrenchDates.relative(latest.time, now, zone)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (old) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                m.trend?.main?.let { TrendLabel(it.direction) }
                (m.seasonal as? SeasonalAssessment.Available)?.let { SeasonalPill(it.seasonalClass) }
            }
        }
    }
}
