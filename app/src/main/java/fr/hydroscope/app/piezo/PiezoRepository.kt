package fr.hydroscope.app.piezo

import android.content.Context
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.TextSearch
import fr.hydroscope.core.hydrology.NappeClass
import fr.hydroscope.core.hydrology.PiezoStats
import fr.hydroscope.core.hydrology.PiezoStatsResult
import fr.hydroscope.core.model.DailyValue
import fr.hydroscope.data.hubeau.HubEauPiezoApi
import fr.hydroscope.data.hubeau.PiezoStationDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap

/** Piézomètre du référentiel ADES (Hub'Eau Piézométrie). Aucune valeur n'est complétée ou devinée. */
@Serializable
data class Piezometer(
    val bssId: String,
    val codeBss: String? = null,
    val commune: String? = null,
    val departement: String? = null,
    val nomDepartement: String? = null,
    val libelle: String? = null,
    val nappe: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitude: Double? = null,
    val firstDate: String? = null,
    val lastDate: String? = null,
    val measures: Int? = null,
) {
    val name: String get() = commune?.takeIf { it.isNotBlank() }?.let { FrenchFormat.placeName(it) } ?: codeBss ?: bssId

    /** Nom court de la nappe (« Alluvions de la vallée du Doubs »), d'après la masse d'eau publiée. */
    val nappeShort: String? get() = nappe?.let { n ->
        var s: String = n
        for (cut in listOf(" entre ", " depuis ", " et formations", " - ", " (", ",")) {
            val i = s.indexOf(cut)
            if (i > 12) s = s.substring(0, i)
        }
        s.trim().let { if (it.length > 60) it.take(58).trimEnd() + "…" else it }
    }

    /** Dernière mesure publiée il y a moins de 400 jours. */
    fun isActive(today: LocalDate): Boolean =
        lastDate?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.isAfter(today.minusDays(400)) == true

    val searchText: String by lazy {
        TextSearch.normalize(listOfNotNull(commune, codeBss, bssId, departement, nomDepartement, nappe, libelle).joinToString(" "))
    }

    companion object {
        fun from(d: PiezoStationDto): Piezometer? {
            val id = d.bssId?.takeIf { it.isNotBlank() } ?: return null
            return Piezometer(
                bssId = id,
                codeBss = d.codeBss,
                commune = d.commune,
                departement = d.departement,
                nomDepartement = d.nomDepartement,
                libelle = d.libelle,
                nappe = d.massesEau?.firstOrNull(),
                latitude = d.latitude,
                longitude = d.longitude,
                altitude = d.altitude?.replace(',', '.')?.toDoubleOrNull(),
                firstDate = d.dateDebut?.take(10),
                lastDate = d.dateFin?.take(10),
                measures = d.nbMesures,
            )
        }
    }
}

data class PiezoDay(val day: LocalDate, val level: Double, val depth: Double?)

/** Dernière mesure connue : temps réel (télétransmise) ou journalière. */
data class PiezoLatest(val time: Instant, val level: Double, val depth: Double?, val realtime: Boolean)

data class PiezoPoint(val time: Instant, val level: Double, val depth: Double?)

data class PiezoSituation(val cls: NappeClass, val quantile: Double)

/**
 * Dépôt des nappes. Tout est stocké dans des fichiers privés (pas de base de données) :
 * référentiel national (rafraîchi chaque semaine), nappes suivies, chronique journalière par
 * piézomètre (téléchargée une fois puis complétée). Le temps réel reste en mémoire (15 min).
 */
class PiezoRepository(context: Context, private val api: HubEauPiezoApi, private val clock: () -> Instant = Instant::now) {
    private val dir = File(context.applicationContext.filesDir, "piezo").apply { mkdirs() }
    private val daysDir = File(dir, "jours").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val refFile = File(dir, "stations-actifs.json")
    private val followedFile = File(dir, "suivis.json")

    private val refLock = Mutex()
    private var referential: List<Piezometer>? = null
    private val locks = ConcurrentHashMap<String, Mutex>()
    private fun lock(id: String) = locks.getOrPut(id) { Mutex() }
    private val statsCache = ConcurrentHashMap<String, Pair<LocalDate, PiezoStatsResult>>()
    private val trCache = ConcurrentHashMap<String, Pair<Instant, List<PiezoPoint>>>()
    private val followed = MutableStateFlow<List<String>?>(null)

