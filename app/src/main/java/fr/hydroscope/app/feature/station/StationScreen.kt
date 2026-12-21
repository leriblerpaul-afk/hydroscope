package fr.hydroscope.app.feature.station

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import fr.hydroscope.app.ui.SwipeTabs
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.ui.ScreenScaffold
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.data.StationStats
import fr.hydroscope.core.designsystem.BigNumberStyle
import fr.hydroscope.core.designsystem.ErrorState
import fr.hydroscope.core.designsystem.FlowStatePill
import fr.hydroscope.core.designsystem.LoadingState
import fr.hydroscope.core.designsystem.WaveHeader
import fr.hydroscope.core.designsystem.trendIcon
import fr.hydroscope.core.hydrology.FlowState
import fr.hydroscope.core.hydrology.HydroStats
import fr.hydroscope.core.hydrology.RefValues
import fr.hydroscope.core.model.ReadingMode
import fr.hydroscope.core.model.StationId

private val TABS = listOf(tr("Direct", "Live"), tr("Historique", "History"), tr("Statistiques", "Statistics"), tr("Analyses", "Analyses"), tr("Infos", "Info"))
private const val ANALYSES_TAB = 3

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun StationScreen(
    stationId: String,
    readingMode: ReadingMode,
    onToggleReadingMode: () -> Unit,
    onBack: () -> Unit,
    onOpenStation: (String) -> Unit = {},
) {
    val container = LocalAppContainer.current
    val id = remember(stationId) { StationId.parse(stationId) }
    if (id == null) {
        ScreenScaffold(title = tr("Station", "Station"), onBack = onBack) { p -> ErrorState(tr("Identifiant de station invalide.", "Invalid station identifier."), Modifier.padding(p)) }
        return
    }
    val vm: StationViewModel = viewModel(key = stationId) { StationViewModel(container, id) }
    val state by vm.state.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val favorite by vm.isFavorite.collectAsStateWithLifecycle()
    val expert = readingMode == ReadingMode.EXPERT
    val bg = MaterialTheme.colorScheme.background

    when {
        state.notFound -> {
            ScreenScaffold(title = tr("Station", "Station"), onBack = onBack) { p -> ErrorState(tr("Cette station est introuvable dans le référentiel.", "This station cannot be found in the directory."), Modifier.padding(p)) }
            return
        }
        state.station == null -> {
            ScreenScaffold(title = tr("Station", "Station"), onBack = onBack) { p -> LoadingState(tr("Chargement de la station…", "Loading the station…"), Modifier.padding(p)) }
            return
        }
    }

    val ref = remember(stats.stats) { HydroStats.refValues((stats.stats as? StationStats.Discharge)?.stats) }
    val flowState = remember(ref, state.discharge?.latest) { state.discharge?.latest?.let { HydroStats.classify(it.value, ref) } }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(tab, expert) {
        if (expert && tab == 1) vm.openHistory()
        if (expert && tab == 2) vm.loadStats()
        if (expert && tab == ANALYSES_TAB) vm.loadAnalyses()
    }

    Column(Modifier.fillMaxSize().background(bg)) {
        StationHeader(
            state = state,
            flowState = flowState,
            favorite = favorite,
            expert = expert,
            bg = bg,
            onBack = onBack,
            onToggleFavorite = vm::toggleFavorite,
            onToggleReadingMode = onToggleReadingMode,
            onRefresh = vm::refresh,
        )
        // Tirer vers le bas pour actualiser (en plus du bouton de l'en-tête).
        if (expert) {
            SwipeTabs(TABS, tab, { tab = it }, bg) { page ->
                PullToRefresh(state.refreshing, vm::refresh) {
                    when (page) {
                        0 -> DirectTab(vm, state, ref, onOpenStation)
                        1 -> HistoryTab(vm, state)
                        2 -> StatsTab(vm, state, flowState)
                        ANALYSES_TAB -> AnalysesTab(vm)
                        else -> InfoTab(state, stats)
                    }
                }
            }
        } else {
            PullToRefresh(state.refreshing, vm::refresh) { PublicStationPage(vm, state, stats, ref, flowState, onOpenStation) }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PullToRefresh(refreshing: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) { content() }
}

@Composable
private fun StationHeader(
    state: StationUiState,
    flowState: FlowState?,
    favorite: Boolean,
    expert: Boolean,
    bg: Color,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleReadingMode: () -> Unit,
    onRefresh: () -> Unit,
) {
    val st = state.station ?: return
    val context = LocalContext.current
    val white85 = Color.White.copy(alpha = 0.85f)
    WaveHeader(background = bg, waveHeight = 22.dp) {
        Column(Modifier.statusBarsPadding().padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 34.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = tr("Retour", "Back"), tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(
                        st.riverLabel?.let { FrenchFormat.placeName(it) } ?: st.label,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val commune = st.communeLabel?.let { FrenchFormat.placeName(it) }
                    Text(
                        listOfNotNull(
                            st.label.takeIf { st.riverLabel != null },
                            commune?.let { c -> st.departmentCode?.let { "$c ($it)" } ?: c },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = white85,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onToggleReadingMode) {
                    Icon(
                        if (expert) Icons.Outlined.Science else Icons.Outlined.School,
                        contentDescription = if (expert) tr("Mode expert actif, passer en mode grand public", "Expert mode on, switch to general public mode") else tr("Mode grand public actif, passer en mode expert", "General public mode on, switch to expert mode"),
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (favorite) tr("Retirer des favoris", "Remove from favourites") else tr("Ajouter aux favoris", "Add to favourites"),
                        tint = Color.White,
                    )
                }
                IconButton(onClick = { shareStation(context, state) }) { Icon(Icons.Outlined.Share, contentDescription = tr("Partager", "Share"), tint = Color.White) }
            }
            val q = state.discharge?.latest
            val h = state.height?.latest
            val hasQ = q != null
            Row(Modifier.padding(start = 16.dp, top = 6.dp, end = 12.dp), verticalAlignment = Alignment.Bottom) {
                if (q != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = tr("Débit {0} mètres cubes par seconde", "Flow {0} cubic metres per second", (FrenchFormat.discharge(q.value))) },
                    ) {
                        Text(rollingDischarge(q.value), style = BigNumberStyle, color = Color.White)
                        Spacer(Modifier.width(4.dp))
                        Text("m³/s", style = MaterialTheme.typography.titleSmall, color = white85)
                    }
                    Spacer(Modifier.width(18.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        h?.let { FrenchFormat.height(it.value) } ?: "—",
                        style = if (hasQ) MaterialTheme.typography.headlineSmall else BigNumberStyle,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("m", style = MaterialTheme.typography.titleSmall, color = white85)
                }
                Spacer(Modifier.weight(1f))
                val trend = (state.discharge?.trend ?: state.height?.trend)?.main
                if (trend != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Icon(trendIcon(trend.direction), contentDescription = tr("Tendance {0}", "Trend {0}", trend.direction.label), tint = Color.White, modifier = Modifier.padding(bottom = 2.dp))
                        Text(trend.direction.label, style = MaterialTheme.typography.labelSmall, color = white85)
                    }
                }
            }
            Row(Modifier.padding(start = 16.dp, top = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val t = (q ?: h)?.time
                Text(
                    when {
                        t != null -> tr("Mesure {0} · temps réel brut", "Reading {0} · raw real-time", (FrenchDates.relative(t, state.now, state.zone)))
                        state.realtimeLoading -> tr("Recherche des mesures récentes…", "Looking for recent measurements…")
                        else -> tr("Aucune mesure récente sur 30 jours", "No recent measurement in 30 days")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = white85,
                    modifier = Modifier.weight(1f),
                )
                if (flowState != null) {
                    FlowStatePill(flowState, background = Color.White.copy(alpha = 0.9f))
                } else if (!state.realtimeLoading && t == null) {
                    IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Refresh, contentDescription = tr("Actualiser", "Refresh"), tint = Color.White) }
                }
            }
            if (!hasQ && h != null && !state.dailyLoading && state.daily.isEmpty()) {
                Text(
                    tr("Station de hauteur – pas de débit publié", "Level station – no flow published"),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp),
                )
            }
        }
    }
}

/** Lignes de référence proposées sur les graphiques de débit (valeurs calculées par HydroScope). */
internal fun refCandidates(ref: RefValues): List<fr.hydroscope.core.designsystem.charts.RefLine> = listOfNotNull(
    ref.module?.let { fr.hydroscope.core.designsystem.charts.RefLine(fr.hydroscope.core.model.i18n.tr("Module", "Mean annual flow"), it, fr.hydroscope.core.designsystem.Palette.Vert) },
    ref.qmna5?.let { fr.hydroscope.core.designsystem.charts.RefLine("QMNA5", it, fr.hydroscope.core.designsystem.EtatColors.Critique) },
    ref.q2?.let { fr.hydroscope.core.designsystem.charts.RefLine(fr.hydroscope.core.model.i18n.tr("Crue 2 ans", "2-year flood"), it, fr.hydroscope.core.designsystem.Palette.Canard) },
    ref.q5?.let { fr.hydroscope.core.designsystem.charts.RefLine(tr("Crue 5 ans", "5-year flood"), it, fr.hydroscope.core.designsystem.EtatColors.Crue) },
    ref.q10?.let { fr.hydroscope.core.designsystem.charts.RefLine(tr("Crue 10 ans", "10-year flood"), it, fr.hydroscope.core.designsystem.Palette.Marine) },
)

/**
 * Valeur du débit qui défile jusqu'à la mesure (animations activées). La valeur finale affichée,
 * et celle lue par l'accessibilité, est toujours la mesure exacte.
 */
@Composable
private fun rollingDischarge(value: Double): String {
    val motion = fr.hydroscope.core.designsystem.LocalMotion.current
    val anim = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (motion) 0f else value.toFloat()) }
    androidx.compose.runtime.LaunchedEffect(value) {
        if (motion) anim.animateTo(value.toFloat(), androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        else anim.snapTo(value.toFloat())
    }
    return if (!motion || anim.value == value.toFloat()) FrenchFormat.discharge(value) else FrenchFormat.discharge(anim.value.toDouble())
}
