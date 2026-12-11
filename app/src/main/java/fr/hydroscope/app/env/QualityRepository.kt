package fr.hydroscope.app.env

import android.content.Context
import fr.hydroscope.core.common.TextSearch
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.hydrology.QualityParam
import fr.hydroscope.core.hydrology.QualityResult
import fr.hydroscope.core.hydrology.QualityStats
import fr.hydroscope.core.hydrology.BioIndex
import fr.hydroscope.core.hydrology.BioResult
import fr.hydroscope.core.hydrology.FishResult
import fr.hydroscope.data.hubeau.HubEauFishApi
import fr.hydroscope.data.hubeau.HubEauHydrobioApi
import fr.hydroscope.data.hubeau.HubEauQualiteApi
import fr.hydroscope.data.hubeau.QualiteAnalyseDto
import fr.hydroscope.data.hubeau.QualiteStationDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

private val qualityJson = Json { ignoreUnknownKeys = true; encodeDefaults = false }

/** Station de mesure de la qualité des cours d'eau (réseau Naïades). */
@Serializable
data class QualityStation(
    val code: String,
    val libelle: String? = null,
    val longitude: Double? = null,
    val latitude: Double? = null,
    val commune: String? = null,
    val departement: String? = null,
    val coursEau: String? = null,
    val masseEau: String? = null,
    val sousBassin: String? = null,
    val localisation: String? = null,
    val altitude: Double? = null,
) {
    val searchText: String by lazy { TextSearch.normalize(listOfNotNull(libelle, commune, coursEau, departement, code).joinToString(" ")) }

    companion object {
        fun from(d: QualiteStationDto): QualityStation? {
            val code = d.code?.takeIf { it.isNotBlank() } ?: return null
            return QualityStation(code, d.libelle?.trim(), d.longitude, d.latitude, d.commune, d.departement, d.coursEau, d.masseEau, d.sousBassin, d.localisation, d.altitude)
        }
    }
}

object QualityMapping {
    /** Analyse publiée → résultat ; null si paramètre hors catalogue, date ou valeur absente (jamais 0). */
    fun result(d: QualiteAnalyseDto): QualityResult? {
        val p = QualityParam.fromCode(d.codeParametre) ?: return null
        val v = d.resultat ?: return null
        val day = d.date?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return QualityResult(p, day, v, d.unite, QualityStats.isBelowLq(d.codeRemarque, d.remarque), d.qualification)
    }
}

/** Site suivi pour la biologie (macroinvertébrés : I2M2 ; poissons : IPR), dernier résultat publié. */
@Serializable
data class BioSite(
    val code: String,
    val libelle: String? = null,
    val longitude: Double? = null,
    val latitude: Double? = null,
    val coursEau: String? = null,
    val commune: String? = null,
    val departement: String? = null,
    val lastDay: String? = null,
    val lastValue: Double? = null,
    /** Classe IPR publiée (poissons) : 1 très bon … 5 mauvais. */
    val lastClass: Int? = null,
)

