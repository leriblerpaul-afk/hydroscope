package fr.hydroscope.app.feature.home

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import fr.hydroscope.core.designsystem.BigNumberStyle
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.designsystem.WaveHeader
import fr.hydroscope.core.designsystem.WaveLine
import fr.hydroscope.core.designsystem.trendIcon
import fr.hydroscope.core.designsystem.TrendColors
import fr.hydroscope.core.designsystem.LocalDarkTheme
import fr.hydroscope.core.designsystem.charts.Sparkline
import fr.hydroscope.core.designsystem.charts.XY
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.layout.Column
import fr.hydroscope.app.ui.SwipeTabs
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
import androidx.compose.material.icons.outlined.Map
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
import androidx.compose.runtime.remember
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
import fr.hydroscope.app.feature.nappes.MyNappes
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.feature.env.MyEnv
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
    /** Hauteur, quand [main] est le débit. */
    val height: QuantitySituation? = null,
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
                    vigilanceError = if (r.isFailure) tr("La vigilance n'a pas pu être actualisée auprès de Vigicrues.", "The warning could not be refreshed from Vigicrues.") else null,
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
                favoritesError = if (results.any { ok -> !ok }) tr("Certaines stations n'ont pas pu être actualisées : dernières données enregistrées affichées.", "Some stations could not be refreshed: latest saved data shown.") else null,
            )
        }
    }

    private suspend fun publishFavorites(stations: List<Station>) {
        val now = Instant.now()
        val since = now.minus(Duration.ofDays(8))
        val summaries = stations.map { s ->
            val zone = Zones.forDepartment(s.departmentCode)
            val q = c.observations.realtime(s.id.code, Quantity.DISCHARGE, since)
            val h = c.observations.realtime(s.id.code, Quantity.HEIGHT, since)
            val heightSit = if (h.isNotEmpty()) SituationCalculator.compute(Quantity.HEIGHT, h.map { it.toTimePoint() }, emptyList(), now, zone) else null
            val main = if (q.isNotEmpty()) {
                // Situation saisonnière seulement si l'historique est déjà en cache (consultation de la fiche).
                val daily = s.siteCode?.let { c.observations.daily(it, now.atZone(zone).toLocalDate().minusYears(80)) }.orEmpty()
                SituationCalculator.compute(Quantity.DISCHARGE, q.map { it.toTimePoint() }, daily, now, zone)
            } else {
                heightSit
            }
            FavoriteSummary(s, main, heightSit.takeIf { main?.quantity == Quantity.DISCHARGE })
        }
        _state.update { it.copy(favorites = summaries, now = now) }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenStation: (String) -> Unit,
    onOpenPiezo: (String) -> Unit,
    onOpenTemperature: (String) -> Unit,
    onOpenOnde: (String) -> Unit,
    onOpenQuality: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenBulletin: () -> Unit = {},
    onOpenSection: (String) -> Unit = {},
) {
    val container = LocalAppContainer.current
    val vm: HomeViewModel = viewModel { HomeViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()

    val bg = MaterialTheme.colorScheme.background
    var tab by rememberSaveable { mutableStateOf(0) }
    val footer: @Composable () -> Unit = {
        Text(
            tr("HydroScope n'est pas un service officiel d'alerte. Données Hub'Eau (hydrométrie, piézométrie, température, ONDE, qualité des cours d'eau) et Vigicrues.", "HydroScope is not an official alert service. Data from Hub'Eau (hydrometry, piezometry, temperature, ONDE, river water quality) and Vigicrues."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = Spacing.sm),
        )
    }
    Column(Modifier.fillMaxSize().background(bg)) {
        HomeHeader(bg, state, onSearch, vm::refresh, onOpenBulletin)
        fr.hydroscope.app.feature.update.UpdateBanner()
        SwipeTabs(
            titles = listOf(tr("Débits", "Flows"), tr("Nappes", "Groundwater"), tr("Températures", "Temperatures"), tr("Assecs", "Dry beds"), tr("Qualité", "Quality")),
            selected = tab,
            onSelected = { tab = it },
            background = bg,
        ) { page ->
            when (page) {
                0 -> androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                    isRefreshing = state.refreshingFavorites || (state.vigilanceLoading && state.vigilanceAcquiredAt != null),
                    onRefresh = vm::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) { FlowsTab(state, onOpenStation, onSearch, footer, onOpenSection) }
                1 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
                    item {
                        MyNappes(
                            onOpenPiezo,
                            emptyText = tr("Aucune nappe suivie. Sur la carte (couche « Nappes ») ou dans la recherche, ouvrez un piézomètre puis touchez l'étoile.", "No aquifer followed. On the map (“Groundwater” layer) or in search, open a piezometer then tap the star."),
                        )
                    }
                    item { footer() }
                }
                2 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
                    item {
                        MyEnv(
                            onOpenTemperature, onOpenOnde, kind = fr.hydroscope.app.env.EnvKind.TEMPERATURE, title = tr("Mes températures", "My temperatures"),
                            emptyText = tr("Aucune station de température suivie. Sur la carte (couche « Température »), ouvrez une station puis touchez l'étoile.", "No temperature station followed. On the map (“Temperature” layer), open a station then tap the star."),
                        )
                    }
                    item { footer() }
                }
                4 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
                    item {
                        MyEnv(
                            onOpenTemperature, onOpenOnde, onOpenQuality = onOpenQuality, kind = fr.hydroscope.app.env.EnvKind.QUALITE,
                            title = tr("Qualité de l'eau", "Water quality"),
                            emptyText = tr("Aucune station de qualité suivie. Sur la carte (couche « Qualité »), ouvrez une station puis touchez l'étoile.", "No quality station followed. On the map (“Quality” layer), open a station then tap the star."),
                        )
                    }
                    item { footer() }
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
                    item {
                        MyEnv(
                            onOpenTemperature, onOpenOnde, kind = fr.hydroscope.app.env.EnvKind.ONDE, title = tr("Mes sites ONDE", "My ONDE sites"),
                            emptyText = tr("Aucun site ONDE suivi. Sur la carte (couche « Assecs »), ouvrez un site puis touchez l'étoile.", "No ONDE site followed. On the map (“Dry beds” layer), open a site then tap the star."),
                        )
                    }
                    item { footer() }
                }
            }
        }
    }
}

