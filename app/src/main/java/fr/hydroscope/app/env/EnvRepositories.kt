package fr.hydroscope.app.env

import android.content.Context
import fr.hydroscope.core.common.TextSearch
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.hydrology.OndeStatus
import fr.hydroscope.core.hydrology.TempPoint
import fr.hydroscope.core.hydrology.TemperatureStats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.serializer
import fr.hydroscope.data.hubeau.HubEauEcoulementApi
import fr.hydroscope.data.hubeau.HubEauTemperatureApi
import fr.hydroscope.data.hubeau.OndeObservationDto
import fr.hydroscope.data.hubeau.TempStationDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.ConcurrentHashMap

private val envJson = Json { ignoreUnknownKeys = true; encodeDefaults = false }

/** Petit cache fichier : la dernière version reste utilisable (avec sa date) si le service ne répond pas. */
internal class FileCache<T>(private val file: File, private val ser: KSerializer<List<T>>, private val maxAge: Duration) {
    private val lock = Mutex()
    private var memory: List<T>? = null

    fun age(): Duration? = file.takeIf { it.exists() }?.let { Duration.between(Instant.ofEpochMilli(it.lastModified()), Instant.now()) }
    fun savedAt(): Instant? = file.takeIf { it.exists() }?.let { Instant.ofEpochMilli(it.lastModified()) }

    suspend fun get(force: Boolean, fetch: suspend () -> List<T>): Result<List<T>> = lock.withLock {
        val fresh = (age() ?: Duration.ofDays(9999)) < maxAge
        if (!force && fresh) {
            memory?.let { return Result.success(it) }
            readLocal()?.let { memory = it; return Result.success(it) }
        }
        val r = runCatching { fetch().also { check(it.isNotEmpty()) { "Réponse vide" } } }
        r.onSuccess { list ->
            memory = list
            withContext(Dispatchers.IO) {
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(envJson.encodeToString(ser, list))
                if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            }
        }
        if (r.isFailure) (memory ?: readLocal())?.let { return Result.success(it) }
        r
    }

    private suspend fun readLocal(): List<T>? = withContext(Dispatchers.IO) {
        runCatching { if (file.exists()) envJson.decodeFromString(ser, file.readText()) else null }.getOrNull()
    }
}

// ---------------------------------------------------------------------------------------------
// ONDE : observations visuelles de l'écoulement (OFB)
// ---------------------------------------------------------------------------------------------

@Serializable
data class OndeObs(
    val code: String,
    val libelle: String? = null,
    val date: String,
    val codeEcoulement: String? = null,
    val libelleEcoulement: String? = null,
    val typeCampagne: String? = null,
    val commune: String? = null,
    val departement: String? = null,
    val longitude: Double? = null,
    val latitude: Double? = null,
) {
    val status: OndeStatus? get() = OndeStatus.fromCode(codeEcoulement)
    val day: LocalDate? get() = runCatching { LocalDate.parse(date.take(10)) }.getOrNull()

    /** Libellé officiel publié, à défaut celui de la modalité. */
    val statusLabel: String? get() = libelleEcoulement?.takeIf { it.isNotBlank() } ?: status?.label

    val searchText: String by lazy { TextSearch.normalize(listOfNotNull(libelle, commune, departement, code).joinToString(" ")) }

    companion object {
        fun from(d: OndeObservationDto): OndeObs? {
            val code = d.code?.takeIf { it.isNotBlank() } ?: return null
            val date = d.date?.takeIf { it.isNotBlank() } ?: return null
            return OndeObs(code, d.libelle, date, d.codeEcoulement, d.libelleEcoulement, d.typeCampagne, d.commune, d.departement, d.longitude, d.latitude)
        }
    }
}

class OndeRepository(context: Context, private val api: HubEauEcoulementApi) {
    private val recent = FileCache(
        File(context.applicationContext.filesDir, "env/onde-recent.json"),
        ListSerializer(OndeObs.serializer()),
        Duration.ofHours(12),
    )
    private val history = ConcurrentHashMap<String, Pair<Instant, List<OndeObs>>>()

    fun savedAt(): Instant? = recent.savedAt()

    /** Observations des 400 derniers jours (France entière, les plus récentes d'abord). */
    suspend fun recent(force: Boolean = false): Result<List<OndeObs>> =
        recent.get(force) { api.observations(LocalDate.now().minusDays(400)).mapNotNull { OndeObs.from(it) } }

