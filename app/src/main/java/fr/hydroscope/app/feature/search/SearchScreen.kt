package fr.hydroscope.app.feature.search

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
)

class SearchViewModel(private val stations: StationRepository) : ViewModel() {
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
                        syncError = r.exceptionOrNull()?.let { "Le référentiel national n'a pas pu être téléchargé. Vérifiez votre connexion." },
                    )
                }
                if (_state.value.query.isNotBlank()) onQuery(_state.value.query)
            }
        }
    }

    fun onQuery(q: String) {
        _state.update { it.copy(query = q) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(200)
            val results = if (q.trim().length >= 2) stations.search(q) else emptyList()
            _state.update { it.copy(results = results) }
        }
    }
}

@Composable
fun SearchScreen(onOpenStation: (String) -> Unit, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: SearchViewModel = viewModel { SearchViewModel(container.stations) }
    val state by vm.state.collectAsStateWithLifecycle()

    ScreenScaffold(title = "Rechercher une station", onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = vm::onQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { vm.onQuery("") }) { Icon(Icons.Filled.Clear, contentDescription = "Effacer") }
                    }
                },
                label = { Text("Rivière, station, commune, département, code…") },
            )
            if (state.syncing) {
                val p = state.syncProgress
                Column(Modifier.padding(Spacing.lg)) {
                    Text(
                        if (p == null) "Téléchargement du référentiel national des stations…"
                        else "Téléchargement du référentiel national : ${p.first} stations" + (p.second?.let { " sur $it" } ?: ""),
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
                    "Aucune station trouvée pour « ${state.query.trim()} ».",
                    modifier = Modifier.padding(Spacing.lg),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.query.isBlank() && !state.syncing && state.syncError == null) {
                Text(
                    state.referentialCount?.takeIf { it > 0 }?.let { "$it stations hydrométriques françaises disponibles (référentiel Hub'Eau)." } ?: "",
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
            Text("Code ${s.id.code}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (s.active == false) {
            Spacer(Modifier.width(Spacing.sm))
            StatePill("Fermée", StateColor(Palette.Sable, Palette.Encre), null)
        }
    }
}