/** Onglet « Débits » : vigilance, stations suivies rangées par cours d'eau, widget. */
@Composable
private fun FlowsTab(state: HomeState, onOpenStation: (String) -> Unit, onSearch: () -> Unit, footer: @Composable () -> Unit, onOpenSection: (String) -> Unit = {}) {
    // Dossiers de favoris (ouverts à tous).
    val labsFolders = true
    val container = fr.hydroscope.app.ui.LocalAppContainer.current
    val folders by remember(container) { container.folders.observe() }
        .collectAsStateWithLifecycle(initialValue = fr.hydroscope.app.favorites.Folders())
    var folderMode by rememberSaveable { mutableStateOf(false) }
    var manage by rememberSaveable { mutableStateOf(false) }
    var moving by remember { mutableStateOf<Pair<String, String>?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun edit(change: (fr.hydroscope.app.favorites.Folders) -> fr.hydroscope.app.favorites.Folders) {
        scope.launch { container.folders.edit(change) }
    }
    moving?.let { (key, label) ->
        MoveToFolderDialog(label, folders, current = folders.folderOf(key), onDismiss = { moving = null }) { target, newName ->
            edit { f -> (if (newName != null) f.create(newName) else f).move(key, newName?.trim() ?: target) }
            moving = null
        }
    }
    // Groupes repliables : toucher le titre d'un cours d'eau ou d'un dossier.
    val motion = fr.hydroscope.core.designsystem.LocalMotion.current
    var foldedRaw by rememberSaveable { mutableStateOf("") }
    val folded: Set<String> = if (foldedRaw.isEmpty()) emptySet() else foldedRaw.split(FOLD_SEP).toSet()
    fun setFolded(v: Set<String>) { foldedRaw = v.joinToString(FOLD_SEP) }
    if (manage) ManageFoldersDialog(folders, onDismiss = { manage = false }, onCreate = { n -> edit { it.create(n) } }, onDelete = { n -> edit { it.delete(n) } })

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Spacing.lg),
    ) {
        item { Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { VigilanceCard(state, onOpenSection) } }
        item {
            Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Mes stations", "My stations"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        WaveLine(MaterialTheme.colorScheme.secondary, Modifier.padding(top = 2.dp))
                    }
                    TextButton(onClick = onSearch) { Text(tr("Ajouter", "Add")) }
                }
                if (state.refreshingFavorites) LinearProgressIndicator(Modifier.fillMaxWidth().padding(end = 12.dp, top = 4.dp))
                state.favoritesError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        }
        if (!state.favoritesLoaded) {
            item(key = "fantomes") { fr.hydroscope.core.designsystem.SkeletonCards(2, Modifier.padding(horizontal = 16.dp)) }
        }
        if (state.favoritesLoaded && state.favorites.isEmpty()) {
            item {
                EmptyState(
                    title = tr("Aucune station suivie", "No station followed"),
                    message = tr("Recherchez une rivière, une commune ou un code de station, ou trouvez-la sur la carte, puis touchez l'étoile pour la retrouver ici.", "Search for a river, a town or a station code, or find it on the map, then tap the star to find it here."),
                    action = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Button(onClick = onSearch) { Text(tr("Rechercher une station", "Search for a station")) }
                            Spacer(Modifier.height(Spacing.xs))
                            NearbyStationsButton(onOpenStation)
                        }
                    },
                )
            }
        }
        // Rangement par cours d'eau, puis de l'amont vers l'aval : le code hydrographique Sandre des
        // stations (ex. U2634010) est attribué de l'amont vers l'aval le long d'un même cours d'eau.
        val byFolder = labsFolders && folderMode
        val groups = if (byFolder) groupFavoritesByFolder(state.favorites, folders) else groupFavoritesByRiver(state.favorites)
        if (labsFolders && state.favorites.isNotEmpty()) {
            item(key = "dossiers") {
                FolderModeBar(folderMode, { folderMode = it }, onManage = { manage = true })
            }
        }
        if (groups.isNotEmpty() && !byFolder) {
            item(key = "ordre") {
                Text(
                    tr("Rangées par cours d'eau, de l'amont vers l'aval (ordre du code hydrographique des stations).", "Grouped by river, from upstream to downstream (order of the stations' hydrographic code)."),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
        groups.forEach { (river, list) ->
            val isFolded = river in folded
            item(key = "riviere:$river") {
                GroupHeader(river, list.size, isFolded, animateItemIf(motion)) {
                    setFolded(if (isFolded) folded - river else folded + river)
                }
            }
            if (!isFolded) items(list, key = { it.station.id.toString() }) { f ->
                Box(animateItemIf(motion)) { FavoriteCard(f, state.now) { onOpenStation(f.station.id.toString()) } }
                if (byFolder) {
                    TextButton(onClick = { moving = f.station.id.toString() to f.station.label }, modifier = Modifier.padding(start = 20.dp)) {
                        Text(tr("Ranger dans un dossier…", "Move to a folder…"), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        item(key = "widget") { fr.hydroscope.app.widget.WidgetPromo() }
        item { footer() }
    }
}

/** Favoris rangés par dossier (ordre des dossiers), puis « Sans dossier » ; dans un dossier, ordre amont-aval. */
internal fun groupFavoritesByFolder(favs: List<FavoriteSummary>, folders: fr.hydroscope.app.favorites.Folders): List<Pair<String, List<FavoriteSummary>>> {
    val by = favs.groupBy { folders.folderOf(it.station.id.toString()) }
    return folders.names.mapNotNull { n -> by[n]?.let { n to it.sortedBy { f -> f.station.id.code } } } +
        listOfNotNull(by[null]?.let { tr("Sans dossier", "No folder") to it.sortedBy { f -> f.station.id.code } })
}

/** Favoris groupés par cours d'eau (ordre alphabétique), chaque groupe trié par code de station. */
internal fun groupFavoritesByRiver(favs: List<FavoriteSummary>): List<Pair<String, List<FavoriteSummary>>> =
    favs.groupBy { f -> f.station.riverLabel?.takeIf { it.isNotBlank() }?.let { FrenchFormat.placeName(it) } ?: tr("Cours d'eau non renseigné", "River not provided") }
        .map { (river, list) -> river to list.sortedBy { it.station.id.code } }
        .sortedWith(compareBy<Pair<String, List<FavoriteSummary>>> { it.first == tr("Cours d'eau non renseigné", "River not provided") }.thenBy { it.first.lowercase() })

private val longDay = DateTimeFormatter.ofPattern("EEEE d MMMM", fr.hydroscope.core.model.i18n.Lang.locale)

@Composable
private fun HomeHeader(bg: Color, state: HomeState, onSearch: () -> Unit, onRefresh: () -> Unit, onOpenBulletin: () -> Unit) {
    val today = LocalDate.now(Zones.PARIS).format(longDay).replaceFirstChar { it.uppercase() }
    WaveHeader(background = bg) {
        Column(Modifier.statusBarsPadding().padding(start = 24.dp, end = 4.dp, top = 4.dp, bottom = 48.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, contentDescription = tr("Rechercher une station", "Search for a station"), tint = Color.White) }
                IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Refresh, contentDescription = tr("Actualiser", "Refresh"), tint = Color.White) }
            }
            Text("HydroScope", style = MaterialTheme.typography.headlineLarge, color = Color.White)
            Text(tr("Observer, comprendre, anticiper.", "Observe, understand, anticipate."), style = MaterialTheme.typography.titleSmall, color = Color.White)
            Text(today, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
            androidx.compose.material3.Button(
                onClick = onOpenBulletin,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = fr.hydroscope.core.designsystem.Palette.Marine),
                modifier = Modifier.padding(top = 10.dp),
            ) { Text(tr("Météo des rivières du jour", "Today's river weather")) }
        }
    }
}

@Composable
private fun VigilanceCard(state: HomeState, onOpenSection: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    HydroCard {
        Text(tr("Vigilance crues officielle", "Official flood warning"), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(Spacing.sm))
        val list = state.vigilance
        val acquired = state.vigilanceAcquiredAt
        when {
            state.vigilanceLoading && acquired == null -> {
                Text(tr("Récupération de la carte de vigilance Vigicrues…", "Retrieving the Vigicrues warning map…"), style = MaterialTheme.typography.bodyMedium)
                fr.hydroscope.core.designsystem.SkeletonBlock(Modifier.padding(top = Spacing.sm), widthFraction = 0.8f)
                fr.hydroscope.core.designsystem.SkeletonBlock(Modifier.padding(top = Spacing.xs), widthFraction = 0.6f)
            }
            acquired == null -> Text(
                state.vigilanceError ?: tr("Vigilance indisponible pour le moment.", "Warning unavailable for now."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            list.isEmpty() -> Text(
                tr("Aucun tronçon surveillé n'est en vigilance jaune, orange ou rouge.", "No monitored section is under a yellow, orange or red warning."),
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
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(onClickLabel = tr("Voir sur la carte", "See on the map")) { onOpenSection(v.sectionCode) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VigilancePill(v.level)
                        Spacer(Modifier.width(Spacing.sm))
                        Text(v.sectionLabel, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Icon(
                            Icons.Outlined.Map, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    tr("Touchez un tronçon pour le voir sur la carte.", "Tap a section to see it on the map."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (list.size > 6) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) tr("Réduire", "Collapse") else tr("Voir les {0} tronçons", "See the {0} sections", list.size))
                    }
                }
            }
        }
        if (acquired != null) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                tr("Source : Vigicrues · récupérée {0}", "Source: Vigicrues · retrieved {0}", (FrenchDates.relative(acquired, state.now, Zones.PARIS))),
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
    val m = f.main
    val latest = m?.latest
    val zone = Zones.forDepartment(s.departmentCode)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        s.riverLabel?.let { FrenchFormat.placeName(it) } ?: s.label,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(s.label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    fr.hydroscope.app.feature.premium.InactiveFavoriteBadge("s:${s.id}")
                    val old = m?.freshness == Freshness.OLD || m?.freshness == Freshness.VERY_OLD
                    Text(
                        if (latest == null) tr("Aucune mesure récente", "No recent measurement") else tr("Mesure {0}", "Reading {0}", (FrenchDates.relative(latest.time, now, zone))),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (old) EtatColors.Basses.readable() else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    (m?.seasonal as? SeasonalAssessment.Available)?.let { SeasonalPill(it.seasonalClass) }
                }
                if (m != null && latest != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            m.trend?.main?.let {
                                Icon(
                                    trendIcon(it.direction),
                                    contentDescription = tr("Tendance {0}", "Trend {0}", it.direction.label),
                                    tint = TrendColors.of(it.direction, LocalDarkTheme.current),
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                            }
                            Text(FrenchFormat.value(m.quantity, latest.value), style = BigNumberStyle, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(m.quantity.unit.symbol, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        f.height?.latest?.let { h ->
                            Text(
                                "H ${FrenchFormat.valueWithUnit(Quantity.HEIGHT, h.value)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            val spark = m?.series.orEmpty().filter { it.time.isAfter(now.minus(Duration.ofHours(48))) }
            if (spark.size >= 2) {
                Spacer(Modifier.height(8.dp))
                Sparkline(
                    spark.map { XY(it.time.epochSecond.toDouble(), it.value) },
                    xMin = now.minus(Duration.ofHours(48)).epochSecond.toDouble(),
                    xMax = now.epochSecond.toDouble(),
                    description = tr("Évolution sur 48 heures", "Change over 48 hours"),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("−48 h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    Text(fr.hydroscope.core.model.i18n.tr("maintenant", "now"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

private const val FOLD_SEP = "\u0001"

private fun androidx.compose.foundation.lazy.LazyItemScope.animateItemIf(on: Boolean): Modifier =
    if (on) Modifier.animateItem() else Modifier

/** Titre de groupe repliable, avec le nombre de stations. */
@Composable
private fun GroupHeader(title: String, count: Int, folded: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    val rotation by androidx.compose.animation.core.animateFloatAsState(if (folded) -90f else 0f, label = "chevron")
    Row(
        modifier.fillMaxWidth()
            .clickable(onClickLabel = if (folded) tr("Déplier", "Expand") else tr("Replier", "Collapse"), onClick = onToggle)
            .padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Outlined.KeyboardArrowDown, contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = rotation },
        )
        Spacer(Modifier.width(4.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
        Text(
            if (count > 1) "$count stations" else "1 station",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
