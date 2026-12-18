package fr.hydroscope.app.feature.env

import fr.hydroscope.core.model.i18n.tr
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.env.EnvFavorite
import fr.hydroscope.core.model.premium.HistoryKind
import fr.hydroscope.core.model.premium.HistoryWindow
import fr.hydroscope.app.env.EnvKind
import fr.hydroscope.app.env.QualityStation
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.ui.SwipeTabs
import fr.hydroscope.app.util.shortCause
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.designsystem.KeyValue
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.charts.Band
import fr.hydroscope.core.designsystem.charts.LineChart
import fr.hydroscope.core.designsystem.charts.TimeAxis
import fr.hydroscope.core.designsystem.charts.XY
import fr.hydroscope.core.hydrology.BioIndex
import fr.hydroscope.core.hydrology.BioResult
import fr.hydroscope.core.hydrology.FishResult
import fr.hydroscope.core.hydrology.GridLimits
import fr.hydroscope.core.hydrology.QualityClass
import fr.hydroscope.core.hydrology.QualityGrid
import fr.hydroscope.core.hydrology.QualityParam
import fr.hydroscope.core.hydrology.QualityResult
import fr.hydroscope.core.hydrology.QualityStats
import fr.hydroscope.core.model.ReadingMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** Couleur des stations « physico-chimie » sur la carte. */
val QUALITY_COLOR = Color(0xFF00897B)
/** Couleur des stations « macroinvertébrés » sur la carte. */
val BIO_COLOR = Color(0xFF8D6E63)
/** Couleur des stations « poissons » sur la carte. */
val FISH_COLOR = Color(0xFF5C6BC0)

fun QualityClass.color(): Color = Color(argb)

/** Valeur lisible : « < 0,01 » sous le seuil de quantification ; décimales élargies pour les petites valeurs. */
fun formatQuality(r: QualityResult): String {
    val v = r.value
    var d = r.param.decimals
    while (d < 3 && v != 0.0 && kotlin.math.abs(v) < Math.pow(10.0, -d.toDouble())) d++
    return (if (r.belowLq) "< " else "") + FrenchFormat.number(v, d)
}

/** Unité affichée : celle publiée avec l'analyse (« mg(NO3)/L »), sauf pour le pH qui n'en a pas. */
fun qualityUnit(r: QualityResult): String = when {
    r.param == QualityParam.PH -> ""
    !r.unit.isNullOrBlank() -> r.unit!!
    else -> r.param.unit
}

/** Bandes de couleur des classes d'une grille, pour le fond des graphiques. */
fun bandsOf(l: GridLimits, grid: QualityGrid): List<Band> {
    fun c(i: Int) = grid.displayClass(QualityClass.entries[i]).color()
    val s = l.limits
    val out = ArrayList<Band>()
    if (l.decreasing) {
        out += Band(s[0], null, c(0))
        for (i in 1 until s.size) out += Band(s[i], s[i - 1], c(i))
        out += Band(null, s.last(), c(s.size))
    } else {
        val low = l.lowSide
        out += Band(low?.get(0), s[0], c(0))
        for (i in 1 until s.size) out += Band(s[i - 1], s[i], c(i))
        out += Band(s.last(), null, c(s.size))
        if (low != null) {
            for (i in 1 until low.size) out += Band(low[i], low[i - 1], c(i))
            out += Band(null, low.last(), c(low.size))
        }
    }
    return out
}

