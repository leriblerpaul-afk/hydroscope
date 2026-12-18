package fr.hydroscope.app.feature.env

import fr.hydroscope.core.model.i18n.tr
import fr.hydroscope.app.feature.restrictions.RestrictionsCard
import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.env.EnvFavorite
import fr.hydroscope.app.env.EnvKind
import fr.hydroscope.app.env.OndeObs
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import fr.hydroscope.app.env.TempStation
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.util.imageColors
import fr.hydroscope.app.util.shortCause
import fr.hydroscope.app.util.rememberChartCapture
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.designsystem.BigNumberStyle
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.designsystem.KeyValue
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.TableRow
import fr.hydroscope.core.designsystem.WaveHeader
import fr.hydroscope.core.designsystem.charts.LineChart
import fr.hydroscope.core.designsystem.charts.RefLine
import fr.hydroscope.core.designsystem.charts.TimeAxis
import fr.hydroscope.core.designsystem.charts.XY
import fr.hydroscope.core.hydrology.OndeStatus
import fr.hydroscope.core.hydrology.TempDay
import fr.hydroscope.core.hydrology.TempPoint
import fr.hydroscope.core.hydrology.TemperatureStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Couleurs des modalités ONDE : de l'écoulement visible (bleu) à l'assec (rouge). */
object OndeColors {
    fun of(s: OndeStatus?): Color = when (s) {
        OndeStatus.VISIBLE -> Color(0xFF2E86C1)
        OndeStatus.FAIBLE -> Color(0xFF7CCBEB)
        OndeStatus.NON_VISIBLE -> Color(0xFFF28C28)
        OndeStatus.ASSEC -> Color(0xFFD7301F)
        OndeStatus.IMPOSSIBLE, null -> Color(0xFF8A9198)
    }
}

/** Couleur des stations de température sur la carte. */
val TEMP_COLOR = Color(0xFFC2185B)

private val longDate = DateTimeFormatter.ofPattern("d MMMM yyyy", fr.hydroscope.core.model.i18n.Lang.locale)
private val shortDate = DateTimeFormatter.ofPattern("dd/MM", fr.hydroscope.core.model.i18n.Lang.locale)

@Composable
fun OndePill(o: OndeObs, modifier: Modifier = Modifier) {
    val c = OndeColors.of(o.status)
    Row(
        modifier.background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).background(c, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(o.statusLabel ?: tr("Non renseigné", "Not provided"), style = MaterialTheme.typography.labelMedium, color = Color(0xFF1B1F24))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OndeLegend(modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(OndeStatus.VISIBLE, OndeStatus.FAIBLE, OndeStatus.NON_VISIBLE, OndeStatus.ASSEC).forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Box(Modifier.size(10.dp).background(OndeColors.of(s), RoundedCornerShape(3.dp)))
                Spacer(Modifier.width(4.dp))
                Text(s.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun EnvHeader(
    title: String,
    subtitle: String?,
    bg: Color,
    onBack: () -> Unit,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    content: @Composable () -> Unit,
) {
    WaveHeader(background = bg, waveHeight = 22.dp) {
        Column(Modifier.statusBarsPadding().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 34.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = tr("Retour", "Back"), tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (favorite) tr("Retirer des favoris", "Remove from favourites") else tr("Ajouter aux favoris", "Add to favourites"),
                        tint = Color.White,
                    )
                }
            }
            Column(Modifier.padding(start = 16.dp, top = 6.dp)) { content() }
        }
    }
}

internal fun openMap(ctx: android.content.Context, lat: Double, lon: Double, label: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, "geo:$lat,$lon?q=$lat,$lon(${android.net.Uri.encode(label)})".toUri())) }
}

// ---------------------------------------------------------------------------------------------
// ONDE
// ---------------------------------------------------------------------------------------------

data class OndeUiState(
    val latest: OndeObs? = null,
    val history: List<OndeObs> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    /** Version gratuite : première date affichée (2 ans), null en Premium. */
    val freeFrom: LocalDate? = null,
)