    // ------------------------------------------------------------------ référentiel

    fun referentialAge(): Duration? =
        refFile.takeIf { it.exists() }?.let { Duration.between(Instant.ofEpochMilli(it.lastModified()), clock()) }

    /** Référentiel national : fichier local, téléchargé s'il est absent ou âgé de plus de 7 jours. */
    suspend fun referential(onProgress: (Int, Int?) -> Unit = { _, _ -> }): Result<List<Piezometer>> = refLock.withLock {
        referential?.takeIf { (referentialAge() ?: Duration.ZERO) < Duration.ofDays(7) }?.let { return Result.success(it) }
        val local = withContext(Dispatchers.IO) {
            runCatching { if (refFile.exists()) json.decodeFromString(ListSerializer(Piezometer.serializer()), refFile.readText()) else null }.getOrNull()
        }
        val fresh = local != null && (referentialAge() ?: Duration.ofDays(999)) < Duration.ofDays(7)
        if (fresh) {
            referential = local
            return Result.success(local!!)
        }
        val downloaded = runCatching {
            // Piézomètres mesurés depuis deux ans (les autres restent consultables par leur fiche).
            val list = api.allStations(LocalDate.now().minusYears(2), onProgress).mapNotNull { Piezometer.from(it) }.distinctBy { it.bssId }
            check(list.isNotEmpty()) { "Référentiel vide" }
            withContext(Dispatchers.IO) { writeAtomic(refFile, json.encodeToString(ListSerializer(Piezometer.serializer()), list)) }
            list
        }
        downloaded.onSuccess { referential = it }
        // En cas d'échec, l'ancien référentiel reste utilisable (avec sa date).
        if (downloaded.isFailure && local != null) {
            referential = local
            return Result.success(local)
        }
        downloaded
    }

    suspend fun get(bssId: String): Piezometer? =
        referential?.firstOrNull { it.bssId == bssId }
            ?: referential().getOrNull()?.firstOrNull { it.bssId == bssId }
            ?: runCatching { api.station(bssId)?.let { Piezometer.from(it) } }.getOrNull()

    suspend fun search(query: String, limit: Int = 80): List<Piezometer> {
        val all = referential().getOrNull().orEmpty()
        val tokens = TextSearch.tokens(query)
        if (tokens.isEmpty()) return emptyList()
        val today = LocalDate.now()
        return withContext(Dispatchers.Default) {
            all.asSequence().filter { TextSearch.matches(it.searchText, tokens) }
                .sortedWith(compareByDescending<Piezometer> { it.isActive(today) }.thenBy { it.name })
                .take(limit).toList()
        }
    }

    // ------------------------------------------------------------------ nappes suivies

    private suspend fun loadFollowed(): List<String> {
        followed.value?.let { return it }
        val list = withContext(Dispatchers.IO) {
            runCatching { if (followedFile.exists()) json.decodeFromString(ListSerializer(String.serializer()), followedFile.readText()) else emptyList() }
                .getOrDefault(emptyList())
        }
        followed.compareAndSet(null, list)
        return followed.value ?: list
    }

    fun observeFollowed(): Flow<List<String>> = flow {
        loadFollowed()
        emitAll(followed.filterNotNull())
    }

    suspend fun setFollowed(bssId: String, follow: Boolean) {
        val now = loadFollowed()
        val next = if (follow) (now - bssId) + bssId else now - bssId
        withContext(Dispatchers.IO) { writeAtomic(followedFile, json.encodeToString(ListSerializer(String.serializer()), next)) }
        followed.value = next
    }

    // ------------------------------------------------------------------ mesures

    private fun daysFile(id: String) = File(daysDir, id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".csv")

    fun hasChronicle(id: String): Boolean = daysFile(id).exists()

