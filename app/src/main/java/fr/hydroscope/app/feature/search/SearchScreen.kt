package fr.hydroscope.app.feature.search

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.piezo.PiezoRepository
import fr.hydroscope.app.piezo.Piezometer
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.ui.ScreenScaffold
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.data.StationRepository
import fr.hydroscope.core.designsystem.ErrorState
import fr.hydroscope.core.designsystem.Palette
import fr.hydroscope.core.designsystem.Spacing
import fr.hydroscope.core.designsystem.StatePill
import fr.hydroscope.core.designsystem.StateColor
import fr.hydroscope.core.model.Station
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchState(
    val query: String = "",
    val results: List<Station> = emptyList(),
    val referentialCount: Int? = null,
    val syncing: Boolean = false,
    val syncProgress: Pair<Int, Int?>? = null,
    val syncError: String? = null,
    /** Recherche parmi les piézomètres (nappes) au lieu des stations de rivière. */
    val nappes: Boolean = false,
    val piezoResults: List<Piezometer> = emptyList(),
    val piezoLoading: Boolean = false,
    /** Recherche de piézomètres en cours (évite d'afficher « aucun résultat » trop tôt). */
    val piezoSearching: Boolean = false,
    val piezoError: String? = null,
)

class SearchViewModel(private val stations: StationRepository, private val piezo: PiezoRepository) : ViewModel() {
    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state
    private var searchJob: Job? = null

    init {
        ensureReferential()
    }

    fun ensureReferential(force: Boolean = false) {
        viewModelScope.launch {
            val count = stations.count()
            _state.update { it.copy(referentialCount = count) }
            if (count == 0 || force || stations.needsSync()) {
                _state.update { it.copy(syncing = true, syncError = null) }
                val r = stations.syncReferential(force = force) { loaded, total ->
                    _state.update { s -> s.copy(syncProgress = loaded to total) }
                }
                _state.update {
                    it.copy(
                        syncing = false,
                        syncProgress = null,
                        referentialCount = r.getOrNull() ?: it.referentialCount,
                        syncError = r.exceptionOrNull()?.let { tr("Le référentiel national n'a pas pu être téléchargé. Vérifiez votre connexion.", "The national directory could not be downloaded. Check your connection.") },
                    )
                }
                if (_state.value.query.isNotBlank()) onQuery(_state.value.query)
            }
        }
    }

    fun setNappes(on: Boolean) {
        if (on == _state.value.nappes) return
        _state.update { it.copy(nappes = on) }
        onQuery(_state.value.query)
    }

    fun onQuery(q: String) {
        _state.update { it.copy(query = q) }
        searchJob?.cancel()
        if (_state.value.nappes) _state.update { it.copy(piezoSearching = q.trim().length >= 2) }
        searchJob = viewModelScope.launch {
            delay(200)
            if (_state.value.nappes) {
                if (q.trim().length < 2) {
                    _state.update { it.copy(piezoResults = emptyList(), piezoSearching = false) }
                    return@launch
                }
                _state.update { it.copy(piezoLoading = piezo.referentialAge() == null, piezoError = null) }
                val ok = piezo.referential().isSuccess
                val results = if (ok) piezo.search(q) else emptyList()
                _state.update {
                    it.copy(
                        piezoResults = results,
                        piezoLoading = false,
                        piezoSearching = false,
                        piezoError = if (!ok) tr("La liste des piézomètres n'a pas pu être téléchargée. Vérifiez votre connexion.", "The list of piezometers could not be downloaded. Check your connection.") else null,
                    )
                }
            } else {
                val results = if (q.trim().length >= 2) stations.search(q) else emptyList()
                _state.update { it.copy(results = results) }
            }
        }
    }
}

