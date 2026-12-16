package fr.hydroscope.core.data

import fr.hydroscope.core.common.TextSearch
import fr.hydroscope.core.database.FavoriteEntity
import fr.hydroscope.core.database.HydroScopeDatabase
import fr.hydroscope.core.database.SyncStateEntity
import fr.hydroscope.core.database.VigilanceEntity
import fr.hydroscope.core.model.Aggregation
import fr.hydroscope.core.model.DailyValue
import fr.hydroscope.core.model.DataProvider
import fr.hydroscope.core.model.FloodStationInfo
import fr.hydroscope.core.model.Forecast
import fr.hydroscope.core.model.HydrometricSite
import fr.hydroscope.core.model.OfficialVigilance
import fr.hydroscope.core.model.Observation
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.Station
import fr.hydroscope.core.model.StationId
import fr.hydroscope.core.model.VigilanceLevel
import fr.hydroscope.data.hubeau.ElabQuantity
import fr.hydroscope.data.hubeau.HubEauHydrometryApi
import fr.hydroscope.data.hubeau.HubEauMappers
import fr.hydroscope.data.vigicrues.VigicruesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Station sur la carte : position officielle du référentiel Hub'Eau. */
data class StationPin(
    val id: StationId,
    val label: String,
    val riverLabel: String?,
    val communeLabel: String?,
    val departmentCode: String?,
    val latitude: Double,
    val longitude: Double,
    val active: Boolean?,
)

/** Horodatage d'une donnée locale : sert à afficher « Dernières données enregistrées le… ». */
data class Cached<T>(val value: T, val acquiredAt: Instant?, val error: Throwable? = null)

class StationRepository(
    private val db: HydroScopeDatabase,
    private val api: HubEauHydrometryApi,
    private val clock: () -> Instant = Instant::now,
) {
    companion object {
        const val SYNC_KEY = "referential:hubeau-hydrometrie"
        val SYNC_MAX_AGE: Duration = Duration.ofDays(7)
    }

    private val syncMutex = Mutex()

    suspend fun count(): Int = db.stations().count()

    fun observeSync(): Flow<SyncStateEntity?> = db.syncState().observe(SYNC_KEY)

    suspend fun needsSync(): Boolean {
        val s = db.syncState().get(SYNC_KEY)?.lastSuccessEpochSec ?: return true
        return Duration.between(Instant.ofEpochSecond(s), clock()) > SYNC_MAX_AGE || count() == 0
    }

    /**
     * Synchronise le référentiel national : ajoute les nouvelles stations et met à jour les
     * existantes. Une station absente de la réponse n'est jamais supprimée (consultation historique).
     */
    suspend fun syncReferential(force: Boolean = false, onProgress: (Int, Int?) -> Unit = { _, _ -> }): Result<Int> {
        syncMutex.withLock {
            if (!force && !needsSync()) return Result.success(count())
            return doSync(onProgress)
        }
    }

    private suspend fun doSync(onProgress: (Int, Int?) -> Unit): Result<Int> {
        val now = clock()
        return try {
            val dtos = api.allStations(onProgress)
            val entities = dtos.map { HubEauMappers.station(it).toEntity(now) }
            entities.chunked(500).forEach { db.stations().upsertAll(it) }
            db.syncState().upsert(SyncStateEntity(SYNC_KEY, now.epochSecond, now.epochSecond, null, entities.size))
            Result.success(entities.size)
        } catch (e: Exception) {
            val prev = db.syncState().get(SYNC_KEY)
            db.syncState().upsert(SyncStateEntity(SYNC_KEY, prev?.lastSuccessEpochSec, now.epochSecond, e.message, prev?.itemCount))
            Result.failure(e)
        }
    }

    suspend fun get(id: StationId): Station? = db.stations().get(id.toString())?.toModel()

    /** Stations géolocalisées pour la carte nationale. */
    suspend fun pins(): List<StationPin> = db.stations().pins().mapNotNull { r ->
        val id = StationId.parse(r.id) ?: return@mapNotNull null
        StationPin(id, r.label, r.riverLabel, r.communeLabel, r.departmentCode, r.latitude, r.longitude, r.active)
    }

    suspend fun getAll(ids: List<StationId>): List<Station> =
        db.stations().getAll(ids.map { it.toString() }).map { it.toModel() }

    /** Stations du référentiel sur le même cours d'eau (code Sandre). */
    suspend fun onRiver(riverCode: String): List<Station> = db.stations().onRiver(riverCode).map { it.toModel() }

    /**
     * Recherche par nom de rivière, station, commune, département, région ou code officiel,
     * insensible aux accents. Les homonymes restent distincts (code, commune, département).
     */
    suspend fun search(query: String, limit: Int = 80): List<Station> {
        val tokens = TextSearch.tokens(query)
        if (tokens.isEmpty()) return emptyList()
        val pivot = tokens.maxBy { it.length }
        return db.stations().searchCandidates(pivot, 2000)
            .filter { TextSearch.matches(it.searchText, tokens) }
            .take(limit)
            .map { it.toModel() }
    }
}

