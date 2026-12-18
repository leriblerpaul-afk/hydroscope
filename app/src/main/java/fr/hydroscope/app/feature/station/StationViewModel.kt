package fr.hydroscope.app.feature.station

import fr.hydroscope.core.model.i18n.tr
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
import fr.hydroscope.core.data.StationStats
import fr.hydroscope.core.hydrology.FlowSituation
import fr.hydroscope.core.hydrology.HydroStats
import fr.hydroscope.data.hubeau.ElabQuantity
import kotlinx.coroutines.Job
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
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
    /** Stations voisines sur le même cours d'eau (amont / aval). */
    val neighbors: NeighborsState = NeighborsState(),
)

/** Une station voisine et sa dernière mesure publiée (null = aucune mesure : rien n'est supposé). */
data class NeighborRow(
    val station: Station,
    val upstream: Boolean,
    /** Distance à vol d'oiseau, en km. */
    val distanceKm: Double?,
    val latest: Observation? = null,
    /** Évolution relative sur environ 24 h (null si non calculable). */
    val change24h: Double? = null,
)

data class NeighborsState(
    val upstream: List<NeighborRow> = emptyList(),
    val downstream: List<NeighborRow> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
) {
    val isEmpty: Boolean get() = upstream.isEmpty() && downstream.isEmpty()
}

/** Grandeurs élaborées proposées dans l'onglet Historique (codes Hub'Eau). */
enum class ElabKind(val q: ElabQuantity, val label: String, val monthly: Boolean) {
    QmnJ(ElabQuantity.QMNJ, tr("Débit moyen journalier", "Daily mean flow"), false),
    QmM(ElabQuantity.QMM, tr("Débit moyen mensuel", "Monthly mean flow"), true),
    QIXnJ(ElabQuantity.QIXNJ, tr("Débit instantané max journalier", "Daily max instantaneous flow"), false),
    QINnJ(ElabQuantity.QINNJ, tr("Débit instantané min journalier", "Daily min instantaneous flow"), false),
    QIXM(ElabQuantity.QIXM, tr("Débit instantané max mensuel", "Monthly max instantaneous flow"), true),
    HIXnJ(ElabQuantity.HIXNJ, tr("Hauteur instantanée max journalière", "Daily max instantaneous level"), false),
    HIXM(ElabQuantity.HIXM, tr("Hauteur instantanée max mensuelle", "Monthly max instantaneous level"), true),
    ;

    val code: String get() = q.code
    val isDischarge: Boolean get() = q.quantity == Quantity.DISCHARGE
}

data class HistoryState(
    val kind: ElabKind? = null,
    val from: LocalDate = LocalDate.now().withDayOfYear(1),
    val to: LocalDate = LocalDate.now(),
    val bounds: Pair<LocalDate, LocalDate>? = null,
    val points: List<DailyValue> = emptyList(),
    val loading: String? = null,
    val error: String? = null,
    /** Version gratuite : première date affichable (null = toute la chronique, Premium). */
    val freeFrom: LocalDate? = null,
)

data class StatsState(
    val stats: StationStats? = null,
    /** true quand le calcul a abouti sans aucune chronique publiée. */
    val noData: Boolean = false,
    val situation: FlowSituation? = null,
    val loading: String? = null,
    val error: String? = null,
)

/** Onglet « Analyses » (nouveautés en test, version perso) : chronique journalière complète des débits. */
const val MAX_YEARS_SHOWN = 8
const val MAX_COMPARED = 9

/** Station ajoutée au comparateur : chronique des débits journaliers, module et surface du bassin. */
data class ComparedStation(
    val station: Station,
    val daily: List<DailyValue> = emptyList(),
    val module: Double? = null,
    val areaKm2: Double? = null,
    val loading: Boolean = true,
    val error: String? = null,
)

