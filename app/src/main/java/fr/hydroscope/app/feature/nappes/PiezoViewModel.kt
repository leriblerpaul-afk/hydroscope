package fr.hydroscope.app.feature.nappes

import fr.hydroscope.core.model.i18n.tr
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.piezo.PiezoDay
import fr.hydroscope.app.piezo.PiezoLatest
import fr.hydroscope.app.piezo.PiezoPoint
import fr.hydroscope.app.piezo.PiezoSituation
import fr.hydroscope.app.piezo.Piezometer
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.hydrology.NappeClass
import fr.hydroscope.core.hydrology.PiezoStats
import fr.hydroscope.core.hydrology.PiezoStatsResult
import fr.hydroscope.core.model.DailyValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

enum class ChronRange(val label: String) { TR(tr("30 j", "30 d")), Y1(tr("1 an", "1 year")), Y5(tr("5 ans", "5 years")), ALL(tr("Tout", "All")) }

data class MonthIps(val month: YearMonth, val z: Double?) {
    val cls: NappeClass? get() = z?.let { NappeClass.fromZ(it) }
}

data class PiezoUiState(
    val piezo: Piezometer? = null,
    val notFound: Boolean = false,
    val latest: PiezoLatest? = null,
    /** Variation sur 7 jours (m), d'après les niveaux journaliers. */
    val change7d: Double? = null,
    val situation: PiezoSituation? = null,
    val stats: PiezoStatsResult? = null,
    val days: List<PiezoDay> = emptyList(),
    val daily: List<DailyValue> = emptyList(),
    val realtime: List<PiezoPoint> = emptyList(),
    val years: List<Int> = emptyList(),
    val selectedYears: Set<Int> = emptySet(),
    val monthlyIps: List<MonthIps> = emptyList(),
    /** Comparaison à la même date : année → écart (m) entre le niveau actuel et cette année-là. */
    val comparisons: List<Pair<Int, Double>> = emptyList(),
    val loading: String? = null,
    val error: String? = null,
    val range: ChronRange = ChronRange.Y1,
)

class PiezoViewModel(private val c: AppContainer, private val id: String) : ViewModel() {
    private val repo = c.piezo
    // « Chargement » dès l'ouverture : jamais « aucune mesure » avant la fin de la première récupération.
    private val _state = MutableStateFlow(PiezoUiState(loading = tr("Chargement des mesures…", "Loading measurements…")))
    val state: StateFlow<PiezoUiState> = _state
    private var userPickedYears = false

    val followed: StateFlow<Boolean> = repo.observeFollowed().map { id in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch {
            val p = repo.get(id)
            _state.update { it.copy(piezo = p, notFound = p == null, loading = if (p == null) null else it.loading) }
            if (p == null) return@launch
            publish()
            _state.update {
                it.copy(
                    loading = if (!repo.hasChronicle(id)) tr("Téléchargement de tout l'historique du piézomètre (une seule fois)…", "Downloading the whole piezometer history (only once)…") else tr("Actualisation des mesures…", "Refreshing measurements…"),
                )
            }
            val days = repo.refreshDays(id)
            val realtimeResult = repo.realtime(id)
            // Calculs d'abord, fin du chargement ensuite : pas d'état intermédiaire « aucune mesure ».
            publish()
            _state.update {
                it.copy(
                    loading = null,
                    error = when {
                        days.isFailure && !repo.hasChronicle(id) -> tr("Historique indisponible pour le moment (Hub'Eau ne répond pas). Réessayez plus tard.", "History unavailable for now (Hub'Eau is not responding). Try again later.")
                        days.isFailure || realtimeResult.isFailure -> tr("Actualisation impossible : données enregistrées affichées.", "Refresh impossible: saved data shown.")
                        else -> null
                    },
                )
            }
        }
    }

    fun toggleFollow() = viewModelScope.launch {
        val add = !followed.value
        if (!add || c.premium.guardFavoriteAdd()) repo.setFollowed(id, add)
    }

    private suspend fun publish() {
        val days = repo.days(id)
        val realtime = repo.cachedRealtime(id)
        val stats = repo.stats(id, days)
        val latest = repo.latest(days, realtime)
        val today = LocalDate.now(Zones.PARIS)
        val computed = withContext(Dispatchers.Default) {
            val daily = days.map { DailyValue(it.day, it.level) }
            val years = daily.map { it.day.year }.distinct().sortedDescending()
            val lastDay = days.lastOrNull()
            val weekAgo = lastDay?.let { l -> days.lastOrNull { abs(it.day.toEpochDay() - (l.day.toEpochDay() - 7)) <= 2 && it.day < l.day } }
            val change7d = if (lastDay != null && weekAgo != null) (latest?.level ?: lastDay.level) - weekAgo.level else null
            val means = PiezoStats.monthlyMeans(daily)
            val lastMonth = YearMonth.from(today)
            val ips = (24 downTo 1).map { back ->
                val ym = lastMonth.minusMonths(back.toLong())
                MonthIps(ym, means[ym.year to ym.monthValue]?.let { PiezoStats.ipsZ(it, stats?.monthly?.get(ym.monthValue - 1)) })
            }
            val current = latest?.level
            val refYears = listOfNotNull(
                today.year - 1,
                2003.takeIf { it in years },
                stats?.recordMin?.year,
                2022.takeIf { it in years },
                2019.takeIf { it in years },
            ).distinct().filter { it != today.year }
            val comps = if (current == null) emptyList() else refYears.mapNotNull { y ->
                runCatching { today.withYear(y) }.getOrNull()?.let { d -> PiezoStats.valueAt(daily, d)?.let { y to (current - it) } }
            }
            Triple(daily to years, change7d, ips to comps)
        }
        val (dy, change7d, ipsComps) = computed
        val (daily, years) = dy
        val default = if (userPickedYears) _state.value.selectedYears else
            listOfNotNull(today.year, today.year - 1, 2003.takeIf { it in years }, stats?.recordMin?.year).filter { it in years }.toSet()
        _state.update {
            it.copy(
                latest = latest,
                change7d = change7d,
                situation = repo.situation(latest, stats),
                stats = stats,
                days = days,
                daily = daily,
                realtime = realtime,
                years = years,
                selectedYears = default,
                monthlyIps = ipsComps.first,
                comparisons = ipsComps.second,
            )
        }
    }

    fun toggleYear(y: Int) = _state.update {
        userPickedYears = true
        it.copy(selectedYears = if (y in it.selectedYears) it.selectedYears - y else it.selectedYears + y)
    }

    /** Version gratuite : 1 an de niveaux (5 ans et chronique complète avec Premium, § 11). */
    fun setRange(r: ChronRange) {
        val limited = c.premium.historyStart(fr.hydroscope.core.model.premium.HistoryKind.PIEZOMETRY) != null
        if (limited && (r == ChronRange.Y5 || r == ChronRange.ALL)) {
            c.premium.prompt(fr.hydroscope.app.premium.LimitPrompt.HISTORY)
            return
        }
        _state.update { it.copy(range = r) }
    }
}