class QualityRepository(
    context: Context,
    private val api: HubEauQualiteApi,
    private val hydrobio: HubEauHydrobioApi,
    private val fishApi: HubEauFishApi,
) {
    private val bioSites = FileCache(
        File(context.applicationContext.filesDir, "env/hydrobio-i2m2.json"), ListSerializer(BioSite.serializer()), Duration.ofDays(7),
    )
    private val fishSites = FileCache(
        File(context.applicationContext.filesDir, "env/poissons-ipr.json"), ListSerializer(BioSite.serializer()), Duration.ofDays(7),
    )
    private val bio = ConcurrentHashMap<String, Pair<Instant, List<BioResult>>>()
    private val fish = ConcurrentHashMap<String, Pair<Instant, List<FishResult>>>()

    /** Stations dont l'I2M2 (macroinvertébrés) a été publié depuis 3 ans, avec le dernier résultat. */
    suspend fun macroinvertebrateSites(force: Boolean = false): Result<List<BioSite>> = bioSites.get(force) {
        hydrobio.indicesSince(BioIndex.I2M2.code, LocalDate.now(Zones.PARIS).minusYears(3))
            .filter { !it.code.isNullOrBlank() && it.resultat != null }
            .groupBy { it.code!! }
            .map { (code, l) ->
                val last = l.maxBy { it.date.orEmpty() }
                BioSite(code, last.libelle?.trim(), last.longitude, last.latitude, last.coursEau, last.commune, last.departement, last.date?.take(10), last.resultat)
            }
    }

    /** Stations pêchées depuis 4 ans, avec la dernière note IPR et sa classe publiée. */
    suspend fun fishSites(force: Boolean = false): Result<List<BioSite>> = fishSites.get(force) {
        fishApi.indicateursSince(LocalDate.now(Zones.PARIS).minusYears(4))
            .filter { !it.code.isNullOrBlank() }
            .groupBy { it.code!! }
            .map { (code, l) ->
                val last = l.maxBy { it.date.orEmpty() }
                BioSite(
                    code, last.libelle?.trim(), last.longitude, last.latitude, last.coursEau, last.commune, last.departement,
                    last.date?.take(10), last.ipr, FishResult.classOf(last.iprClasse)?.let { it.ordinal + 1 },
                )
            }
    }

    /** Indices biologiques d'une station (tous les prélèvements publiés), cache 6 h. */
    suspend fun biology(code: String): Result<List<BioResult>> {
        bio[code]?.takeIf { Duration.between(it.first, Instant.now()) < Duration.ofHours(6) }?.let { return Result.success(it.second) }
        return runCatching {
            hydrobio.indices(code, BioIndex.codes).mapNotNull { d ->
                val i = BioIndex.fromCode(d.codeIndice) ?: return@mapNotNull null
                val v = d.resultat ?: return@mapNotNull null
                val day = d.date?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null
                BioResult(i, day, v)
            }.distinct().sortedBy { it.day }
        }.onSuccess { bio[code] = Instant.now() to it }
    }

    /** Pêches électriques d'une station (IPR et classe publiés par l'OFB), cache 6 h. */
    suspend fun fish(code: String): Result<List<FishResult>> {
        fish[code]?.takeIf { Duration.between(it.first, Instant.now()) < Duration.ofHours(6) }?.let { return Result.success(it.second) }
        return runCatching {
            fishApi.indicateurs(code).mapNotNull { d ->
                val op = d.operation ?: return@mapNotNull null
                val day = d.date?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null
                FishResult(op, day, d.ipr, FishResult.classOf(d.iprClasse), d.protocole)
            }.distinctBy { it.operation }.sortedBy { it.day }
        }.onSuccess { fish[code] = Instant.now() to it }
    }

    /** Description minimale tirée des listes biologie si la station n'a pas de physico-chimie. */
    private suspend fun fromBioLists(code: String): QualityStation? {
        val b = bioSites.get(false) { emptyList() }.getOrNull()?.firstOrNull { it.code == code }
            ?: fishSites.get(false) { emptyList() }.getOrNull()?.firstOrNull { it.code == code }
            ?: return null
        return QualityStation(b.code, b.libelle, b.longitude, b.latitude, b.commune, b.departement, b.coursEau)
    }

    private val file = File(context.applicationContext.filesDir, "env/qualite-stations.json")
    private val lock = Mutex()
    private var memory: List<QualityStation>? = null
    private val results = ConcurrentHashMap<String, Pair<Instant, List<QualityResult>>>()
    private val details = ConcurrentHashMap<String, QualityStation>()

    fun savedAt(): Instant? = file.takeIf { it.exists() }?.let { Instant.ofEpochMilli(it.lastModified()) }

    /**
     * Stations prélevées au moins une fois ces 12 derniers mois (France entière). Copie locale de
     * 7 jours ; si le service ne répond pas, la dernière copie reste utilisée.
     */
    suspend fun stations(force: Boolean = false): Result<List<QualityStation>> = lock.withLock {
        val age = savedAt()?.let { Duration.between(it, Instant.now()) }
        if (!force && age != null && age < Duration.ofDays(7)) {
            memory?.let { return Result.success(it) }
            readLocal()?.let { memory = it; return Result.success(it) }
        }
        val r = runCatching {
            api.stationsSampledSince(LocalDate.now(Zones.PARIS).minusYears(1))
                .mapNotNull { QualityStation.from(it) }.distinctBy { it.code }
                .also { check(it.isNotEmpty()) { "Réponse vide" } }
        }
        r.onSuccess { list ->
            memory = list
            withContext(Dispatchers.IO) {
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(qualityJson.encodeToString(ListSerializer(QualityStation.serializer()), list))
                if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            }
        }
        if (r.isFailure) (memory ?: readLocal())?.let { return Result.success(it) }
        r
    }

    private suspend fun readLocal(): List<QualityStation>? = withContext(Dispatchers.IO) {
        runCatching { if (file.exists()) qualityJson.decodeFromString(ListSerializer(QualityStation.serializer()), file.readText()) else null }.getOrNull()
    }

    /** Description d'une station : copie locale si présente, sinon le service. */
    suspend fun station(code: String): QualityStation? {
        details[code]?.let { return it }
        val fromApi = runCatching { api.station(code)?.let { QualityStation.from(it) } }.getOrNull()
        val st = fromApi ?: (memory ?: readLocal())?.firstOrNull { it.code == code } ?: fromBioLists(code)
        st?.let { details[code] = it }
        return st
    }

    /** Analyses des paramètres suivis sur [years] ans (les plus récentes d'abord), cache 6 h. */
    suspend fun results(code: String, years: Long = 10): Result<List<QualityResult>> {
        results[code]?.takeIf { Duration.between(it.first, Instant.now()) < Duration.ofHours(6) }?.let { return Result.success(it.second) }
        return runCatching {
            api.analyses(code, QualityParam.codes, LocalDate.now(Zones.PARIS).minusYears(years)).mapNotNull { QualityMapping.result(it) }
        }.onSuccess { results[code] = Instant.now() to it }
    }

    /** Dernières analyses publiées (accueil) : le prélèvement le plus récent suffit. */
    suspend fun latest(code: String): Result<List<QualityResult>> {
        results[code]?.let { return Result.success(it.second) }
        return runCatching { api.latest(code, QualityParam.codes).mapNotNull { QualityMapping.result(it) } }
    }
}
