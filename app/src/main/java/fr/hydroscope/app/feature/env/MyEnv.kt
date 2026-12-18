package fr.hydroscope.app.feature.env

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.env.EnvFavorite
import fr.hydroscope.app.env.EnvKind
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.designsystem.HydroCard
import fr.hydroscope.core.designsystem.WaveLine
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Une ligne « température » ou « ONDE » suivie, avec sa dernière valeur publiée (ou rien). */
data class EnvItem(
    val fav: EnvFavorite,
    val title: String,
    /** Cours d'eau (température) ; null pour ONDE, dont l'API ne le donne pas. */
    val river: String?,
    val place: String?,
    val value: String?,
    val detail: String?,
    val dot: Color,
)

data class MyEnvState(val items: List<EnvItem> = emptyList(), val loading: Boolean = false)

class MyEnvViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(MyEnvState())
    val state: StateFlow<MyEnvState> = _state

    init {
        viewModelScope.launch {
            c.envFavorites.observe().distinctUntilChanged().collect { favs ->
                if (favs.isEmpty()) { _state.update { MyEnvState() }; return@collect }
                _state.update { it.copy(loading = true) }
                val items = coroutineScope { favs.map { f -> async { load(f) } }.awaitAll() }
                _state.update { MyEnvState(items, loading = false) }
            }
        }
    }

    private suspend fun load(f: EnvFavorite): EnvItem = when (f.kind) {
        EnvKind.TEMPERATURE -> {
            val st = c.temperature.station(f.code)
            val r = c.temperature.latest(f.code)
            val p = r.getOrNull()
            EnvItem(
                fav = f,
                title = st?.libelle?.let { FrenchFormat.placeName(it) } ?: f.code,
                river = st?.coursEau,
                place = st?.let { s -> s.commune?.let { FrenchFormat.placeName(it) + (s.departement?.let { d -> " ($d)" } ?: "") } },
                value = p?.let { "${FrenchFormat.number(it.celsius, 1)} °C" },
                detail = when {
                    p != null -> tr("Mesure publiée du ${FrenchDates.dateTime(p.time, Zones.PARIS)} (brute)", "Measurement published on ${FrenchDates.dateTime(p.time, Zones.PARIS)} (raw)")
                    r.isFailure -> tr("Mesure indisponible pour le moment", "Measurement unavailable for now")
                    else -> tr("Aucune mesure vraisemblable publiée", "No plausible measurement published")
                },
                dot = TEMP_COLOR,
            )
        }
        EnvKind.QUALITE -> {
            val st = c.quality.station(f.code)
            val r = c.quality.latest(f.code)
            val list = r.getOrNull().orEmpty()
            val last = fr.hydroscope.core.hydrology.QualityStats.lastSample(list)
            val latest = fr.hydroscope.core.hydrology.QualityStats.latest(list.filter { it.day == last })
            // Nitrates en vedette s'ils ont été analysés, sinon le premier paramètre du prélèvement.
            val shown = latest.firstOrNull { it.param == fr.hydroscope.core.hydrology.QualityParam.NITRATES } ?: latest.firstOrNull()
            // Paramètres « moins que bon » selon la grille DCE (analyse isolée, indicatif).
            val outside = latest.count { (it.classIn(fr.hydroscope.core.hydrology.QualityGrid.DCE)?.ordinal ?: 0) >= 2 }
            EnvItem(
                fav = f,
                title = st?.libelle?.let { FrenchFormat.placeName(it) } ?: f.code,
                river = st?.coursEau,
                place = st?.let { s -> s.commune?.let { FrenchFormat.placeName(it) + (s.departement?.let { d -> " ($d)" } ?: "") } },
                value = shown?.let { "${it.param.label} : ${formatQuality(it)}" + qualityUnit(it).let { u -> if (u.isBlank()) "" else " $u" } },
                detail = when {
                    last != null -> tr("Prélèvement du ${FrenchDates.day(last)}", "Sample of ${FrenchDates.day(last)}") + when (outside) {
                        0 -> ""
                        1 -> tr(" · 1 paramètre moins que bon (DCE)", " · 1 parameter less than good (WFD)")
                        else -> tr(" · $outside paramètres moins que bon (DCE)", " · $outside parameters less than good (WFD)")
                    }
                    r.isFailure -> tr("Analyses indisponibles pour le moment", "Analyses unavailable for now")
                    else -> tr("Aucune analyse publiée", "No analysis published")
                },
                dot = QUALITY_COLOR,
            )
        }
        EnvKind.ONDE -> {
            val o = c.onde.recent().getOrNull()?.filter { it.code == f.code }?.maxByOrNull { it.date }
                ?: c.onde.history(f.code).getOrNull()?.lastOrNull()
            EnvItem(
                fav = f,
                title = o?.libelle ?: f.code.trim(),
                river = null,
                place = o?.let { ob -> ob.commune?.let { FrenchFormat.placeName(it) + (ob.departement?.let { d -> " ($d)" } ?: "") } },
                value = o?.statusLabel,
                detail = o?.let { tr("Observé le ${it.day?.let { d -> FrenchDates.day(d) } ?: it.date}", "Observed on ${it.day?.let { d -> FrenchDates.day(d) } ?: it.date}") } ?: tr("Observation indisponible pour le moment", "Observation unavailable for now"),
                dot = OndeColors.of(o?.status),
            )
        }
    }
}

/** Section de l'accueil : températures et sites ONDE suivis (visible dès qu'il y en a un). */
@Composable
fun MyEnv(
    onOpenTemperature: (String) -> Unit,
    onOpenOnde: (String) -> Unit,
    onOpenQuality: (String) -> Unit = {},
    kind: EnvKind? = null,
    title: String = tr("Températures et assecs", "Temperatures and dry beds"),
    emptyText: String? = null,
) {
    val container = LocalAppContainer.current
    val vm: MyEnvViewModel = viewModel { MyEnvViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val items = state.items.filter { kind == null || it.fav.kind == kind }
    if (items.isEmpty() && !state.loading && emptyText == null) return
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        WaveLine(MaterialTheme.colorScheme.secondary, Modifier.padding(top = 2.dp))
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
        if (items.isEmpty() && !state.loading && emptyText != null) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }
    }
    // Rangement par cours d'eau quand il est connu (température), puis par nom.
    val groups = items.groupBy { it.river ?: if (it.fav.kind == EnvKind.ONDE) tr("Observations ONDE", "ONDE observations") else tr("Autres stations", "Other stations") }
        .toSortedMap(compareBy { it.lowercase() })
    groups.forEach { (river, list) ->
        Text(
            river, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(start = 24.dp, top = 8.dp),
        )
        list.sortedBy { it.title }.forEach { item ->
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                HydroCard(
                    onClick = {
                        when (item.fav.kind) {
                            EnvKind.TEMPERATURE -> onOpenTemperature(item.fav.code)
                            EnvKind.ONDE -> onOpenOnde(item.fav.code)
                            EnvKind.QUALITE -> onOpenQuality(item.fav.code)
                        }
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).background(item.dot, CircleShape))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            item.place?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                            fr.hydroscope.app.feature.premium.InactiveFavoriteBadge("e:${item.fav.key}")
                            Text(
                                item.value ?: "—",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            item.detail?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        }
    }
}