class OndeViewModel(private val c: AppContainer, private val code: String) : ViewModel() {
    private val _state = MutableStateFlow(OndeUiState())
    val state: StateFlow<OndeUiState> = _state
    private val fav = EnvFavorite(EnvKind.ONDE, code)
    val favorite: StateFlow<Boolean> = c.envFavorites.observe().map { fav in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun toggleFavorite() = viewModelScope.launch {
        val add = !favorite.value
        if (!add || c.premium.guardFavoriteAdd()) c.envFavorites.set(fav, add)
    }

    init {
        viewModelScope.launch {
            val fromRecent = c.onde.recent().getOrNull()?.filter { it.code == code }?.maxByOrNull { it.date }
            _state.update { it.copy(latest = fromRecent) }
            val h = c.onde.history(code)
            // Droits : 2 ans d'observations en version gratuite (la dernière reste toujours visible).
            val from = c.premium.entitlementNow().historyStart(fr.hydroscope.core.model.premium.HistoryKind.ONDE, LocalDate.now())
            _state.update {
                it.copy(
                    history = fr.hydroscope.core.model.premium.HistoryWindow.apply(h.getOrNull().orEmpty(), from) { o -> o.day ?: LocalDate.MIN },
                    freeFrom = from,
                    latest = h.getOrNull()?.lastOrNull() ?: it.latest,
                    loading = false,
                    error = h.exceptionOrNull()?.let { e -> tr("Historique indisponible pour le moment (Hub'Eau : ${e.shortCause()}).", "History unavailable for now (Hub'Eau: ${e.shortCause()}).") },
                )
            }
        }
    }
}

@Composable
fun OndeScreen(code: String, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: OndeViewModel = viewModel(key = "onde:$code") { OndeViewModel(container, code) }
    val s by vm.state.collectAsStateWithLifecycle()
    val favorite by vm.favorite.collectAsStateWithLifecycle()
    val bg = MaterialTheme.colorScheme.background
    val ctx = LocalContext.current
    val o = s.latest
    Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState())) {
        EnvHeader(
            title = o?.libelle ?: code.trim(),
            subtitle = listOfNotNull(
                tr("Observation ONDE (OFB)", "ONDE observation (OFB)"),
                o?.let { ob -> ob.commune?.let { FrenchFormat.placeName(it) + (ob.departement?.let { d -> " ($d)" } ?: "") } },
            ).joinToString(" · "),
            bg = bg,
            onBack = onBack,
            favorite = favorite,
            onToggleFavorite = { vm.toggleFavorite() },
        ) {
            if (o != null) {
                OndePill(o)
                Text(
                    tr("Observé le ${o.day?.format(longDate) ?: o.date}", "Observed on ${o.day?.format(longDate) ?: o.date}") + (o.typeCampagne?.let { tr(" · campagne $it", " · campaign $it") } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(top = 6.dp),
                )
            } else if (!s.loading) {
                Text(tr("Aucune observation publiée.", "No published observation."), style = MaterialTheme.typography.bodyMedium, color = Color.White)
            }
        }
        if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
        s.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses.readable(), modifier = Modifier.padding(horizontal = 20.dp)) }

        s.freeFrom?.let { ff ->
            fr.hydroscope.app.feature.premium.PremiumHint(
                tr("Version gratuite : observations depuis le ${FrenchDates.day(ff)} (2 ans) et dernière observation. Historique complet avec Premium.", "Free version: observations since ${FrenchDates.day(ff)} (2 years) and the latest observation. Full history with Premium."),
                fr.hydroscope.app.premium.LimitPrompt.HISTORY,
            )
        }
        val byYear = remember(s.history) { s.history.groupBy { it.day?.year ?: 0 }.filterKeys { it > 0 }.toSortedMap(compareByDescending { it }) }
        byYear.entries.firstOrNull()?.let { (year, list) ->
            SectionCard(tr("Observations $year", "Observations $year"), subtitle = tr("Une observation par campagne, de la plus ancienne à la plus récente", "One observation per campaign, from oldest to most recent")) {
                OndeTimeline(list)
                OndeLegend(Modifier.padding(top = 8.dp))
            }
        }
        if (byYear.size > 1) {
            SectionCard(tr("Année par année", "Year by year"), subtitle = tr("Nombre d'observations par modalité", "Number of observations per category")) {
                TableRow(listOf(tr("Année", "Year"), "Obs.", tr("Faible", "Weak"), tr("Non vis.", "Not vis."), tr("Assec", "Dry")), header = true, weights = listOf(1f, 0.8f, 0.9f, 0.9f, 0.9f))
                HorizontalDivider()
                byYear.forEach { (y, l) ->
                    TableRow(
                        listOf(
                            "$y", "${l.size}",
                            "${l.count { it.status == OndeStatus.FAIBLE }}",
                            "${l.count { it.status == OndeStatus.NON_VISIBLE }}",
                            "${l.count { it.status == OndeStatus.ASSEC }}",
                        ),
                        weights = listOf(1f, 0.8f, 0.9f, 0.9f, 0.9f),
                        highlight = l.any { it.status == OndeStatus.ASSEC },
                    )
                }
                Text(
                    tr("Les campagnes usuelles ont lieu vers le 25 de chaque mois de mai à septembre ; des campagnes complémentaires ", "Regular campaigns take place around the 25th of each month from May to September; additional campaigns ") +
                        tr("peuvent être décidées localement. Le nombre d'observations varie donc d'une année à l'autre.", "may be decided locally. The number of observations therefore varies from year to year."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        RestrictionsCard(o?.latitude, o?.longitude)
        SectionCard(tr("Comprendre", "Understand")) {
            Text(
                tr("L'Observatoire national des étiages (ONDE, Office français de la biodiversité) note visuellement, sur de petits cours d'eau, ", "The National Low-Flow Observatory (ONDE, French Biodiversity Agency) visually records, on small rivers, ") +
                    tr("si l'eau s'écoule, si l'écoulement est faible, si l'eau ne coule plus (flaques) ou si le lit est à sec (assec). ", "whether water is flowing, whether the flow is weak, whether water has stopped flowing (pools) or whether the bed is dry. ") +
                    tr("Ce n'est ni une mesure de débit ni une restriction d'usage de l'eau.", "It is neither a flow measurement nor a water-use restriction."),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(Modifier.padding(top = 6.dp)) {
                val lat = o?.latitude
                val lon = o?.longitude
                if (lat != null && lon != null) {
                    TextButton(onClick = { openMap(ctx, lat, lon, o?.libelle ?: code) }) { Icon(Icons.Outlined.Map, null); Text(tr("  Plans", "  Maps")) }
                }
                TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, "https://onde.eaufrance.fr".toUri())) } }) { Text(tr("Site ONDE", "ONDE website")) }
            }
        }
        Text(
            tr("Source : OFB, réseau ONDE, via Hub'Eau Écoulement des cours d'eau (station ${code.trim()}).", "Source: OFB, ONDE network, via Hub'Eau River flow observations (station ${code.trim()})."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp).navigationBarsPadding(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OndeTimeline(list: List<OndeObs>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        list.forEach { o ->
            Column(
                Modifier.background(OndeColors.of(o.status).copy(alpha = 0.18f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(14.dp).background(OndeColors.of(o.status), CircleShape))
                Text(o.day?.format(shortDate) ?: o.date, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Température
// ---------------------------------------------------------------------------------------------

data class TempUiState(
    val station: TempStation? = null,
    val points: List<TempPoint> = emptyList(),
    val days: List<TempDay> = emptyList(),
    /** Valeurs publiées hors de la plage vraisemblable, écartées. */
    val excluded: Int = 0,
    /** Aucune mesure n'est qualifiée « correcte » par le producteur. */
    val unvalidated: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
    /** Version gratuite : première date affichée (null = toute la chronique, Premium). */
    val freeFrom: LocalDate? = null,
    /** Chronique complète chargée (Premium). */
    val full: Boolean = false,
    /** Téléchargement de la chronique complète en cours : « 3 / 12 années ». */
    val fullProgress: String? = null,
    val fullError: String? = null,
)

class TempViewModel(private val c: AppContainer, private val code: String) : ViewModel() {
    private val _state = MutableStateFlow(TempUiState())
    val state: StateFlow<TempUiState> = _state
    private val fav = EnvFavorite(EnvKind.TEMPERATURE, code)
    val favorite: StateFlow<Boolean> = c.envFavorites.observe().map { fav in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun toggleFavorite() = viewModelScope.launch {
        val add = !favorite.value
        if (!add || c.premium.guardFavoriteAdd()) c.envFavorites.set(fav, add)
    }

    init {
        // Description de la station et mesures en parallèle : l'une ne bloque pas l'autre.
        viewModelScope.launch { c.temperature.station(code)?.let { st -> _state.update { it.copy(station = st) } } }
        viewModelScope.launch {
            val r = c.temperature.series(code)
            // Version gratuite : rien avant la fenêtre gratuite (1 an) n'est affiché.
            val freeFrom = c.premium.entitlementNow().historyStart(fr.hydroscope.core.model.premium.HistoryKind.TEMPERATURE, LocalDate.now(Zones.PARIS))
            val cut = freeFrom?.atStartOfDay(Zones.PARIS)?.toInstant()
            val raw = r.getOrNull().orEmpty().filter { cut == null || !it.time.isBefore(cut) }
            show(raw, full = false)
            _state.update {
                it.copy(
                    loading = false,
                    freeFrom = freeFrom,
                    error = r.exceptionOrNull()?.let { e -> tr("Mesures indisponibles pour le moment (Hub'Eau Température : ${e.shortCause()}).", "Measurements unavailable for now (Hub'Eau Temperature: ${e.shortCause()}).") },
                )
            }
        }
    }

    private fun show(raw: List<TempPoint>, full: Boolean) {
        val pts = TemperatureStats.plausible(raw)
        _state.update {
            it.copy(
                points = pts, days = TemperatureStats.daily(raw, Zones.PARIS), full = full,
                excluded = raw.size - pts.size,
                unvalidated = raw.isNotEmpty() && raw.none { p -> p.validated },
            )
        }
    }

    /** Chronique complète : Premium seulement (sinon proposition Premium). */
    fun loadFull() = viewModelScope.launch {
        if (_state.value.full || _state.value.fullProgress != null) return@launch
        if (c.premium.entitlementNow().historyStart(fr.hydroscope.core.model.premium.HistoryKind.TEMPERATURE, LocalDate.now(Zones.PARIS)) != null) {
            c.premium.prompt(fr.hydroscope.app.premium.LimitPrompt.HISTORY)
            return@launch
        }
        _state.update { it.copy(fullProgress = tr("Téléchargement de toute la chronique…", "Downloading the whole record…"), fullError = null) }
        val r = c.temperature.fullSeries(code) { done, total ->
            _state.update { it.copy(fullProgress = tr("Téléchargement de toute la chronique : $done / $total années…", "Downloading the whole record: $done / $total years…")) }
        }
        r.onSuccess { show(it, full = true) }
        _state.update {
            it.copy(
                fullProgress = null,
                fullError = r.exceptionOrNull()?.let { e -> tr("Chronique complète indisponible pour le moment (${e.shortCause()}). La dernière année reste affichée.", "Full record unavailable for now (${e.shortCause()}). The last year remains displayed.") },
            )
        }
    }
}

private enum class TempRange(val label: String) { D30(tr("30 j", "30 d")), Y1(tr("1 an", "1 year")), ALL(tr("Tout", "All")) }

@Composable
fun TemperatureScreen(code: String, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: TempViewModel = viewModel(key = "temp:$code") { TempViewModel(container, code) }
    val s by vm.state.collectAsStateWithLifecycle()
    val favorite by vm.favorite.collectAsStateWithLifecycle()
    val bg = MaterialTheme.colorScheme.background
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val capture = rememberChartCapture()
    val colors = imageColors()
    val st = s.station
    val last = s.points.lastOrNull()
    val now = Instant.now()
    var rangeName by rememberSaveable { mutableStateOf(TempRange.D30.name) }
    val range = TempRange.valueOf(rangeName)
    val title = st?.libelle?.let { FrenchFormat.placeName(it) } ?: code
    Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState())) {
        EnvHeader(
            title = title,
            subtitle = listOfNotNull(tr("Température de l'eau", "Water temperature"), st?.coursEau, st?.departement?.let { "($it)" }).joinToString(" · "),
            bg = bg,
            onBack = onBack,
            favorite = favorite,
            onToggleFavorite = { vm.toggleFavorite() },
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(last?.let { FrenchFormat.number(it.celsius, 1) } ?: "—", style = BigNumberStyle, color = Color.White)
                Text(" °C", style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(bottom = 6.dp))
            }
            Text(
                when {
                    last != null -> {
                        val age = Duration.between(last.time, now)
                        tr("Dernière mesure publiée : ${FrenchDates.dateTime(last.time, Zones.PARIS)}", "Latest published measurement: ${FrenchDates.dateTime(last.time, Zones.PARIS)}") +
                            if (age > Duration.ofDays(3)) tr(" (il y a ${age.toDays()} jours : les données arrivent avec retard)", " (${age.toDays()} days ago: data arrive late)") else ""
                    }
                    s.loading -> tr("Recherche des mesures…", "Looking for measurements…")
                    s.error != null -> tr("Mesures indisponibles pour le moment", "Measurements unavailable for now")
                    else -> tr("Aucune mesure publiée depuis plus d'un an", "No measurement published for over a year")
                },
                style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
        s.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses.readable(), modifier = Modifier.padding(horizontal = 20.dp)) }

        if (s.points.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TempRange.entries.forEach { r ->
                    FilterChip(
                        selected = r == range,
                        onClick = {
                            if (r == TempRange.ALL) {
                                vm.loadFull()
                                if (s.freeFrom == null) rangeName = r.name
                            } else {
                                rangeName = r.name
                            }
                        },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.label)
                                if (r == TempRange.ALL) fr.hydroscope.app.feature.premium.PremiumLabel()
                            }
                        },
                    )
                }
            }
            s.fullProgress?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
            }
            s.fullError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EtatColors.Basses.readable(), modifier = Modifier.padding(horizontal = 20.dp)) }
            s.freeFrom?.let {
                Text(
                    tr("Version gratuite : la dernière année est affichée (depuis le ${FrenchDates.day(it)}). Toute la chronique avec Premium.", "Free version: the last year is shown (since ${FrenchDates.day(it)}). The whole record with Premium."),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            val end = s.points.last().time
            val xy = remember(range, s.points, s.days) {
                when (range) {
                    TempRange.D30 -> s.points.filter { !it.time.isBefore(end.minus(Duration.ofDays(30))) }.map { XY(it.time.epochSecond.toDouble(), it.celsius) }
                    TempRange.Y1 -> {
                        val from = end.atZone(Zones.PARIS).toLocalDate().minusYears(1)
                        s.days.filter { it.day >= from }.map { XY(it.day.atStartOfDay(ZoneOffset.UTC).toEpochSecond().toDouble(), it.mean) }
                    }
                    TempRange.ALL -> s.days.map { XY(it.day.atStartOfDay(ZoneOffset.UTC).toEpochSecond().toDouble(), it.mean) }
                }
            }
            LineChart(
                points = xy,
                xAxis = remember(range) { if (range == TempRange.D30) TimeAxis(Zones.PARIS, withTime = true) else TimeAxis(ZoneOffset.UTC, withTime = false) },
                yFormatter = { FrenchFormat.number(it, 1) },
                unit = "°C",
                color = TEMP_COLOR,
                refLines = listOf(RefLine("20 °C", 20.0, EtatColors.Basses), RefLine("25 °C", 25.0, EtatColors.Critique)),
                modifier = capture.modifier.padding(horizontal = 8.dp),
                height = 260.dp,
                gapThreshold = if (range == TempRange.D30) 6 * 3600.0 else 3 * 86400.0,
                highlightLast = true,
                description = tr("Graphique de la température de l'eau", "Water temperature chart"),
            )
            Text(
                if (range == TempRange.D30) tr("Mesures brutes · toucher pour lire une valeur", "Raw measurements · tap to read a value") else tr("Moyenne de chaque jour · toucher pour lire une valeur", "Daily mean · tap to read a value"),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 20.dp),
            )
            OutlinedButton(
                onClick = {
                    scope.launch {
                        capture.share(
                            ctx, colors,
                            title = tr("$title – température de l'eau", "$title – water temperature"),
                            subtitle = "°C · ${range.label}" + (st?.coursEau?.let { " · $it" } ?: ""),
                            source = tr("Source : Hub'Eau Température des cours d'eau (station $code). Consulté le ${FrenchDates.dateTime(now, Zones.PARIS)}.", "Source: Hub'Eau River temperature (station $code). Accessed on ${FrenchDates.dateTime(now, Zones.PARIS)}."),
                            fileName = "temperature_${code}_${range.name}.png",
                        )
                    }
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            ) { Icon(Icons.Outlined.Image, null); Text(tr("  Partager l'image", "  Share image")) }

            if (s.unvalidated || s.excluded > 0) {
                SectionCard(tr("Mesures brutes", "Raw measurements"), subtitle = tr("À lire avec prudence", "Read with caution")) {
                    Text(
                        listOfNotNull(
                            if (s.unvalidated) tr("Ces mesures sont publiées sans validation (« non qualifiées » par le producteur).", "These measurements are published without validation (“not qualified” by the producer).") else null,
                            if (s.excluded > 0) tr("${s.excluded} valeur(s) hors de 0 à 35 °C, impossibles pour une rivière, ont été écartées.", "${s.excluded} value(s) outside 0 to 35 °C, impossible for a river, were excluded.") else null,
                            tr("Une journée où l'eau varierait de plus de 10 °C est jugée douteuse (sonde probablement hors de l'eau, ", "A day where the water varied by more than 10 °C is considered doubtful (probe probably out of the water, ") +
                                tr("mesurant l'air) et exclue des résumés ci-dessous. HydroScope ne corrige aucune valeur.", "measuring air) and is excluded from the summaries below. HydroScope never corrects any value."),
                        ).joinToString(" "),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            val years = s.days.map { it.day.year }.distinct().sortedDescending().let { if (s.full) it else it.take(2) }
            years.forEach { y ->
                TemperatureStats.yearSummary(s.days, y)?.let { sum ->
                    SectionCard(tr("Année $y", "Year $y"), subtitle = tr("${sum.days} jours mesurés", "${sum.days} days measured") + if (y == LocalDate.now().year) tr(" (année en cours)", " (current year)") else "") {
                        sum.max?.let { KeyValue(tr("Température la plus haute", "Highest temperature"), "${FrenchFormat.number(it.max, 1)} °C · ${FrenchDates.day(it.day)}") }
                        sum.meanOfDailyMeans?.let { KeyValue(tr("Moyenne des jours mesurés", "Mean of measured days"), "${FrenchFormat.number(it, 1)} °C") }
                        KeyValue(tr("Jours atteignant 20 °C", "Days reaching 20 °C"), "${sum.daysMaxAtLeast20}")
                        KeyValue(tr("Jours atteignant 25 °C", "Days reaching 25 °C"), "${sum.daysMaxAtLeast25}")
                        if (sum.suspectDays > 0) KeyValue(tr("Journées douteuses écartées", "Doubtful days excluded"), "${sum.suspectDays}", valueColor = EtatColors.Basses)
                    }
                }
            }
            Text(
                tr("Repères 20 °C et 25 °C : au-delà, l'eau devient défavorable aux espèces d'eau froide (truite notamment). ", "20 °C and 25 °C benchmarks: above them, the water becomes unfavourable for cold-water species (trout in particular). ") +
                    tr("Ce sont des repères indicatifs, pas des seuils réglementaires.", "These are indicative benchmarks, not regulatory thresholds."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        } else if (!s.loading && s.error == null) {
            SectionCard(null) {
                Text(
                    tr("Aucune mesure publiée depuis plus d'un an pour cette station. Les données de température arrivent souvent avec plusieurs mois de retard.", "No measurement published for over a year for this station. Temperature data often arrive several months late."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (st != null) {
            SectionCard(tr("La station", "The station")) {
                st.localisation?.let { KeyValue(tr("Localisation", "Location"), it) }
                st.commune?.let { KeyValue(tr("Commune", "Town"), FrenchFormat.placeName(it) + (st.departement?.let { d -> " ($d)" } ?: "")) }
                st.coursEau?.let { KeyValue(tr("Cours d'eau", "River"), it) }
                st.masseEau?.let { KeyValue(tr("Masse d'eau", "Water body"), it) }
                st.bassin?.let { KeyValue(tr("Bassin", "Basin"), it) }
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
            tr("Source : Hub'Eau Température des cours d'eau (réseaux de mesure en continu, Naïades). Mesures brutes du producteur.", "Source: Hub'Eau River temperature (continuous monitoring networks, Naïades). Raw producer measurements."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp).navigationBarsPadding(),
        )
        Spacer(Modifier.height(8.dp))
    }
}