data class CompareState(
    /** Stations hydrométriques favorites proposées à la comparaison (hors station affichée). */
    val candidates: List<Station> = emptyList(),
    val selected: List<ComparedStation> = emptyList(),
    /** Station affichée (référence). */
    val reference: ComparedStation? = null,
)

data class AnalysesState(
    val daily: List<DailyValue> = emptyList(),
    val inter: fr.hydroscope.core.hydrology.InterannualResult? = null,
    val selectedYears: Set<Int> = emptySet(),
    val currentYear: Int = LocalDate.now().year,
    val loading: String? = null,
    val error: String? = null,
    /** true : la station ne publie pas de débits journaliers. */
    val noDischarge: Boolean = false,
    val query: ThresholdQuery = ThresholdQuery(),
    val threshold: fr.hydroscope.core.hydrology.ThresholdAnalysis? = null,
)

/** Analyse de seuil demandée : [value] en m³/s ; dates [from]..[to] incluses (null = début / fin de la chronique) ; [months] null = toute l'année. */
data class ThresholdQuery(
    val value: Double? = null,
    val above: Boolean = true,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val months: Set<Int>? = null,
)

class StationViewModel(private val c: AppContainer, private val id: StationId) : ViewModel() {
    private val _state = MutableStateFlow(StationUiState())
    private val publishLock = Mutex()
    val state: StateFlow<StationUiState> = _state

    private val _history = MutableStateFlow(HistoryState())
    val history: StateFlow<HistoryState> = _history
    private val _stats = MutableStateFlow(StatsState())
    val stats: StateFlow<StatsState> = _stats
    private var historyJob: Job? = null
    private var statsJob: Job? = null
    private val _analyses = MutableStateFlow(AnalysesState())
    val analyses: StateFlow<AnalysesState> = _analyses
    private var analysesJob: Job? = null

    val isFavorite: StateFlow<Boolean> = c.favorites.observeIsFavorite(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        load()
    }