    /** Dernière observation de chaque station. */
    suspend fun latestByStation(force: Boolean = false): Result<List<OndeObs>> = recent(force).map { list ->
        withContext(Dispatchers.Default) { list.groupBy { it.code }.mapNotNull { (_, l) -> l.maxByOrNull { it.date } } }
    }

    /** Toutes les observations publiées pour une station (ordre chronologique). */
    suspend fun history(code: String): Result<List<OndeObs>> {
        history[code]?.takeIf { Duration.between(it.first, Instant.now()) < Duration.ofHours(6) }?.let { return Result.success(it.second) }
        return runCatching {
            api.observations(LocalDate.of(2010, 1, 1), code = code).mapNotNull { OndeObs.from(it) }.sortedBy { it.date }
        }.onSuccess { history[code] = Instant.now() to it }
    }
}

// ---------------------------------------------------------------------------------------------
// Température des cours d'eau (réseaux de mesure en continu, Naïades)
// ---------------------------------------------------------------------------------------------

@Serializable
data class TempStation(
    val code: String,
    val libelle: String? = null,
    val localisation: String? = null,
    val longitude: Double? = null,
    val latitude: Double? = null,
    val commune: String? = null,
    val departement: String? = null,
    val nomDepartement: String? = null,
    val coursEau: String? = null,
    val masseEau: String? = null,
    val bassin: String? = null,
    val altitude: Double? = null,
    val dateMaj: String? = null,
) {
    val searchText: String by lazy { TextSearch.normalize(listOfNotNull(libelle, commune, coursEau, departement, nomDepartement, code).joinToString(" ")) }

    companion object {
        fun from(d: TempStationDto): TempStation? {
            val code = d.code?.takeIf { it.isNotBlank() } ?: return null
            return TempStation(
                code, d.libelle, d.localisation, d.longitude, d.latitude, d.commune, d.departement, d.nomDepartement,
                d.coursEau, d.masseEau, d.bassin, d.altitude, d.dateMaj,
            )
        }
    }
}

/** Dernier jour échantillonné où la station a publié au moins une mesure (aaaa-mm-jj). */
@Serializable
data class TempActivity(val code: String, val lastDay: String)

class TemperatureRepository(context: Context, private val api: HubEauTemperatureApi) {
    private val activity = FileCache(
        File(context.applicationContext.filesDir, "env/temperature-actives.json"),
        ListSerializer(TempActivity.serializer()),
        Duration.ofDays(3),
    )

    /**
     * Stations en service : celles qui ont publié au moins une mesure l'un des jours sondés
     * (3, 10 et 20 jours avant aujourd'hui, puis le 15 de chacun des 12 mois précédents).
     * Une station qui mesure en continu ne peut pas manquer tous ces jours ; échec si plus de la
     * moitié des sondages échoue (jamais de liste partielle présentée comme complète).
     */
    suspend fun active(force: Boolean = false, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): Result<List<TempActivity>> = activity.get(force) {
        val today = LocalDate.now(Zones.PARIS)
        val days = (listOf(3L, 10L, 20L).map { today.minusDays(it) } +
            (1L..12L).map { today.minusMonths(it).withDayOfMonth(15) }).distinct().sortedDescending()
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        // En parallèle (le client HTTP limite à 2 requêtes simultanées).
        val results = coroutineScope {
            days.map { d ->
                async { (d to runCatching { api.stationCodesOn(d) }).also { onProgress(done.incrementAndGet(), days.size) } }
            }.awaitAll()
        }
        val last = HashMap<String, LocalDate>()
        var failures = 0
        for ((d, r) in results) {
            r.onSuccess { codes -> codes.forEach { c -> if ((last[c] ?: LocalDate.MIN) < d) last[c] = d } }
                .onFailure { failures++ }
        }
        check(failures * 2 <= days.size) { "Sondage des stations actives impossible ($failures échecs sur ${days.size})" }
        last.map { (c, d) -> TempActivity(c, d.toString()) }
    }

    private val stations = FileCache(
        File(context.applicationContext.filesDir, "env/temperature-stations.json"),
        ListSerializer(TempStation.serializer()),
        Duration.ofDays(7),
    )
    private val series = ConcurrentHashMap<String, Pair<Instant, List<TempPoint>>>()

    suspend fun stations(force: Boolean = false): Result<List<TempStation>> =
        stations.get(force) { api.stations().mapNotNull { TempStation.from(it) }.distinctBy { it.code } }

    suspend fun station(code: String): TempStation? = stations().getOrNull()?.firstOrNull { it.code == code }

