package fr.hydroscope.app.feature.env

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import fr.hydroscope.core.designsystem.charts.LineChart
import fr.hydroscope.core.designsystem.charts.RefLine
import fr.hydroscope.core.designsystem.charts.TimeAxis
import fr.hydroscope.core.designsystem.charts.XY
import fr.hydroscope.core.hydrology.QualityParam
import fr.hydroscope.core.hydrology.QualityResult
import fr.hydroscope.core.hydrology.QualityStats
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

/** Couleur des stations « qualité de l'eau » sur la carte. */
val QUALITY_COLOR = Color(0xFF00897B)
private val WITHIN = Color(0xFF2E7D32)
private val OUTSIDE = Color(0xFFE07B00)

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

data class QualityUiState(
    val station: QualityStation? = null,
    val results: List<QualityResult> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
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
    }
}

@Composable
fun QualityScreen(code: String, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: QualityViewModel = viewModel(key = "qualite:$code") { QualityViewModel(container, code) }
    val s by vm.state.collectAsStateWithLifecycle()
    val favorite by vm.favorite.collectAsStateWithLifecycle()
    val bg = MaterialTheme.colorScheme.background
    val ctx = LocalContext.current
    val st = s.station
    val title = st?.libelle?.let { FrenchFormat.placeName(it) } ?: code
    val latest = remember(s.results) { QualityStats.latest(s.results) }
    val lastSample = remember(s.results) { QualityStats.lastSample(s.results) }
    val today = LocalDate.now(Zones.PARIS)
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
                    else -> "Aucune analyse publiée depuis 10 ans pour ces paramètres"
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

        var paramName by rememberSaveable { mutableStateOf<String?>(null) }
        val withSeries = remember(s.results) { QualityParam.entries.filter { p -> QualityStats.series(s.results, p).size >= 2 } }
        val param = paramName?.let { n -> QualityParam.entries.firstOrNull { it.name == n } } ?: withSeries.firstOrNull()

        if (latest.isNotEmpty()) {
            SectionCard("Dernières analyses", subtitle = "Toucher un paramètre pour voir son historique") {
                latest.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider()
                    QualityRow(r, showDate = r.day != lastSample, selected = r.param == param) { paramName = r.param.name }
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).background(WITHIN, CircleShape))
                    Text(" dans le repère   ", style = MaterialTheme.typography.labelSmall)
                    Box(Modifier.size(9.dp).background(OUTSIDE, CircleShape))
                    Text(" hors du repère", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (param != null) {
            val series = remember(s.results, param) { QualityStats.series(s.results, param) }
            val unit = series.lastOrNull()?.let { qualityUnit(it) } ?: param.unit
            val limitOk = param.limit != null && series.all { it.unitMatchesLimit }
            SectionCard(param.label, subtitle = "${series.size} analyses depuis ${series.firstOrNull()?.day?.year ?: "—"}" + if (unit.isNotBlank()) " · $unit" else "") {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    withSeries.forEach { p -> FilterChip(selected = p == param, onClick = { paramName = p.name }, label = { Text(p.label) }) }
                }
                LineChart(
                    points = series.map { XY(it.day.atStartOfDay(ZoneOffset.UTC).toEpochSecond().toDouble(), it.value) },
                    xAxis = remember { TimeAxis(ZoneOffset.UTC, withTime = false) },
                    yFormatter = { FrenchFormat.number(it, param.decimals) },
                    unit = unit,
                    color = QUALITY_COLOR,
                    refLines = if (!limitOk) emptyList() else listOfNotNull(
                        param.limit?.max?.let { RefLine("Repère ${FrenchFormat.number(it, param.decimals)}", it, OUTSIDE) },
                        param.limit?.min?.let { RefLine("Repère ${FrenchFormat.number(it, param.decimals)}", it, OUTSIDE) },
                    ),
                    height = 240.dp,
                    showPoints = true,
                    description = "Historique des analyses : ${param.label}",
                )
                Text(param.help, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                if (series.any { it.belowLq }) {
                    Text(
                        "Les points « < » sont placés au seuil de quantification du laboratoire : la valeur réelle est plus basse.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                    )
                }
                QualityStats.outsideLimit(series)?.takeIf { limitOk && it.second > 0 }?.let { (out, n) ->
                    KeyValue("Analyses hors du repère", "$out sur $n", valueColor = if (out > 0) OUTSIDE else WITHIN)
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

        SectionCard("Comprendre") {
            Text(
                "Ces valeurs sont des analyses de laboratoire sur des prélèvements ponctuels (souvent une fois par mois ou moins), " +
                    "publiées par les agences de l'eau et leurs partenaires plusieurs mois après le prélèvement.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Repère : limite entre les classes « bon » et « moyen » fixée par l'arrêté du 25 janvier 2010 pour l'état écologique des cours d'eau " +
                    "(par exemple 50 mg/l pour les nitrates, 6 mg/l au moins pour l'oxygène dissous). Une analyse isolée hors du repère ne signifie pas " +
                    "que le cours d'eau est officiellement en mauvais état : l'état officiel est évalué par les agences de l'eau sur l'ensemble des prélèvements. " +
                    "HydroScope n'affiche pas d'état officiel.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                "Il ne s'agit pas de la qualité de l'eau du robinet ni de la qualité des eaux de baignade, qui font l'objet de contrôles sanitaires distincts.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
            )
            TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, "https://naiades.eaufrance.fr".toUri())) } }) { Text("Site Naïades") }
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
            "Source : Hub'Eau Qualité des cours d'eau (Naïades, analyses physico-chimiques), station $code. Valeurs publiées, non retouchées ; " +
                "les valeurs qualifiées « incorrectes » par le producteur sont écartées.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp).navigationBarsPadding(),
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun QualityRow(r: QualityResult, showDate: Boolean, selected: Boolean, onClick: () -> Unit) {
    val within = r.withinLimit
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(10.dp).background(
                when (within) { true -> WITHIN; false -> OUTSIDE; null -> MaterialTheme.colorScheme.outlineVariant },
                CircleShape,
            ),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                r.param.label, style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            )
            val sub = listOfNotNull(
                r.param.limit?.takeIf { within != null }?.let { l ->
                    when {
                        l.min != null && l.max != null -> "repère ${FrenchFormat.number(l.min!!, 1)} à ${FrenchFormat.number(l.max!!, 1)}"
                        l.max != null -> "repère ≤ ${FrenchFormat.number(l.max!!, r.param.decimals)}"
                        else -> "repère ≥ ${FrenchFormat.number(l.min!!, r.param.decimals)}"
                    }
                },
                if (showDate) "le ${FrenchDates.day(r.day)}" else null,
            )
            if (sub.isNotEmpty()) Text(sub.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            formatQuality(r) + qualityUnit(r).let { if (it.isBlank()) "" else " $it" },
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = when (within) { false -> OUTSIDE; else -> MaterialTheme.colorScheme.onSurface },
        )
    }
}