class ObservationRepository(
    private val db: HydroScopeDatabase,
    private val api: HubEauHydrometryApi,
    private val clock: () -> Instant = Instant::now,
) {
    private val provider = DataProvider.HUBEAU_HYDROMETRIE

    companion object {
        /** Hub'Eau ne conserve qu'environ un mois de données temps réel. */
        val REALTIME_DEPTH: Duration = Duration.ofDays(30)

        /** Recouvrement à chaque actualisation pour intégrer les corrections du producteur. */
        val REALTIME_OVERLAP: Duration = Duration.ofHours(6)
        const val DAILY_OVERLAP_DAYS = 90L
    }

    /** Actualisation incrémentale des mesures temps réel d'une station. */
    suspend fun refreshRealtime(stationCode: String, quantity: Quantity): Result<Int> = runCatching {
        val now = clock()
        val latest = db.observations().latestTime(provider.id, stationCode, quantity.name, Aggregation.INSTANTANEOUS.name)
        val floor = now.minus(REALTIME_DEPTH)
        val since = latest?.let { Instant.ofEpochSecond(it).minus(REALTIME_OVERLAP) }?.takeIf { it > floor } ?: floor
        val dtos = api.observationsTr(listOf(stationCode), quantity, since)
        val obs = dtos.mapNotNull { HubEauMappers.observationTr(it, quantity, stationCode, now) }
        obs.chunked(2000).forEach { chunk -> db.observations().upsertAll(chunk.map { it.toEntity() }) }
        db.syncState().upsert(SyncStateEntity("tr:$stationCode:${quantity.symbol}", now.epochSecond, now.epochSecond, null, obs.size))
        obs.size
    }.onFailure { e ->
        val key = "tr:$stationCode:${quantity.symbol}"
        val prev = db.syncState().get(key)
        db.syncState().upsert(SyncStateEntity(key, prev?.lastSuccessEpochSec, clock().epochSecond, e.message, prev?.itemCount))
    }

    /**
     * Mesures récentes de plusieurs stations en une seule requête Hub'Eau, sans les enregistrer
     * (aperçu des stations voisines : la chronique locale de chaque station n'est pas touchée).
     */
    suspend fun recentFor(stationCodes: List<String>, quantity: Quantity, since: Instant): Result<Map<String, List<Observation>>> = runCatching {
        if (stationCodes.isEmpty()) return@runCatching emptyMap()
        val now = clock()
        api.observationsTr(stationCodes, quantity, since)
            .mapNotNull { d -> HubEauMappers.observationTr(d, quantity, d.codeStation ?: "", now) }
            .filter { it.stationCode.isNotBlank() }
            .groupBy { it.stationCode }
    }

    suspend fun realtime(stationCode: String, quantity: Quantity, since: Instant): List<Observation> =
        db.observations().series(provider.id, stationCode, quantity.name, Aggregation.INSTANTANEOUS.name, since.epochSecond).map { it.toModel() }

    suspend fun lastRealtimeSync(stationCode: String, quantity: Quantity): Instant? =
        db.syncState().get("tr:$stationCode:${quantity.symbol}")?.lastSuccessEpochSec?.let { Instant.ofEpochSecond(it) }

    /**
     * Débits moyens journaliers (QmnJ) d'un site : chronique complète la première fois, puis
     * mise à jour incrémentale avec recouvrement (corrections et validations du producteur).
     */
    suspend fun refreshDaily(siteCode: String): Result<Int> = refreshElab(siteCode, ElabQuantity.QMNJ, maxAge = Duration.ofHours(1))

    /**
     * Grandeur élaborée [kind] de l'entité [entityCode] (site pour les débits, station pour les
     * hauteurs) : chronique complète la première fois, puis incrémentale (recouvrement de 90 jours).
     * Ne refait rien si la dernière actualisation réussie date de moins de [maxAge].
     */
    suspend fun refreshElab(entityCode: String, kind: ElabQuantity, maxAge: Duration = Duration.ofHours(12)): Result<Int> = runCatching {
        val now = clock()
        val key = elabSyncKey(entityCode, kind)
        val last = db.syncState().get(key)?.lastSuccessEpochSec
        if (last != null && Duration.between(Instant.ofEpochSecond(last), now) < maxAge) return@runCatching 0
        val latest = db.observations().latestTime(provider.id, entityCode, kind.quantity.name, kind.aggregation.name)
        val from = latest?.let { Instant.ofEpochSecond(it).atOffset(ZoneOffset.UTC).toLocalDate().minusDays(DAILY_OVERLAP_DAYS) }
        val dtos = api.observationsElab(entityCode, kind, from, null)
        val obs = HubEauMappers.preferSiteLevel(dtos).mapNotNull { HubEauMappers.observationElab(it, kind, entityCode, now) }
            .map { it.copy(stationCode = entityCode) }
        obs.chunked(2000).forEach { chunk -> db.observations().upsertAll(chunk.map { it.toEntity() }) }
        db.syncState().upsert(SyncStateEntity(key, now.epochSecond, now.epochSecond, null, obs.size))
        obs.size
    }.onFailure { e ->
        val key = elabSyncKey(entityCode, kind)
        val prev = db.syncState().get(key)
        db.syncState().upsert(SyncStateEntity(key, prev?.lastSuccessEpochSec, clock().epochSecond, e.message, prev?.itemCount))
    }

    private fun elabSyncKey(entityCode: String, kind: ElabQuantity) =
        if (kind == ElabQuantity.QMNJ) "daily:$entityCode" else "elab:$entityCode:${kind.code}"

    /** Valeurs élaborées enregistrées localement, entre [from] et [to] inclus (jours UTC). */
    suspend fun elab(entityCode: String, kind: ElabQuantity, from: LocalDate? = null, to: LocalDate? = null): List<DailyValue> =
        db.observations().range(
            provider.id, entityCode, kind.quantity.name, kind.aggregation.name,
            from?.atStartOfDay(ZoneOffset.UTC)?.toEpochSecond() ?: Long.MIN_VALUE,
            to?.atStartOfDay(ZoneOffset.UTC)?.toEpochSecond() ?: Long.MAX_VALUE,
        ).map { it.toDailyValue() }

    /** Première et dernière date disponibles localement ; null si aucune valeur. */
    suspend fun elabBounds(entityCode: String, kind: ElabQuantity): Pair<LocalDate, LocalDate>? {
        val a = db.observations().earliestTime(provider.id, entityCode, kind.quantity.name, kind.aggregation.name) ?: return null
        val b = db.observations().latestTime(provider.id, entityCode, kind.quantity.name, kind.aggregation.name) ?: return null
        fun d(s: Long) = Instant.ofEpochSecond(s).atOffset(ZoneOffset.UTC).toLocalDate()
        return d(a) to d(b)
    }

    suspend fun daily(siteCode: String, from: LocalDate = LocalDate.of(1800, 1, 1)): List<DailyValue> =
        db.observations().series(
            provider.id, siteCode, Quantity.DISCHARGE.name, Aggregation.DAILY_MEAN.name,
            from.atStartOfDay(ZoneOffset.UTC).toEpochSecond(),
        ).map { it.toDailyValue() }

    suspend fun lastDailySync(siteCode: String): Instant? =
        db.syncState().get("daily:$siteCode")?.lastSuccessEpochSec?.let { Instant.ofEpochSecond(it) }
}