@Composable
fun ClassPill(label: String, cls: QualityClass, modifier: Modifier = Modifier) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = if (cls.darkText) Color(0xFF1B1F24) else Color.White,
        modifier = modifier.background(cls.color(), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

data class QualityUiState(
    val station: QualityStation? = null,
    val results: List<QualityResult> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val bio: List<BioResult> = emptyList(),
    val bioError: String? = null,
    val fish: List<FishResult> = emptyList(),
    val fishError: String? = null,
    val bioLoading: Boolean = true,
    /** Version gratuite : première date affichée (fenêtre gratuite), null en Premium. */
    val freeFrom: LocalDate? = null,
)

class QualityViewModel(private val c: AppContainer, private val code: String) : ViewModel() {
    private val _state = MutableStateFlow(QualityUiState())
    val state: StateFlow<QualityUiState> = _state
    private val fav = EnvFavorite(EnvKind.QUALITE, code)
    val favorite: StateFlow<Boolean> = c.envFavorites.observe().map { fav in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun toggleFavorite() = viewModelScope.launch {
        val add = !favorite.value
        if (!add || c.premium.guardFavoriteAdd()) c.envFavorites.set(fav, add)
    }

    init {
        viewModelScope.launch { c.quality.station(code)?.let { st -> _state.update { it.copy(station = st) } } }
        viewModelScope.launch {
            val r = c.quality.results(code)
            // Droits : fenêtre gratuite (dernière analyse toujours visible avec sa date).
            val from = c.premium.entitlementNow().historyStart(HistoryKind.WATER_QUALITY, LocalDate.now())
            _state.update {
                it.copy(
                    results = HistoryWindow.apply(r.getOrNull().orEmpty(), from) { x -> x.day }, loading = false, freeFrom = from,
                    error = r.exceptionOrNull()?.let { e -> tr("Analyses indisponibles pour le moment (Hub'Eau Qualité des cours d'eau : ${e.shortCause()}).", "Analyses unavailable for now (Hub'Eau River water quality: ${e.shortCause()}).") },
                )
            }
        }
        viewModelScope.launch {
            val b = c.quality.biology(code)
            val f = c.quality.fish(code)
            val e = c.premium.entitlementNow()
            val bioFrom = e.historyStart(HistoryKind.BIOLOGY, LocalDate.now())
            val fishFrom = e.historyStart(HistoryKind.FISH, LocalDate.now())
            _state.update {
                it.copy(
                    bio = HistoryWindow.apply(b.getOrNull().orEmpty(), bioFrom) { x -> x.day },
                    fish = HistoryWindow.apply(f.getOrNull().orEmpty(), fishFrom) { x -> x.day },
                    bioLoading = false, freeFrom = it.freeFrom ?: bioFrom,
                    bioError = b.exceptionOrNull()?.let { e -> tr("Hydrobiologie indisponible pour le moment (${e.shortCause()}).", "Hydrobiology unavailable for now (${e.shortCause()}).") },
                    fishError = f.exceptionOrNull()?.let { e -> tr("Pêches indisponibles pour le moment (${e.shortCause()}).", "Fishing surveys unavailable for now (${e.shortCause()}).") },
                )
            }
        }
    }
}

/** Onglets de la fiche : chaque famille de données a sa page (demande du 11/12/2026). */
private enum class QualityTab(val title: String) { PHYSICO(tr("Physico-chimie", "Physico-chemistry")), MACROINV(tr("Macroinvertébrés", "Macroinvertebrates")), POISSONS(tr("Poissons", "Fish")), INFOS(tr("Infos", "Info")) }

@Composable
fun QualityScreen(code: String, readingMode: ReadingMode, onToggleReadingMode: () -> Unit, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: QualityViewModel = viewModel(key = "qualite:$code") { QualityViewModel(container, code) }
    val s by vm.state.collectAsStateWithLifecycle()
    val favorite by vm.favorite.collectAsStateWithLifecycle()
    val expert = readingMode == ReadingMode.EXPERT
    val bg = MaterialTheme.colorScheme.background
    val st = s.station
    val title = st?.libelle?.let { FrenchFormat.placeName(it) } ?: code
    val lastSample = remember(s.results) { QualityStats.lastSample(s.results) }
    val lastBio = remember(s.bio) { s.bio.maxOfOrNull { it.day } }
    val lastFish = remember(s.fish) { s.fish.maxOfOrNull { it.day } }
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().background(bg)) {
        EnvHeader(
            title = title,
            subtitle = listOfNotNull(tr("Qualité de l'eau", "Water quality"), st?.coursEau, st?.departement?.let { "($it)" }).joinToString(" · "),
            bg = bg,
            onBack = onBack,
            favorite = favorite,
            onToggleFavorite = { vm.toggleFavorite() },
        ) {
            Text(
                tr("Derniers résultats publiés", "Latest published results"),
                style = MaterialTheme.typography.titleSmall, color = Color.White,
            )
            val white85 = Color.White.copy(alpha = 0.85f)
            fun line(label: String, d: LocalDate?, loading: Boolean) = tr("$label : ", "$label: ") + when {
                d != null -> FrenchDates.day(d)
                loading -> tr("recherche…", "searching…")
                else -> tr("aucun", "none")
            }
            Text(line("Physico-chimie", lastSample, s.loading), style = MaterialTheme.typography.bodySmall, color = white85)
            Text(line(tr("Macroinvertébrés et flore", "Macroinvertebrates and flora"), lastBio, s.bioLoading), style = MaterialTheme.typography.bodySmall, color = white85)
            Text(line(tr("Poissons", "Fish"), lastFish, s.bioLoading), style = MaterialTheme.typography.bodySmall, color = white85)
        }
        SwipeTabs(
            titles = QualityTab.entries.map { it.title },
            selected = tab,
            onSelected = { tab = it },
            background = bg,
        ) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (QualityTab.entries[page]) {
                    QualityTab.PHYSICO -> PhysicoTab(s, lastSample)
                    QualityTab.MACROINV -> BiologyTab(s, expert, onToggleReadingMode)
                    QualityTab.POISSONS -> FishTab(s, expert, onToggleReadingMode)
                    QualityTab.INFOS -> InfoTab(code, st, title)
                }
                Spacer(Modifier.height(8.dp).navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun PhysicoTab(s: QualityUiState, lastSample: LocalDate?) {
    val ctx = LocalContext.current
    val latest = remember(s.results) { QualityStats.latest(s.results) }
    val today = LocalDate.now(Zones.PARIS)
    val hasBacterio = latest.any { it.param == QualityParam.E_COLI || it.param == QualityParam.ENTEROCOQUES }
    val grids = listOfNotNull(QualityGrid.DCE, QualityGrid.SEQ_EAU, QualityGrid.BAIGNADE.takeIf { hasBacterio })
    var gridName by rememberSaveable { mutableStateOf(QualityGrid.DCE.name) }
    val grid = QualityGrid.valueOf(gridName).takeIf { it in grids } ?: QualityGrid.DCE

    s.freeFrom?.let { ff ->
        fr.hydroscope.app.feature.premium.PremiumHint(
            tr("Version gratuite : résultats depuis le ${FrenchDates.day(ff)} (${fr.hydroscope.core.model.premium.FreeLimits.windowLabel(HistoryKind.WATER_QUALITY)}) et dernier résultat disponible. Historique complet avec Premium.", "Free version: results since ${FrenchDates.day(ff)} (${fr.hydroscope.core.model.premium.FreeLimits.windowLabel(HistoryKind.WATER_QUALITY)}) and the latest available result. Full history with Premium."),
            fr.hydroscope.app.premium.LimitPrompt.HISTORY,
        )
    }
    if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
    s.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses.readable(), modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
    if (lastSample != null) {
        val months = ChronoUnit.MONTHS.between(lastSample, today)
        Text(
            tr("Dernier prélèvement publié : ${FrenchDates.day(lastSample)}", "Latest published sample: ${FrenchDates.day(lastSample)}") +
                if (months >= 2) tr(" (il y a $months mois : les analyses de laboratoire sont publiées avec plusieurs mois de retard).", " ($months months ago: laboratory analyses are published several months late).") else ".",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
    }

    if (latest.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            grids.forEach { g -> FilterChip(selected = g == grid, onClick = { gridName = g.name }, label = { Text(g.label) }) }
        }
    }

    var paramName by rememberSaveable { mutableStateOf<String?>(null) }
    val withSeries = remember(s.results) { QualityParam.entries.filter { p -> QualityStats.series(s.results, p).size >= 2 } }
    val param = paramName?.let { n -> QualityParam.entries.firstOrNull { it.name == n } } ?: withSeries.firstOrNull()

    if (latest.isNotEmpty()) {
        SectionCard(tr("Dernières analyses", "Latest analyses"), subtitle = tr("Classe selon la grille « ${grid.short} » · toucher un paramètre pour son historique", "Class according to the “${grid.short}” grid · tap a parameter for its history")) {
            latest.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider()
                QualityRow(r, grid, showDate = r.day != lastSample, selected = r.param == param) { paramName = r.param.name }
            }
            Text(
                tr("Une analyse isolée n'est pas un état officiel : voir les classes par année ci-dessous.", "A single analysis is not an official status: see the classes by year below."),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
            )
        }
        YearTable(s.results, grid)
    }

    if (param != null) {
        val series = remember(s.results, param) { QualityStats.series(s.results, param) }
        val unit = series.lastOrNull()?.let { qualityUnit(it) } ?: param.unit
        val limits = grid.limits(param)
        val bandsOk = limits != null && series.all { it.classIn(grid) != null || it.belowLq }
        SectionCard(param.label, subtitle = tr("${series.size} analyses depuis ${series.firstOrNull()?.day?.year ?: "—"}", "${series.size} analyses since ${series.firstOrNull()?.day?.year ?: "—"}") + if (unit.isNotBlank()) " · $unit" else "") {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                withSeries.forEach { p -> FilterChip(selected = p == param, onClick = { paramName = p.name }, label = { Text(p.label) }) }
            }
            LineChart(
                points = series.map { XY(it.day.atStartOfDay(ZoneOffset.UTC).toEpochSecond().toDouble(), it.value) },
                xAxis = remember { TimeAxis(ZoneOffset.UTC, withTime = false) },
                yFormatter = { FrenchFormat.number(it, param.decimals) },
                unit = unit,
                color = MaterialTheme.colorScheme.onSurface,
                height = 240.dp,
                showPoints = true,
                bands = if (bandsOk && limits != null) bandsOf(limits, grid) else emptyList(),
                description = tr("Historique des analyses : ${param.label}", "Analysis history: ${param.label}"),
            )
            if (bandsOk && limits != null) {
                ClassLegend(grid, param)
                limits.note?.let { Text(tr("Grille ${grid.short} : $it.", "${grid.short} grid: $it."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                Text(
                    if (limits == null) tr("Pas de classes pour ce paramètre dans la grille « ${grid.short} ».", "No classes for this parameter in the “${grid.short}” grid.") else tr("Unité publiée différente de celle de la grille : pas de classes.", "Published unit differs from the grid's: no classes."),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(param.help, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            if (series.any { it.belowLq }) {
                Text(
                    tr("Les points « < » sont placés au seuil de quantification du laboratoire : la valeur réelle est plus basse.", "Points marked “<” are placed at the laboratory's quantification limit: the real value is lower."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    } else if (!s.loading && s.error == null && latest.isEmpty()) {
        SectionCard(null) {
            Text(
                tr("Aucune analyse des paramètres suivis (nitrates, phosphore, oxygène…) n'est publiée pour cette station depuis 10 ans.", "No analysis of the monitored parameters (nitrates, phosphorus, oxygen…) has been published for this station in 10 years."),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    if (latest.isNotEmpty()) {
        SectionCard(tr("Comprendre", "Understand")) {
            Text(
                tr("Analyses de laboratoire sur des prélèvements ponctuels (souvent une fois par mois ou moins), publiées par les agences de l'eau ", "Laboratory analyses of spot samples (often once a month or less), published by the water agencies ") +
                    tr("et leurs partenaires plusieurs mois après le prélèvement.", "and their partners several months after sampling."),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(tr("Grille « ${grid.short} » : ${grid.source}", "“${grid.short}” grid: ${grid.source}"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            Text(grid.rule, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            Text(
                tr("Les classes calculées ici sont indicatives : l'état officiel d'une masse d'eau est évalué par les agences de l'eau sur plusieurs années ", "The classes calculated here are indicative: the official status of a water body is assessed by the water agencies over several years ") +
                    tr("et l'ensemble des paramètres. Ce n'est pas non plus la qualité de l'eau du robinet ni le classement officiel des sites de baignade (ARS).", "and all parameters. Nor is it tap water quality or the official classification of bathing sites (ARS)."),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
            )
            Row {
                TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, "https://naiades.eaufrance.fr".toUri())) } }) { Text(tr("Site Naïades", "Naïades website")) }
                if (grid == QualityGrid.BAIGNADE) {
                    TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, "https://baignades.sante.gouv.fr".toUri())) } }) { Text(tr("Sites de baignade", "Bathing sites")) }
                }
            }
        }
    }
}

@Composable
private fun InfoTab(code: String, st: QualityStation?, title: String) {
    val ctx = LocalContext.current
    if (st != null) {
        SectionCard(tr("La station", "The station")) {
            st.localisation?.takeIf { it.isNotBlank() }?.let { KeyValue(tr("Localisation", "Location"), it) }
            st.commune?.let { KeyValue(tr("Commune", "Town"), FrenchFormat.placeName(it) + (st.departement?.let { d -> " ($d)" } ?: "")) }
            st.coursEau?.let { KeyValue(tr("Cours d'eau", "River"), it) }
            st.masseEau?.let { KeyValue(tr("Masse d'eau", "Water body"), it) }
            st.sousBassin?.let { KeyValue("Sous-bassin", it) }
            st.altitude?.let { KeyValue(tr("Altitude", "Altitude"), "${FrenchFormat.number(it, 0)} m") }
            KeyValue(tr("Code", "Code"), st.code)
            val lat = st.latitude
            val lon = st.longitude
            if (lat != null && lon != null) {
                TextButton(onClick = { openMap(ctx, lat, lon, title) }) { Icon(Icons.Outlined.Map, null); Text(tr("  Plans", "  Maps")) }
            }
        }
    }
    Text(
        tr("Sources : Hub'Eau Qualité des cours d'eau (Naïades), Hydrobiologie et État piscicole (OFB), station $code. Valeurs publiées, non retouchées ; ", "Sources: Hub'Eau River water quality (Naïades), Hydrobiology and Fish status (OFB), station $code. Published values, unaltered; ") +
            tr("les valeurs qualifiées « incorrectes » par le producteur sont écartées.", "values qualified as “incorrect” by the producer are excluded."),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(20.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClassLegend(grid: QualityGrid, p: QualityParam) {
    val classes = when (grid) {
        QualityGrid.BAIGNADE -> listOf(QualityClass.TRES_BON, QualityClass.BON, QualityClass.MOYEN)
        else -> QualityClass.entries.take((grid.limits(p)?.limits?.size ?: 4) + 1)
    }
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        classes.forEach { c -> ClassPill(grid.label(c, p), grid.displayClass(c)) }
    }
}

@Composable
private fun QualityRow(r: QualityResult, grid: QualityGrid, showDate: Boolean, selected: Boolean, onClick: () -> Unit) {
    val cls = r.classIn(grid)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(r.param.label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                if (cls != null) ClassPill(grid.label(cls, r.param), grid.displayClass(cls))
                if (showDate) {
                    Text(
                        (if (cls != null) "  " else "") + tr("le ${FrenchDates.day(r.day)}", "on ${FrenchDates.day(r.day)}"),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(
            formatQuality(r) + qualityUnit(r).let { if (it.isBlank()) "" else " $it" },
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}

/** Tableau des classes par année (règle de la grille), une case colorée par paramètre et par année. */
@Composable
private fun YearTable(results: List<QualityResult>, grid: QualityGrid) {
    val rows = remember(results, grid) {
        QualityParam.entries.mapNotNull { p ->
            if (grid.limits(p) == null) null else QualityStats.years(grid, p, results).takeIf { it.isNotEmpty() }?.let { p to it }
        }
    }
    if (rows.isEmpty()) return
    val years = rows.flatMap { r -> r.second.map { it.year } }.distinct().sorted().takeLast(6)
    SectionCard(tr("Classes par année", "Classes by year"), subtitle = tr("Grille ${grid.short}, d'après les analyses publiées", "${grid.short} grid, based on published analyses")) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Spacer(Modifier.weight(1.6f))
            years.forEach { y -> Text("$y", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        rows.forEach { (p, ys) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.weight(1.6f))
                years.forEach { y ->
                    val c = ys.firstOrNull { it.year == y }?.cls?.let { grid.displayClass(it) }
                    Box(Modifier.weight(1f).padding(horizontal = 2.dp).height(18.dp).background(c?.color() ?: Color.Transparent, RoundedCornerShape(4.dp)))
                }
            }
        }
        Text(
            grid.rule + tr(" Case vide : pas d'analyse cette année-là. Classes indicatives calculées par HydroScope.", " Empty cell: no analysis that year. Indicative classes calculated by HydroScope."),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun ExpertHint(onToggleReadingMode: () -> Unit) {
    TextButton(onClick = onToggleReadingMode) { Text(tr("Voir le détail en mode expert", "See details in expert mode")) }
}

@Composable
private fun PublicHint(onToggleReadingMode: () -> Unit) {
    TextButton(onClick = onToggleReadingMode, modifier = Modifier.padding(horizontal = 8.dp)) { Text(tr("Revenir au mode grand public", "Back to general public mode")) }
}

/**
 * Pastilles de classe d'un indice biologique. Quand la taille du cours d'eau change la classe
 * (IBG), une ligne par grille sous le nom de l'indice.
 */
@Composable
private fun BioClassPills(i: BioIndex, v: Double) {
    val single = i.classOf(v)
    if (single != null) {
        ClassPill(single.label, single)
    } else {
        Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            i.classes(v).forEach { (g, c) ->
                Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    ClassPill(c.label, c)
                    Text(tr("  si ${g.name ?: ""}", "  if ${g.name ?: ""}"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Légende : limites de chaque grille d'un indice (note décroissante). */
@Composable
private fun BioLegend(i: BioIndex) {
    Column(Modifier.padding(top = 6.dp)) {
        i.grids.forEach { g ->
            val n = g.limits.map { FrenchFormat.number(it, if (i == BioIndex.I2M2) 3 else if (it % 1.0 == 0.0) 0 else 1) }
            val ops = if (g.strict) ">" else "≥"
            Text(
                (g.name?.let { tr("IBG, $it : ", "IBG, $it: ") } ?: "") +
                    tr("très bon $ops ${n[0]} · bon $ops ${n[1]} · moyen $ops ${n[2]} · médiocre $ops ${n[3]} · mauvais en dessous", "very good $ops ${n[0]} · good $ops ${n[1]} · moderate $ops ${n[2]} · poor $ops ${n[3]} · bad below"),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BiologyTab(s: QualityUiState, expert: Boolean, onToggleReadingMode: () -> Unit) {
    s.freeFrom?.let { ff ->
        fr.hydroscope.app.feature.premium.PremiumHint(
            tr("Version gratuite : résultats depuis le ${FrenchDates.day(ff)} (${fr.hydroscope.core.model.premium.FreeLimits.windowLabel(HistoryKind.WATER_QUALITY)}) et dernier résultat disponible. Historique complet avec Premium.", "Free version: results since ${FrenchDates.day(ff)} (${fr.hydroscope.core.model.premium.FreeLimits.windowLabel(HistoryKind.WATER_QUALITY)}) and the latest available result. Full history with Premium."),
            fr.hydroscope.app.premium.LimitPrompt.HISTORY,
        )
    }
    if (s.bioLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
    s.bioError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses.readable(), modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
    if (s.bio.isEmpty()) {
        if (!s.bioLoading && s.bioError == null) {
            SectionCard(null) { Text(tr("Aucun indice biologique (I2M2, IBG, IBD, IBMR) publié pour cette station.", "No biological index (I2M2, IBG, IBD, IBMR) published for this station."), style = MaterialTheme.typography.bodyMedium) }
        }
        return
    }
    val shown = BioIndex.entries.filter { i -> s.bio.any { it.index == i } }
    SectionCard(tr("Derniers indices", "Latest indices"), subtitle = tr("Hub'Eau Hydrobiologie · ${s.bio.map { it.day }.distinct().size} prélèvements", "Hub'Eau Hydrobiology · ${s.bio.map { it.day }.distinct().size} samples")) {
        shown.forEachIndexed { n, i ->
            val last = s.bio.filter { it.index == i }.maxBy { it.day }
            if (n > 0) HorizontalDivider()
            val single = i.classOf(last.value) != null
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = if (single) 8.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${i.short} · ${i.group}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        tr("${FrenchFormat.number(last.value, i.decimals)} le ${FrenchDates.day(last.day)}", "${FrenchFormat.number(last.value, i.decimals)} on ${FrenchDates.day(last.day)}"),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (single) BioClassPills(i, last.value)
            }
            if (!single) Box(Modifier.padding(bottom = 8.dp)) { BioClassPills(i, last.value) }
        }
        Text(
            tr("Plus la note est haute, meilleur est l'état. I2M2 : macroinvertébrés (insectes, mollusques…) ; IBG : ancien indice macroinvertébrés sur 20 ; ", "The higher the score, the better the status. I2M2: macroinvertebrates (insects, molluscs…); IBG: former macroinvertebrate index out of 20; ") +
                tr("IBD : algues diatomées ; IBMR : plantes aquatiques (niveau trophique).", "IBD: diatom algae; IBMR: aquatic plants (trophic level)."),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
        )
    }
    if (!expert) {
        ExpertHint(onToggleReadingMode)
        return
    }
    var indexName by rememberSaveable { mutableStateOf<String?>(null) }
    val index = indexName?.let { n -> shown.firstOrNull { it.name == n } } ?: shown.first()
    val series = s.bio.filter { it.index == index }.sortedBy { it.day }
    var gridIdx by rememberSaveable { mutableStateOf(0) }
    val grid = index.grids.getOrElse(gridIdx) { index.grids.first() }
    SectionCard(index.label, subtitle = tr("${series.size} valeurs depuis ${series.firstOrNull()?.day?.year ?: "—"}", "${series.size} values since ${series.firstOrNull()?.day?.year ?: "—"}")) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.forEach { i -> FilterChip(selected = i == index, onClick = { indexName = i.name }, label = { Text(i.short) }) }
        }
        if (index.grids.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                index.grids.forEachIndexed { k, g -> FilterChip(selected = g == grid, onClick = { gridIdx = k }, label = { Text(g.name ?: "") }) }
            }
        }
        if (series.size >= 2) {
            LineChart(
                points = series.map { XY(it.day.atStartOfDay(ZoneOffset.UTC).toEpochSecond().toDouble(), it.value) },
                xAxis = remember { TimeAxis(ZoneOffset.UTC, withTime = false) },
                yFormatter = { FrenchFormat.number(it, if (index == BioIndex.I2M2) 2 else 0) },
                unit = index.short,
                color = MaterialTheme.colorScheme.onSurface,
                height = 220.dp,
                showPoints = true,
                bands = bandsOf(GridLimits(grid.limits, "", decreasing = true), QualityGrid.DCE),
                description = tr("Historique : ${index.label}", "History: ${index.label}"),
                modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            Text(tr("Une seule valeur publiée : pas de graphique.", "Only one published value: no chart."), style = MaterialTheme.typography.bodySmall)
        }
        BioLegend(index)
        Text(index.gridSource, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
    val byDay = s.bio.groupBy { it.day }.toSortedMap(compareByDescending { it })
    SectionCard(tr("Indices par prélèvement", "Indices by sample"), subtitle = tr("12 plus récents", "12 most recent")) {
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
            Text(tr("Date", "Date"), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.3f))
            shown.forEach { Text(it.short, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f)) }
        }
        HorizontalDivider()
        byDay.entries.take(12).forEach { (d, l) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(FrenchDates.day(d), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.3f))
                shown.forEach { i ->
                    val v = l.firstOrNull { it.index == i }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        if (v != null) {
                            val c = i.classOf(v.value)
                            if (c != null) ClassPill(FrenchFormat.number(v.value, i.decimals), c)
                            else Text(FrenchFormat.number(v.value, i.decimals), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        Text(
            tr("Valeur sans couleur : l'IBG change de classe selon la taille du cours d'eau (voir ci-dessus).", "Uncoloured value: the IBG class depends on the river size (see above)."),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
        )
    }
    PublicHint(onToggleReadingMode)
}

@Composable
private fun FishTab(s: QualityUiState, expert: Boolean, onToggleReadingMode: () -> Unit) {
    s.freeFrom?.let { ff ->
        fr.hydroscope.app.feature.premium.PremiumHint(
            tr("Version gratuite : résultats depuis le ${FrenchDates.day(ff)} (${fr.hydroscope.core.model.premium.FreeLimits.windowLabel(HistoryKind.WATER_QUALITY)}) et dernier résultat disponible. Historique complet avec Premium.", "Free version: results since ${FrenchDates.day(ff)} (${fr.hydroscope.core.model.premium.FreeLimits.windowLabel(HistoryKind.WATER_QUALITY)}) and the latest available result. Full history with Premium."),
            fr.hydroscope.app.premium.LimitPrompt.HISTORY,
        )
    }
    if (s.bioLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
    s.fishError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses.readable(), modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
    if (s.fish.isEmpty()) {
        if (!s.bioLoading && s.fishError == null) {
            SectionCard(null) { Text(tr("Aucune pêche électrique de l'OFB publiée pour cette station.", "No OFB electrofishing survey published for this station."), style = MaterialTheme.typography.bodyMedium) }
        }
        return
    }
    val last = s.fish.last()
    SectionCard(tr("Indice poissons rivière (IPR)", "River fish index (IPR)"), subtitle = tr("Pêches électriques de l'OFB · ${s.fish.size} opérations", "OFB electrofishing surveys · ${s.fish.size} operations")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("Pêche du ${FrenchDates.day(last.day)}", "Survey of ${FrenchDates.day(last.day)}") + (last.ipr?.let { tr(" : IPR ${FrenchFormat.number(it, 1)}  ", ": IPR ${FrenchFormat.number(it, 1)}  ") } ?: "  "),
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
            )
            last.cls?.let { ClassPill(it.label, it) }
        }
        Text(
            tr("Plus la note est basse, plus le peuplement de poissons est proche de celui attendu sans perturbation. Note et classe calculées et publiées par l'OFB.", "The lower the score, the closer the fish population is to what is expected without disturbance. Score and class calculated and published by the OFB."),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            tr("Classes (arrêté du 27 juillet 2018, cas général) : très bon < 5 · bon < 16 · moyen < 25 · médiocre < 36 · mauvais au-delà ; ", "Classes (order of 27 July 2018, general case): very good < 5 · good < 16 · moderate < 25 · poor < 36 · bad above; ") +
                "${FishResult.IPR_LIMITS.note}.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
        )
    }
    if (!expert) {
        ExpertHint(onToggleReadingMode)
        return
    }
    val withIpr = s.fish.mapNotNull { f -> f.ipr?.let { f to it } }
    SectionCard(tr("Historique de l'IPR", "IPR history"), subtitle = tr("${withIpr.size} notes publiées", "${withIpr.size} published scores")) {
        if (withIpr.size >= 2) {
            LineChart(
                points = withIpr.map { (f, v) -> XY(f.day.atStartOfDay(ZoneOffset.UTC).toEpochSecond().toDouble(), v) },
                xAxis = remember { TimeAxis(ZoneOffset.UTC, withTime = false) },
                yFormatter = { FrenchFormat.number(it, 0) },
                unit = "IPR",
                color = MaterialTheme.colorScheme.onSurface,
                height = 220.dp,
                showPoints = true,
                bands = bandsOf(FishResult.IPR_LIMITS, QualityGrid.DCE),
                description = tr("Historique de l'IPR", "IPR history"),
            )
        } else {
            Text(tr("Une seule note publiée : pas de graphique.", "Only one published score: no chart."), style = MaterialTheme.typography.bodySmall)
        }
    }
    SectionCard(tr("Pêches", "Surveys"), subtitle = tr("12 plus récentes", "12 most recent")) {
        s.fish.reversed().take(12).forEach { f ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(FrenchDates.day(f.day), style = MaterialTheme.typography.bodySmall)
                    f.protocol?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                }
                Text(f.ipr?.let { FrenchFormat.number(it, 1) + "  " } ?: "—  ", style = MaterialTheme.typography.bodyMedium)
                f.cls?.let { ClassPill(it.label, it) }
            }
        }
    }
    PublicHint(onToggleReadingMode)
}
