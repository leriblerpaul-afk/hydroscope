package fr.hydroscope.app.feature.env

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
import fr.hydroscope.app.env.EnvKind
import fr.hydroscope.app.env.QualityStation
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.util.shortCause
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.designsystem.EtatColors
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
)

class QualityViewModel(private val c: AppContainer, private val code: String) : ViewModel() {
    private val _state = MutableStateFlow(QualityUiState())
    val state: StateFlow<QualityUiState> = _state
    private val fav = EnvFavorite(EnvKind.QUALITE, code)
    val favorite: StateFlow<Boolean> = c.envFavorites.observe().map { fav in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun toggleFavorite() = viewModelScope.launch { c.envFavorites.set(fav, !favorite.value) }

    init {
        viewModelScope.launch { c.quality.station(code)?.let { st -> _state.update { it.copy(station = st) } } }
        viewModelScope.launch {
            val r = c.quality.results(code)
            _state.update {
                it.copy(
                    results = r.getOrNull().orEmpty(), loading = false,
                    error = r.exceptionOrNull()?.let { e -> "Analyses indisponibles pour le moment (Hub'Eau Qualité des cours d'eau : ${e.shortCause()})." },
                )
            }
        }
        viewModelScope.launch {
            val b = c.quality.biology(code)
            val f = c.quality.fish(code)
            _state.update {
                it.copy(
                    bio = b.getOrNull().orEmpty(), fish = f.getOrNull().orEmpty(), bioLoading = false,
                    bioError = b.exceptionOrNull()?.let { e -> "Hydrobiologie indisponible pour le moment (${e.shortCause()})." },
                    fishError = f.exceptionOrNull()?.let { e -> "Pêches indisponibles pour le moment (${e.shortCause()})." },
                )
            }
        }
    }
}

@Composable
fun QualityScreen(code: String, readingMode: ReadingMode, onToggleReadingMode: () -> Unit, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: QualityViewModel = viewModel(key = "qualite:$code") { QualityViewModel(container, code) }
    val s by vm.state.collectAsStateWithLifecycle()
    val favorite by vm.favorite.collectAsStateWithLifecycle()
    val expert = readingMode == ReadingMode.EXPERT
    val bg = MaterialTheme.colorScheme.background
    val ctx = LocalContext.current
    val st = s.station
    val title = st?.libelle?.let { FrenchFormat.placeName(it) } ?: code
    val latest = remember(s.results) { QualityStats.latest(s.results) }
    val lastSample = remember(s.results) { QualityStats.lastSample(s.results) }
    val today = LocalDate.now(Zones.PARIS)
    val hasBacterio = latest.any { it.param == QualityParam.E_COLI || it.param == QualityParam.ENTEROCOQUES }
    val grids = listOfNotNull(QualityGrid.DCE, QualityGrid.SEQ_EAU, QualityGrid.BAIGNADE.takeIf { hasBacterio })
    var gridName by rememberSaveable { mutableStateOf(QualityGrid.DCE.name) }
    val grid = QualityGrid.valueOf(gridName).takeIf { it in grids } ?: QualityGrid.DCE
    Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState())) {
        EnvHeader(
            title = title,
            subtitle = listOfNotNull("Qualité de l'eau", st?.coursEau, st?.departement?.let { "($it)" }).joinToString(" · "),
            bg = bg,
            onBack = onBack,
            favorite = favorite,
            onToggleFavorite = { vm.toggleFavorite() },
        ) {
            Text(
                when {
                    lastSample != null -> "Dernier prélèvement publié : ${FrenchDates.day(lastSample)}"
                    s.loading -> "Recherche des analyses…"
                    s.error != null -> "Analyses indisponibles pour le moment"
                    else -> "Pas d'analyse physico-chimique publiée depuis 10 ans"
                },
                style = MaterialTheme.typography.titleSmall, color = Color.White,
            )
            if (lastSample != null) {
                val months = ChronoUnit.MONTHS.between(lastSample, today)
                if (months >= 2) {
                    Text(
                        "Il y a $months mois : les analyses de laboratoire sont publiées avec plusieurs mois de retard.",
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
        s.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses, modifier = Modifier.padding(horizontal = 20.dp)) }

        if (latest.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                grids.forEach { g -> FilterChip(selected = g == grid, onClick = { gridName = g.name }, label = { Text(g.label) }) }
            }
        }

        var paramName by rememberSaveable { mutableStateOf<String?>(null) }
        val withSeries = remember(s.results) { QualityParam.entries.filter { p -> QualityStats.series(s.results, p).size >= 2 } }
        val param = paramName?.let { n -> QualityParam.entries.firstOrNull { it.name == n } } ?: withSeries.firstOrNull()

        if (latest.isNotEmpty()) {
            SectionCard("Dernières analyses", subtitle = "Classe selon la grille « ${grid.short} » · toucher un paramètre pour son historique") {
                latest.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider()
                    QualityRow(r, grid, showDate = r.day != lastSample, selected = r.param == param) { paramName = r.param.name }
                }
                Text(
                    "Une analyse isolée n'est pas un état officiel : voir les classes par année ci-dessous.",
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
            SectionCard(param.label, subtitle = "${series.size} analyses depuis ${series.firstOrNull()?.day?.year ?: "—"}" + if (unit.isNotBlank()) " · $unit" else "") {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    withSeries.forEach { p -> FilterChip(selected = p == param, onClick = { paramName = p.name }, label = { Text(p.label) }) }
                }
                LineChart(
                    points = series.map { XY(it.day.atStartOfDay(ZoneOffset.UTC).toEpochSecond().toDouble(), it.value) },
                    xAxis = remember { TimeAxis(ZoneOffset.UTC, withTime = false) },
                    yFormatter = { FrenchFormat.number(it, param.decimals) },
                    unit = unit,
                    color = Color(0xFF263238),
                    height = 240.dp,
                    showPoints = true,
                    bands = if (bandsOk && limits != null) bandsOf(limits, grid) else emptyList(),
                    description = "Historique des analyses : ${param.label}",
                )
                if (bandsOk && limits != null) {
                    ClassLegend(grid, param)
                    limits.note?.let { Text("Grille ${grid.short} : $it.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    Text(
                        if (limits == null) "Pas de classes pour ce paramètre dans la grille « ${grid.short} »." else "Unité publiée différente de celle de la grille : pas de classes.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(param.help, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                if (series.any { it.belowLq }) {
                    Text(
                        "Les points « < » sont placés au seuil de quantification du laboratoire : la valeur réelle est plus basse.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        } else if (!s.loading && s.error == null && latest.isEmpty()) {
            SectionCard(null) {
                Text(
                    "Aucune analyse des paramètres suivis (nitrates, phosphore, oxygène…) n'est publiée pour cette station depuis 10 ans.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        if (s.bioLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
        BiologySection(s, expert, onToggleReadingMode)
        FishSection(s, expert, onToggleReadingMode)

        SectionCard("Comprendre") {
            Text(
                "Analyses de laboratoire sur des prélèvements ponctuels (souvent une fois par mois ou moins), publiées par les agences de l'eau " +
                    "et leurs partenaires plusieurs mois après le prélèvement.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text("Grille « ${grid.short} » : ${grid.source}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            Text(grid.rule, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            Text(
                "Les classes calculées ici sont indicatives : l'état officiel d'une masse d'eau est évalué par les agences de l'eau sur plusieurs années " +
                    "et l'ensemble des paramètres. Ce n'est pas non plus la qualité de l'eau du robinet ni le classement officiel des sites de baignade (ARS).",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
            )
            Row {
                TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, "https://naiades.eaufrance.fr".toUri())) } }) { Text("Site Naïades") }
                if (grid == QualityGrid.BAIGNADE) {
                    TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, "https://baignades.sante.gouv.fr".toUri())) } }) { Text("Sites de baignade") }
                }
            }
        }

        if (st != null) {
            SectionCard("La station") {
                st.localisation?.takeIf { it.isNotBlank() }?.let { KeyValue("Localisation", it) }
                st.commune?.let { KeyValue("Commune", FrenchFormat.placeName(it) + (st.departement?.let { d -> " ($d)" } ?: "")) }
                st.coursEau?.let { KeyValue("Cours d'eau", it) }
                st.masseEau?.let { KeyValue("Masse d'eau", it) }
                st.sousBassin?.let { KeyValue("Sous-bassin", it) }
                st.altitude?.let { KeyValue("Altitude", "${FrenchFormat.number(it, 0)} m") }
                KeyValue("Code", st.code)
                val lat = st.latitude
                val lon = st.longitude
                if (lat != null && lon != null) {
                    TextButton(onClick = { openMap(ctx, lat, lon, title) }) { Icon(Icons.Outlined.Map, null); Text("  Plans") }
                }
            }
        }
        Text(
            "Sources : Hub'Eau Qualité des cours d'eau (Naïades), Hydrobiologie et État piscicole (OFB), station $code. Valeurs publiées, non retouchées ; " +
                "les valeurs qualifiées « incorrectes » par le producteur sont écartées.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp).navigationBarsPadding(),
        )
        Spacer(Modifier.height(8.dp))
    }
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
                        (if (cls != null) "  " else "") + "le ${FrenchDates.day(r.day)}",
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
    SectionCard("Classes par année", subtitle = "Grille ${grid.short}, d'après les analyses publiées") {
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
            grid.rule + " Case vide : pas d'analyse cette année-là. Classes indicatives calculées par HydroScope.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun ExpertHint(onToggleReadingMode: () -> Unit) {
    TextButton(onClick = onToggleReadingMode) { Text("Voir le détail en mode expert") }
}

@Composable
private fun BiologySection(s: QualityUiState, expert: Boolean, onToggleReadingMode: () -> Unit) {
    if (s.bio.isEmpty()) {
        s.bioError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses, modifier = Modifier.padding(horizontal = 20.dp)) }
        return
    }
    val i2m2 = s.bio.filter { it.index == BioIndex.I2M2 }
    val last = i2m2.lastOrNull()
    SectionCard("Macroinvertébrés et indices biologiques", subtitle = "Hub'Eau Hydrobiologie · ${s.bio.map { it.day }.distinct().size} prélèvements") {
        if (last != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("I2M2 du ${FrenchDates.day(last.day)} : ${FrenchFormat.number(last.value, 3)}  ", style = MaterialTheme.typography.bodyMedium)
                last.index.classOf(last.value)?.let { ClassPill(it.label, it) }
            }
        } else {
            Text("Pas d'I2M2 publié pour cette station.", style = MaterialTheme.typography.bodySmall)
        }
        if (!expert) {
            ExpertHint(onToggleReadingMode)
        } else {
            if (i2m2.size >= 2) {
                LineChart(
                    points = i2m2.map { XY(it.day.atStartOfDay(ZoneOffset.UTC).toEpochSecond().toDouble(), it.value) },
                    xAxis = remember { TimeAxis(ZoneOffset.UTC, withTime = false) },
                    yFormatter = { FrenchFormat.number(it, 2) },
                    unit = "I2M2",
                    color = Color(0xFF263238),
                    height = 200.dp,
                    showPoints = true,
                    bands = bandsOf(GridLimits(listOf(0.665, 0.443, 0.295, 0.148), "", decreasing = true), QualityGrid.DCE),
                    description = "Historique de l'I2M2",
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            val byDay = s.bio.groupBy { it.day }.toSortedMap(compareByDescending { it })
            val shown = BioIndex.entries.filter { i -> s.bio.any { it.index == i } }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp)) {
                Text("Date", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.3f))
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
                "I2M2 : classe selon les limites du cas le plus courant de l'arrêté du 27 juillet 2018 (0,665 / 0,443 / 0,295 / 0,148) ; " +
                    "la limite exacte dépend du type de cours d'eau. IBG (sur 20), IBD (sur 20) et IBMR sont affichés sans classe : " +
                    "leurs limites dépendent du type de cours d'eau et ne sont pas intégrées.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun FishSection(s: QualityUiState, expert: Boolean, onToggleReadingMode: () -> Unit) {
    if (s.fish.isEmpty()) {
        s.fishError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses, modifier = Modifier.padding(horizontal = 20.dp)) }
        return
    }
    val last = s.fish.last()
    SectionCard("Poissons (indice poissons rivière)", subtitle = "Pêches électriques de l'OFB · ${s.fish.size} opérations") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Pêche du ${FrenchDates.day(last.day)}" + (last.ipr?.let { " : IPR ${FrenchFormat.number(it, 1)}  " } ?: "  "),
                style = MaterialTheme.typography.bodyMedium,
            )
            last.cls?.let { ClassPill(it.label, it) }
        }
        if (!expert) {
            ExpertHint(onToggleReadingMode)
        } else {
            val withIpr = s.fish.filter { it.ipr != null }
            if (withIpr.size >= 2) {
                LineChart(
                    points = withIpr.map { XY(it.day.atStartOfDay(ZoneOffset.UTC).toEpochSecond().toDouble(), it.ipr ?: 0.0) },
                    xAxis = remember { TimeAxis(ZoneOffset.UTC, withTime = false) },
                    yFormatter = { FrenchFormat.number(it, 0) },
                    unit = "IPR",
                    color = Color(0xFF263238),
                    height = 200.dp,
                    showPoints = true,
                    description = "Historique de l'IPR",
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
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
            Text(
                "IPR : plus la note est basse, plus le peuplement est proche de celui attendu sans perturbation. Note et classe calculées et publiées par l'OFB.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