    fun toggleFavorite() {
        viewModelScope.launch {
            if (isFavorite.value) c.favorites.remove(id) else if (c.premium.guardFavoriteAdd()) c.favorites.add(id)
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
                            realtimeError = if (failed) tr("Les mesures récentes n'ont pas pu être actualisées. Dernières données enregistrées affichées.", "Recent measurements could not be refreshed. Latest saved data shown.") else null,
                        )
                    }
                    computeSituation(_stats.value.stats)
                }
                launch {
                    val s = async { siteCode?.let { c.sites.get(it) } }
                    val rd = siteCode?.let { c.observations.refreshDaily(it) }
                    publish(station, zone)
                    loadStats()
                    _state.update {
                        it.copy(
                            site = s.await(),
                            dailyLoading = false,
                            dailyError = if (rd?.isFailure == true) tr("L'historique journalier n'a pas pu être actualisé.", "The daily history could not be refreshed.") else null,
                        )
                    }
                }
                launch { loadNeighbors(station) }
                launch {
                    val flood = c.floods.stationInfo(code)
                    val info = flood.getOrNull()
                    _state.update { it.copy(flood = info, floodError = if (flood.isFailure) tr("Vigicrues momentanément injoignable.", "Vigicrues temporarily unreachable.") else null) }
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

    // ------------------------------------------------------------------ Voisines amont / aval

    private suspend fun loadNeighbors(station: Station) {
        val river = station.riverCode?.takeIf { it.isNotBlank() } ?: return
        val picked = fr.hydroscope.core.hydrology.RiverNeighbors.pick(station, c.stations.onRiver(river))
        if (picked.isEmpty) {
            _state.update { it.copy(neighbors = NeighborsState()) }
            return
        }
        fun rows(list: List<Station>, up: Boolean, data: Map<String, List<Observation>> = emptyMap()) = list.map { s ->
            val obs = data[s.id.code].orEmpty().sortedBy { it.time }
            NeighborRow(
                station = s,
                upstream = up,
                distanceKm = fr.hydroscope.core.hydrology.RiverNeighbors.crowFliesKm(station.location, s.location),
                latest = obs.lastOrNull(),
                change24h = fr.hydroscope.core.hydrology.RiverNeighbors.change24h(obs.map { it.time to it.value }),
            )
        }
        _state.update { it.copy(neighbors = NeighborsState(rows(picked.upstream, true), rows(picked.downstream, false), loading = true)) }
        val codes = (picked.upstream + picked.downstream).map { it.id.code }
        val since = Instant.now().minus(Duration.ofHours(26))
        // Débit d'abord ; hauteur pour les stations qui ne publient pas de débit.
        val q = c.observations.recentFor(codes, Quantity.DISCHARGE, since)
        val qData = q.getOrNull().orEmpty()
        val missing = codes.filter { qData[it].isNullOrEmpty() }
        val h = if (missing.isEmpty()) Result.success(emptyMap<String, List<Observation>>()) else c.observations.recentFor(missing, Quantity.HEIGHT, since)
        val data = qData + h.getOrNull().orEmpty().filterKeys { it in missing }
        _state.update {
            it.copy(
                neighbors = NeighborsState(
                    upstream = rows(picked.upstream, true, data),
                    downstream = rows(picked.downstream, false, data),
                    loading = false,
                    error = if (q.isFailure && h.isFailure) tr("Mesures des stations voisines indisponibles pour le moment.", "Measurements from nearby stations unavailable for now.") else null,
                ),
            )
        }
    }

    // ------------------------------------------------------------------ Historique

    /** Grandeurs proposées : débits seulement si un site hydrométrique est associé. */
    fun elabKinds(): List<ElabKind> {
        val st = _state.value.station
        return ElabKind.entries.filter { !it.isDischarge || st?.siteCode != null || _state.value.daily.isNotEmpty() }
    }

    private fun entityFor(kind: ElabKind): String? {
        val st = _state.value.station ?: return null
        return if (kind.isDischarge) c.stats.dischargeEntity(st) else st.id.code
    }

    fun openHistory() {
        if (_history.value.kind == null) elabKinds().firstOrNull()?.let { selectKind(it) }
    }

    fun selectKind(k: ElabKind) {
        val today = LocalDate.now(_state.value.zone)
        _history.update {
            it.copy(
                kind = k,
                from = if (k.monthly) LocalDate.of(1900, 1, 1) else it.from,
                to = if (k.monthly) today else it.to,
            )
        }
        loadHistory(download = true)
    }

    fun setHistoryRange(from: LocalDate, to: LocalDate) {
        _history.update { it.copy(from = minOf(from, to), to = maxOf(from, to)) }
        promptIfTooOld(minOf(from, to))
        loadHistory(download = false)
    }

    fun setWholeChronicle() {
        val from = _history.value.bounds?.first ?: LocalDate.of(1900, 1, 1)
        _history.update { it.copy(from = from, to = it.bounds?.second ?: LocalDate.now()) }
        promptIfTooOld(from)
        loadHistory(download = false)
    }

    /** Proposition Premium quand l'utilisateur demande une période plus ancienne que la version gratuite. */
    private fun promptIfTooOld(from: LocalDate) {
        val start = c.premium.historyStart(fr.hydroscope.core.model.premium.HistoryKind.HYDRO_DAILY) ?: return
        if (from < start) c.premium.prompt(fr.hydroscope.app.premium.LimitPrompt.HISTORY)
    }

    private fun loadHistory(download: Boolean) {
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            val k = _history.value.kind ?: return@launch
            val entity = entityFor(k) ?: return@launch
            var err: Throwable? = null
            if (download) {
                val first = c.observations.elabBounds(entity, k.q) == null
                _history.update {
                    it.copy(
                        loading = if (first) tr("Téléchargement de toute la chronique ${k.code} (une seule fois, de quelques secondes à une minute)…", "Downloading the whole ${k.code} record (only once, from a few seconds to a minute)…") else tr("Mise à jour…", "Updating…"),
                        error = null,
                    )
                }
                err = c.observations.refreshElab(entity, k.q).exceptionOrNull()
            }
            val bounds = c.observations.elabBounds(entity, k.q)
            // Droits : en version gratuite, rien avant la fenêtre gratuite n'est lu ni affiché, même en
            // cache (les statistiques, elles, restent calculées sur toute la chronique).
            val freeFrom = c.premium.entitlementNow().historyStart(fr.hydroscope.core.model.premium.HistoryKind.HYDRO_DAILY, LocalDate.now())
            if (freeFrom != null && _history.value.from < freeFrom) {
                _history.update { it.copy(from = freeFrom, to = maxOf(it.to, freeFrom)) }
            }
            _history.update { it.copy(freeFrom = freeFrom) }
            val h = _history.value
            val pts = c.observations.elab(entity, k.q, h.from, h.to)
            _history.update {
                it.copy(
                    bounds = bounds,
                    points = pts,
                    loading = null,
                    error = when {
                        err != null && bounds == null -> tr("Impossible de télécharger la chronique (connexion ?).", "Unable to download the record (connection?).")
                        err != null -> tr("Hors connexion : données enregistrées affichées.", "Offline: saved data shown.")
                        bounds == null -> tr("Aucune donnée ${k.code} publiée pour cette station.", "No ${k.code} data published for this station.")
                        else -> null
                    },
                )
            }
        }
    }

    // ------------------------------------------------------------------ Analyses (nouveautés en test)

    fun loadAnalyses() {
        if (analysesJob?.isActive == true || _analyses.value.inter != null || _analyses.value.noDischarge) return
        val station = _state.value.station ?: return
        analysesJob = viewModelScope.launch {
            if (!c.premium.allows(fr.hydroscope.core.model.premium.PremiumFeature.ANALYSIS_TOOLS)) return@launch
            _analyses.update { it.copy(loading = tr("Téléchargement de la chronique des débits journaliers…", "Downloading the daily flow record…"), error = null) }
            val today = LocalDate.now(_state.value.zone)
            val res = c.stats.compute(station, false, today)
            if (res.isFailure) {
                _analyses.update { it.copy(loading = null, error = tr("Chronique impossible à télécharger : vérifiez la connexion puis réessayez.", "Record could not be downloaded: check the connection and try again.")) }
                return@launch
            }
            val daily = c.observations.elab(c.stats.dischargeEntity(station), ElabQuantity.QMNJ)
            if (daily.isEmpty()) {
                _analyses.update { it.copy(loading = null, noDischarge = true) }
                return@launch
            }
            val inter = withContext(Dispatchers.Default) { fr.hydroscope.core.hydrology.Interannual.compute(daily, today.year) }
            val defaults = inter.years.filter { it == today.year || it == today.year - 1 }.toSet()
            _analyses.update {
                it.copy(daily = daily, inter = inter, selectedYears = defaults, currentYear = today.year, loading = null)
            }
        }
    }

    fun toggleAnalysisYear(year: Int) = _analyses.update {
        val sel = it.selectedYears
        it.copy(selectedYears = if (year in sel) sel - year else if (sel.size >= MAX_YEARS_SHOWN) sel else sel + year)
    }

    private var thresholdJob: Job? = null

    private val _compare = MutableStateFlow(CompareState())
    val compare: StateFlow<CompareState> = _compare

    private suspend fun loadCompared(st: Station): ComparedStation {
        val today = LocalDate.now(_state.value.zone)
        val stats = c.stats.compute(st, false, today)
        if (stats.isFailure) return ComparedStation(st, loading = false, error = tr("Chronique impossible à télécharger.", "Record could not be downloaded."))
        val daily = c.observations.elab(c.stats.dischargeEntity(st), ElabQuantity.QMNJ)
        if (daily.isEmpty()) return ComparedStation(st, loading = false, error = tr("Pas de débits journaliers publiés.", "No daily flows published."))
        val module = (stats.getOrNull() as? StationStats.Discharge)?.stats?.module
        val area = st.siteCode?.let { runCatching { c.sites.get(it) }.getOrNull() }?.catchmentAreaKm2
        return ComparedStation(st, daily, module, area, loading = false)
    }

    /** Prépare le comparateur : référence (station affichée) et favoris hydrométriques proposés. */
    fun loadCompare() {
        val station = _state.value.station ?: return
        if (_compare.value.reference != null) return
        viewModelScope.launch {
            val favs = c.stations.getAll(c.favorites.all().filter { it != station.id })
                .filter { it.id.provider == station.id.provider }
            _compare.update { it.copy(candidates = favs, reference = ComparedStation(station)) }
            val ref = loadCompared(station)
            _compare.update { it.copy(reference = ref) }
        }
    }

    fun toggleCompared(st: Station) {
        val cur = _compare.value.selected
        if (cur.any { it.station.id == st.id }) {
            _compare.update { s -> s.copy(selected = s.selected.filterNot { it.station.id == st.id }) }
            return
        }
        if (cur.size >= MAX_COMPARED) return
        _compare.update { s -> s.copy(selected = s.selected + ComparedStation(st)) }
        viewModelScope.launch {
            val loaded = loadCompared(st)
            _compare.update { s -> s.copy(selected = s.selected.map { if (it.station.id == st.id) loaded else it }) }
        }
    }

    fun setThresholdQuery(q: ThresholdQuery) {
        _analyses.update { it.copy(query = q) }
        thresholdJob?.cancel()
        val v = q.value ?: run { _analyses.update { it.copy(threshold = null) }; return }
        val a = _analyses.value
        thresholdJob = viewModelScope.launch {
            val res = withContext(Dispatchers.Default) {
                fr.hydroscope.core.hydrology.ThresholdStats.analyse(
                    a.daily, v, q.above,
                    from = q.from,
                    to = q.to,
                    months = q.months,
                )
            }
            _analyses.update { if (it.query == q) it.copy(threshold = res) else it }
        }
    }

    fun retryAnalyses() { _analyses.update { AnalysesState() }; loadAnalyses() }

    // ------------------------------------------------------------------ Statistiques

    fun loadStats(force: Boolean = false) {
        if (statsJob?.isActive == true) return
        val station = _state.value.station ?: return
        statsJob = viewModelScope.launch {
            val first = _stats.value.stats == null
            _stats.update {
                it.copy(
                    loading = if (first || force) tr("Téléchargement de la chronique complète et calcul des statistiques…", "Downloading the full record and calculating statistics…") else tr("Vérification…", "Checking…"),
                    error = null,
                )
            }
            val zone = _state.value.zone
            val res = c.stats.compute(station, force, LocalDate.now(zone))
            res.onSuccess { s ->
                _stats.update { it.copy(stats = s, noData = s == null, loading = null) }
                computeSituation(s)
            }.onFailure {
                _stats.update { it.copy(loading = null, error = tr("Calcul impossible : vérifiez la connexion puis réessayez.", "Calculation impossible: check the connection and try again.")) }
            }
        }
    }

    private suspend fun computeSituation(s: StationStats?) {
        val d = s as? StationStats.Discharge ?: return
        val station = _state.value.station ?: return
        val q = _state.value.discharge?.latest ?: return
        val daily = c.observations.elab(c.stats.dischargeEntity(station), ElabQuantity.QMNJ)
        val zone = _state.value.zone
        val sit = withContext(Dispatchers.Default) {
            HydroStats.situation(daily, q.value, q.time.atZone(zone).toLocalDate(), d.stats.module)
        }
        _stats.update { it.copy(situation = sit) }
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
