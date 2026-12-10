package fr.hydroscope.app.feature.station

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.hydroscope.app.AppContainer
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.data.QuantitySituation
import fr.hydroscope.core.data.SituationCalculator
import fr.hydroscope.core.model.DailyValue
import fr.hydroscope.core.model.FloodStationInfo
import fr.hydroscope.core.model.Forecast
import fr.hydroscope.core.model.HydrometricSite
import fr.hydroscope.core.model.Observation
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.Station
import fr.hydroscope.core.model.StationId
import fr.hydroscope.core.model.toTimePoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

data class StationUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    /** Récupérations en cours, par partie : on n'affiche jamais « aucune donnée » avant leur fin. */
    val realtimeLoading: Boolean = true,
    val dailyLoading: Boolean = true,
    val floodLoading: Boolean = true,
    val station: Station? = null,
    val notFound: Boolean = false,
    val zone: ZoneId = Zones.PARIS,
    val site: HydrometricSite? = null,
    val discharge: QuantitySituation? = null,
    val height: QuantitySituation? = null,
    /** Dernière observation complète (qualification, statut, méthode) pour le mode expert. */
    val latestDischargeObs: Observation? = null,
    val latestHeightObs: Observation? = null,
    val daily: List<DailyValue> = emptyList(),
    val flood: FloodStationInfo? = null,
    val forecastH: Forecast? = null,
    val forecastQ: Forecast? = null,
    val lastRealtimeSync: Instant? = null,
    val realtimeError: String? = null,
    val dailyError: String? = null,
    val floodError: String? = null,
    val now: Instant = Instant.now(),
)

class StationViewModel(private val c: AppContainer, private val id: StationId) : ViewModel() {
    private val _state = MutableStateFlow(StationUiState())
    private val publishLock = Mutex()
    val state: StateFlow<StationUiState> = _state

    val isFavorite: StateFlow<Boolean> = c.favorites.observeIsFavorite(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        load()
    }

    fun toggleFavorite() {
        viewModelScope.launch {
            if (isFavorite.value) c.favorites.remove(id) else c.favorites.add(id)
        }
    }

    fun refresh() = load(refreshing = true)

    private fun load(refreshing: Boolean = false) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    refreshing = refreshing,
                    loading = !refreshing && it.station == null,
                    realtimeLoading = true,
                    dailyLoading = true,
                    floodLoading = true,
                )
            }
            var station = c.stations.get(id)
            if (station == null) {
                // Station absente du référentiel local : tentative de lecture directe.
                c.stations.syncReferential(force = false)
                station = c.stations.get(id)
            }
            if (station == null) {
                _state.update { it.copy(loading = false, refreshing = false, notFound = true, realtimeLoading = false, dailyLoading = false, floodLoading = false) }
                return@launch
            }
            val zone = Zones.forDepartment(station.departmentCode)
            _state.update { it.copy(station = station, zone = zone) }

            // 1. Affichage immédiat des dernières données enregistrées.
            publish(station, zone)

            // 2. Actualisations en parallèle, chaque partie s'affiche dès qu'elle est prête
            //    (concurrence bornée par le client HTTP).
            val code = station.id.code
            val siteCode = station.siteCode
            coroutineScope {
                launch {
                    val q = async { c.observations.refreshRealtime(code, Quantity.DISCHARGE) }
                    val h = async { c.observations.refreshRealtime(code, Quantity.HEIGHT) }
                    val failed = q.await().isFailure && h.await().isFailure
                    publish(station, zone)
                    _state.update {
                        it.copy(
                            realtimeLoading = false,
                            realtimeError = if (failed) "Les mesures récentes n'ont pas pu être actualisées. Dernières données enregistrées affichées." else null,
                        )
                    }
                }
                launch {
                    val s = async { siteCode?.let { c.sites.get(it) } }
                    val rd = siteCode?.let { c.observations.refreshDaily(it) }
                    publish(station, zone)
                    _state.update {
                        it.copy(
                            site = s.await(),
                            dailyLoading = false,
                            dailyError = if (rd?.isFailure == true) "L'historique journalier n'a pas pu être actualisé." else null,
                        )
                    }
                }
                launch {
                    val flood = c.floods.stationInfo(code)
                    val info = flood.getOrNull()
                    _state.update { it.copy(flood = info, floodError = if (flood.isFailure) "Vigicrues momentanément injoignable." else null) }
                    if (info != null && info.isForecastStation) {
                        val fh = async { c.floods.forecast(code, Quantity.HEIGHT).getOrNull() }
                        val fq = async { c.floods.forecast(code, Quantity.DISCHARGE).getOrNull() }
                        _state.update { it.copy(forecastH = fh.await(), forecastQ = fq.await()) }
                    }
                    _state.update { it.copy(floodLoading = false) }
                }
            }
            _state.update { it.copy(loading = false, refreshing = false) }
        }
    }

    /** Recalcule l'affichage depuis la base ; sérialisé pour qu'un calcul ancien n'écrase pas un plus récent. */
    private suspend fun publish(station: Station, zone: ZoneId) = publishLock.withLock {
        val now = Instant.now()
        val since = now.minus(Duration.ofDays(31))
        val code = station.id.code
        val qObs = c.observations.realtime(code, Quantity.DISCHARGE, since)
        val hObs = c.observations.realtime(code, Quantity.HEIGHT, since)
        val daily = station.siteCode?.let { c.observations.daily(it) }.orEmpty()
        // Calculs (tendances, percentiles sur des décennies de valeurs) hors du fil principal.
        val (discharge, height) = withContext(Dispatchers.Default) {
            val q = if (qObs.isNotEmpty() || daily.isNotEmpty()) {
                SituationCalculator.compute(Quantity.DISCHARGE, qObs.map { it.toTimePoint() }, daily, now, zone)
            } else {
                null
            }
            val h = if (hObs.isNotEmpty()) SituationCalculator.compute(Quantity.HEIGHT, hObs.map { it.toTimePoint() }, emptyList(), now, zone) else null
            q to h
        }
        _state.update {
            it.copy(
                discharge = discharge,
                height = height,
                latestDischargeObs = qObs.lastOrNull(),
                latestHeightObs = hObs.lastOrNull(),
                daily = daily,
                lastRealtimeSync = c.observations.lastRealtimeSync(code, Quantity.DISCHARGE)
                    ?: c.observations.lastRealtimeSync(code, Quantity.HEIGHT),
                now = now,
                loading = false,
            )
        }
    }
}