class SiteRepository(
    private val db: HydroScopeDatabase,
    private val api: HubEauHydrometryApi,
    private val clock: () -> Instant = Instant::now,
) {
    suspend fun get(code: String, maxAge: Duration = Duration.ofDays(30)): HydrometricSite? {
        val cached = db.sites().get(code)
        if (cached != null && Duration.between(Instant.ofEpochSecond(cached.fetchedAtEpochSec), clock()) < maxAge) return cached.toModel()
        return runCatching { api.site(code) }.getOrNull()?.let { dto ->
            val site = HubEauMappers.site(dto)
            db.sites().upsert(site.toEntity(clock()))
            site
        } ?: cached?.toModel()
    }
}

class FloodRepository(
    private val db: HydroScopeDatabase,
    private val api: VigicruesApi,
    private val clock: () -> Instant = Instant::now,
) {
    companion object {
        val VIGILANCE_MAX_AGE: Duration = Duration.ofMinutes(15)
    }

    private val mutex = Mutex()
    private val stationCache = HashMap<String, Pair<Instant, FloodStationInfo?>>()
    private val forecastCache = HashMap<String, Pair<Instant, Forecast>>()

    /** Vigilance nationale (cache 15 min). En cas d'échec, l'état enregistré reste affiché avec sa date. */
    suspend fun refreshVigilance(force: Boolean = false): Result<Int> {
        mutex.withLock {
            val last = db.vigilance().lastAcquired()
            if (!force && last != null && Duration.between(Instant.ofEpochSecond(last), clock()) < VIGILANCE_MAX_AGE) {
                return Result.success(0)
            }
            return runCatching {
                val list = api.vigilance()
                db.vigilance().upsertAll(
                    list.map { VigilanceEntity(it.sectionCode, it.sectionLabel, it.level.code, it.updatedAt?.epochSecond, it.acquiredAt.epochSecond) },
                )
                list.size
            }
        }
    }

    suspend fun activeVigilance(): List<OfficialVigilance> = db.vigilance().atLeast(2).mapNotNull { e ->
        val level = VigilanceLevel.fromCode(e.level) ?: return@mapNotNull null
        OfficialVigilance(e.sectionCode, e.sectionLabel, level, e.updatedAtEpochSec?.let { Instant.ofEpochSecond(it) }, Instant.ofEpochSecond(e.acquiredAtEpochSec))
    }

    suspend fun vigilanceAcquiredAt(): Instant? = db.vigilance().lastAcquired()?.let { Instant.ofEpochSecond(it) }

    /** Informations Vigicrues d'une station (même code que Hub'Eau). null si la station n'est pas suivie. */
    suspend fun stationInfo(code: String): Result<FloodStationInfo?> {
        stationCache[code]?.let { (t, v) -> if (Duration.between(t, clock()) < Duration.ofHours(12)) return Result.success(v) }
        return runCatching { api.station(code) }.onSuccess { stationCache[code] = clock() to it }
    }

    suspend fun forecast(code: String, quantity: Quantity): Result<Forecast> {
        val key = "$code:${quantity.symbol}"
        forecastCache[key]?.let { (t, v) -> if (Duration.between(t, clock()) < Duration.ofMinutes(15)) return Result.success(v) }
        return runCatching { api.forecast(code, quantity) }.onSuccess { forecastCache[key] = clock() to it }
    }
}