    /** Chronique journalière enregistrée (ordre croissant). */
    suspend fun days(id: String): List<PiezoDay> = withContext(Dispatchers.IO) {
        val f = daysFile(id)
        if (!f.exists()) return@withContext emptyList()
        f.readLines().mapNotNull { line ->
            val p = line.split(';')
            val day = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val lvl = p.getOrNull(1)?.toDoubleOrNull() ?: return@mapNotNull null
            PiezoDay(LocalDate.ofEpochDay(day), lvl, p.getOrNull(2)?.toDoubleOrNull())
        }
    }

    /**
     * Chronique complète au premier affichage, puis seulement les 60 derniers jours (corrections
     * du producteur comprises). Les jours sans niveau publié restent absents.
     */
    suspend fun refreshDays(id: String): Result<Int> = lock(id).withLock {
        runCatching {
            val existing = days(id)
            val from = existing.lastOrNull()?.day?.minusDays(60)
            val fetched = api.chroniques(id, from).mapNotNull { d ->
                val v = d.niveau ?: return@mapNotNull null
                val day = d.date?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null
                PiezoDay(day, v, d.profondeur)
            }
            val merged = (existing.associateBy { it.day } + fetched.associateBy { it.day }).values.sortedBy { it.day }
            withContext(Dispatchers.IO) {
                writeAtomic(daysFile(id), merged.joinToString("\n") { "${it.day.toEpochDay()};${it.level};${it.depth ?: ""}" })
            }
            statsCache.remove(id)
            fetched.size
        }
    }

    /** Niveaux temps réel des 30 derniers jours (piézomètres télétransmis ; liste vide sinon). */
    suspend fun realtime(id: String, force: Boolean = false): Result<List<PiezoPoint>> {
        trCache[id]?.takeIf { !force && Duration.between(it.first, clock()) < Duration.ofMinutes(15) }?.let { return Result.success(it.second) }
        return runCatching {
            val from = LocalDate.now(ZoneOffset.UTC).minusDays(30)
            api.chroniquesTr(id, from).mapNotNull { d ->
                val v = d.niveau ?: return@mapNotNull null
                val t = d.date?.let { parseInstant(it) } ?: return@mapNotNull null
                PiezoPoint(t, v, d.profondeur)
            }.distinctBy { it.time }.sortedBy { it.time }
        }.onSuccess { trCache[id] = clock() to it }
    }

    fun cachedRealtime(id: String): List<PiezoPoint> = trCache[id]?.second.orEmpty()

    fun latest(days: List<PiezoDay>, realtime: List<PiezoPoint>): PiezoLatest? {
        val tr = realtime.lastOrNull()
        val d = days.lastOrNull()
        val dayInstant = d?.day?.atTime(12, 0)?.toInstant(ZoneOffset.UTC)
        return when {
            tr != null && (dayInstant == null || !tr.time.isBefore(dayInstant)) -> PiezoLatest(tr.time, tr.level, tr.depth, true)
            d != null -> PiezoLatest(dayInstant!!, d.level, d.depth, false)
            else -> null
        }
    }

    /** Statistiques sur toute la chronique (null tant qu'elle n'est pas téléchargée). */
    suspend fun stats(id: String, days: List<PiezoDay>): PiezoStatsResult? {
        val last = days.lastOrNull()?.day ?: return null
        statsCache[id]?.takeIf { it.first == last }?.let { return it.second }
        val s = withContext(Dispatchers.Default) { PiezoStats.compute(days.map { DailyValue(it.day, it.level) }) }
        statsCache[id] = last to s
        return s
    }

    fun situation(latest: PiezoLatest?, stats: PiezoStatsResult?): PiezoSituation? {
        if (latest == null || stats == null) return null
        val day = latest.time.atZone(ZoneOffset.UTC).toLocalDate()
        return PiezoStats.classify(latest.level, day, stats)?.let { (c, q) -> PiezoSituation(c, q) }
    }

    private fun parseInstant(s: String): Instant? =
        runCatching { Instant.parse(s) }.getOrNull()
            ?: runCatching { java.time.OffsetDateTime.parse(s).toInstant() }.getOrNull()
            ?: runCatching { java.time.LocalDateTime.parse(s).toInstant(ZoneOffset.UTC) }.getOrNull()

    private fun writeAtomic(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
    }
}