    /** Dernière mesure vraisemblable publiée (parmi les 24 plus récentes), pour l'accueil. */
    suspend fun latest(code: String): Result<TempPoint?> = runCatching {
        TemperatureStats.plausible(api.latest(code).mapNotNull { toPoint(it) }).maxByOrNull { it.time }
    }

    private fun toPoint(m: fr.hydroscope.data.hubeau.TempMesureDto): TempPoint? {
        val v = m.resultat ?: return null
        val d = m.date?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val t = m.heure?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: LocalTime.NOON
        // Code Sandre 1 = « correcte » ; constaté le 10/12/2026 : tout est 4 « non qualifié ».
        return TempPoint(d.atTime(t).atZone(Zones.PARIS).toInstant(), v, validated = m.codeQualification?.trim() == "1")
    }

    /**
     * Mesures des [days] derniers jours publiés (au plus 15 000 valeurs). Date et heure Hub'Eau
     * interprétées en heure de Paris (heure locale de la station).
     */
    suspend fun series(code: String, days: Long = 400): Result<List<TempPoint>> {
        series[code]?.takeIf { Duration.between(it.first, Instant.now()) < Duration.ofMinutes(30) }?.let { return Result.success(it.second) }
        return runCatching {
            api.chronique(code, LocalDate.now().minusDays(days), maxPages = 3).mapNotNull { toPoint(it) }.distinctBy { it.time }.sortedBy { it.time }
        }.onSuccess { series[code] = Instant.now() to it }
    }

    private val fullSeries = ConcurrentHashMap<String, Pair<Instant, List<TempPoint>>>()

    /**
     * Chronique complète (Premium) : de la première mesure publiée à aujourd'hui, téléchargée année
     * par année (Hub'Eau limite chaque requête à 20 000 lignes, soit plus de deux ans de mesures horaires).
     * Échec si une année échoue : jamais de chronique trouée présentée comme complète.
     */
    suspend fun fullSeries(code: String, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): Result<List<TempPoint>> {
        fullSeries[code]?.takeIf { Duration.between(it.first, Instant.now()) < Duration.ofMinutes(30) }?.let { return Result.success(it.second) }
        return runCatching {
            val first = api.earliest(code)?.date?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: return@runCatching emptyList()
            val today = LocalDate.now(Zones.PARIS)
            val years = (first.year..today.year).toList()
            val done = java.util.concurrent.atomic.AtomicInteger(0)
            coroutineScope {
                years.map { y ->
                    async {
                        api.chronique(code, LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31), maxPages = 4).mapNotNull { toPoint(it) }
                            .also { onProgress(done.incrementAndGet(), years.size) }
                    }
                }.awaitAll()
            }.flatten().distinctBy { it.time }.sortedBy { it.time }
        }.onSuccess { fullSeries[code] = Instant.now() to it }
    }
}

// ---------------------------------------------------------------------------------------------
// Favoris température et ONDE (fichier local, aucun compte)
// ---------------------------------------------------------------------------------------------

enum class EnvKind(val prefix: String) { TEMPERATURE("temperature"), ONDE("onde"), QUALITE("qualite") }

data class EnvFavorite(val kind: EnvKind, val code: String) {
    val key: String get() = "${kind.prefix}:$code"

    companion object {
        fun parse(key: String): EnvFavorite? {
            val kind = EnvKind.entries.firstOrNull { key.startsWith(it.prefix + ":") } ?: return null
            return EnvFavorite(kind, key.substringAfter(':'))
        }
    }
}

class EnvFavorites(context: Context) {
    private val file = File(context.applicationContext.filesDir, "env/favoris.json")
    private val state = MutableStateFlow<List<String>?>(null)
    private val lock = Mutex()

    private suspend fun load(): List<String> {
        state.value?.let { return it }
        val list = withContext(Dispatchers.IO) {
            runCatching { if (file.exists()) envJson.decodeFromString(ListSerializer(String.serializer()), file.readText()) else emptyList() }
                .getOrDefault(emptyList())
        }
        state.compareAndSet(null, list)
        return state.value ?: list
    }

    fun observe(): Flow<List<EnvFavorite>> = flow {
        load()
        emitAll(state.filterNotNull().map { l -> l.mapNotNull { EnvFavorite.parse(it) } })
    }

    suspend fun set(fav: EnvFavorite, on: Boolean) = lock.withLock {
        val cur = load()
        val next = if (on) (cur - fav.key) + fav.key else cur - fav.key
        state.value = next
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(envJson.encodeToString(ListSerializer(String.serializer()), next))
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }
}