class FavoritesRepository(private val db: HydroScopeDatabase, private val clock: () -> Instant = Instant::now) {
    fun observe(): Flow<List<StationId>> = db.favorites().observeAll().map { list -> list.mapNotNull { StationId.parse(it.stationId) } }
    fun observeIsFavorite(id: StationId): Flow<Boolean> = db.favorites().observeIsFavorite(id.toString())

    suspend fun add(id: StationId) {
        db.favorites().insert(FavoriteEntity(id.toString(), null, db.favorites().nextPosition(), null, clock().epochSecond))
    }

    suspend fun remove(id: StationId) = db.favorites().delete(id.toString())

    suspend fun all(): List<StationId> = db.favorites().all().mapNotNull { StationId.parse(it.stationId) }

    // Stockage unique de tous les favoris : stations (« hubeau-hydrometrie:… »), nappes (« nappe:… »),
    // température, assecs et qualité (« temperature:… », « onde:… », « qualite:… »). Les clés qui ne
    // sont pas des stations sont ignorées par les fonctions ci-dessus.

    /** Toutes les clés de favoris, dans l'ordre d'ajout. */
    fun observeKeys(): Flow<List<String>> = db.favorites().observeAll().map { list -> list.map { it.stationId } }

    suspend fun keys(): List<String> = db.favorites().all().map { it.stationId }

    /** Ajout (sans effet si la clé est déjà présente : l'ordre n'est pas modifié). */
    suspend fun addKey(key: String) {
        db.favorites().insert(FavoriteEntity(key, null, db.favorites().nextPosition(), null, clock().epochSecond))
    }

    suspend fun removeKey(key: String) = db.favorites().delete(key)
}