@Composable
fun SearchScreen(onOpenStation: (String) -> Unit, onOpenPiezo: (String) -> Unit, onBack: () -> Unit, startWithNappes: Boolean = false) {
    val container = LocalAppContainer.current
    val vm: SearchViewModel = viewModel { SearchViewModel(container.stations, container.piezo).also { if (startWithNappes) it.setNappes(true) } }
    val state by vm.state.collectAsStateWithLifecycle()

    ScreenScaffold(title = if (state.nappes) tr("Rechercher une nappe", "Search for an aquifer") else tr("Rechercher une station", "Search for a station"), onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs)) {
                SegmentedButton(selected = !state.nappes, onClick = { vm.setNappes(false) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text(tr("Rivières", "Rivers")) }
                SegmentedButton(selected = state.nappes, onClick = { vm.setNappes(true) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text(tr("Nappes", "Groundwater")) }
            }
            if (state.nappes) {
                PiezoSearch(state, vm, onOpenPiezo)
                return@Column
            }
            OutlinedTextField(
                value = state.query,
                onValueChange = vm::onQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { vm.onQuery("") }) { Icon(Icons.Filled.Clear, contentDescription = tr("Effacer", "Clear")) }
                    }
                },
                label = { Text(tr("Rivière, station, commune, département, code…", "River, station, town, département, code…")) },
            )
            if (state.syncing) {
                val p = state.syncProgress
                Column(Modifier.padding(Spacing.lg)) {
                    Text(
                        if (p == null) tr("Téléchargement du référentiel national des stations…", "Downloading the national station directory…")
                        else tr("Téléchargement du référentiel national : ${p.first} stations", "Downloading the national directory: ${p.first} stations") + (p.second?.let { tr(" sur $it", " of $it") } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.padding(Spacing.xs))
                    if (p?.second != null && p.second!! > 0) {
                        LinearProgressIndicator(progress = { p.first.toFloat() / p.second!! }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            state.syncError?.let { ErrorState(it, onRetry = { vm.ensureReferential(force = true) }) }
            if (!state.syncing && state.query.trim().length >= 2 && state.results.isEmpty()) {
                Text(
                    tr("Aucune station trouvée pour « ${state.query.trim()} ».", "No station found for “${state.query.trim()}”."),
                    modifier = Modifier.padding(Spacing.lg),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.query.isBlank() && !state.syncing && state.syncError == null) {
                Text(
                    state.referentialCount?.takeIf { it > 0 }?.let { tr("$it stations hydrométriques françaises disponibles (référentiel Hub'Eau).", "$it French hydrometric stations available (Hub'Eau directory).") } ?: "",
                    modifier = Modifier.padding(Spacing.lg),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(state.results, key = { it.id.toString() }) { s ->
                    StationRow(s) { onOpenStation(s.id.toString()) }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun PiezoSearch(state: SearchState, vm: SearchViewModel, onOpenPiezo: (String) -> Unit) {
    OutlinedTextField(
        value = state.query,
        onValueChange = vm::onQuery,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
        singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (state.query.isNotEmpty()) {
                IconButton(onClick = { vm.onQuery("") }) { Icon(Icons.Filled.Clear, contentDescription = tr("Effacer", "Clear")) }
            }
        },
        label = { Text(tr("Commune, département, nappe, code BSS…", "Town, département, aquifer, BSS code…")) },
    )
    if (state.piezoLoading) {
        Column(Modifier.padding(Spacing.lg)) {
            Text(tr("Téléchargement de la liste nationale des piézomètres (une fois par semaine)…", "Downloading the national list of piezometers (once a week)…"), style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.xs))
        }
    } else if (state.piezoSearching) {
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm))
    }
    state.piezoError?.let { ErrorState(it, onRetry = { vm.onQuery(state.query) }) }
    if (!state.piezoLoading && !state.piezoSearching && state.piezoError == null && state.query.trim().length >= 2 && state.piezoResults.isEmpty()) {
        Text(tr("Aucun piézomètre trouvé pour « ${state.query.trim()} ».", "No piezometer found for “${state.query.trim()}”."), modifier = Modifier.padding(Spacing.lg), style = MaterialTheme.typography.bodyMedium)
    }
    if (state.query.isBlank()) {
        Text(
            tr("Les piézomètres mesurent le niveau des nappes d'eau souterraine (réseau ADES, BRGM).", "Piezometers measure the level of groundwater aquifers (ADES network, BRGM)."),
            modifier = Modifier.padding(Spacing.lg),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val today = remember { java.time.LocalDate.now() }
    LazyColumn(Modifier.fillMaxSize()) {
        items(state.piezoResults, key = { it.bssId }) { p ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Spacing.touchTarget)
                    .clickable(role = Role.Button) { onOpenPiezo(p.bssId) }
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(p.name + (p.departement?.let { " ($it)" } ?: ""), style = MaterialTheme.typography.titleSmall)
                    p.nappeShort?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text(
                        listOfNotNull(p.codeBss, p.lastDate?.let { tr("dernière mesure $it", "latest measurement $it") }).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!p.isActive(today)) {
                    Spacer(Modifier.width(Spacing.sm))
                    StatePill(tr("Arrêté", "Stopped"), StateColor(Palette.Sable, Palette.Encre), null)
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
fun StationRow(s: Station, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(s.label, style = MaterialTheme.typography.titleSmall)
            val place = listOfNotNull(
                s.riverLabel,
                s.communeLabel?.let { FrenchFormat.placeName(it) }?.let { c -> s.departmentCode?.let { "$c ($it)" } ?: c },
            ).joinToString(" · ")
            if (place.isNotBlank()) Text(place, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(tr("Code ${s.id.code}", "Code ${s.id.code}"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (s.active == false) {
            Spacer(Modifier.width(Spacing.sm))
            StatePill(tr("Fermée", "Closed"), StateColor(Palette.Sable, Palette.Encre), null)
        }
    }
}

