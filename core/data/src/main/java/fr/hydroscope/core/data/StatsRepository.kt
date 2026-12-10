package fr.hydroscope.core.data

import fr.hydroscope.core.hydrology.DischargeStats
import fr.hydroscope.core.hydrology.HeightStats
import fr.hydroscope.core.hydrology.HydroStats
import fr.hydroscope.core.model.Station
import fr.hydroscope.data.hubeau.ElabQuantity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** Statistiques d'une station, calculées par HydroScope à partir des chroniques Hub'Eau. */
sealed interface StationStats {
    val computedAt: Instant

    data class Discharge(val stats: DischargeStats, override val computedAt: Instant) : StationStats
    data class Height(val stats: HeightStats, override val computedAt: Instant) : StationStats
}

/**
 * Calcule les statistiques (module, étiages, crues, débits classés) d'une station à partir des
 * débits moyens journaliers (QmnJ) et des maxima instantanés journaliers (QIXnJ) de son site,
 * ou des hauteurs maximales journalières (HIXnJ) pour une station de hauteur seule.
 */
class StatsRepository(
    private val observations: ObservationRepository,
    private val clock: () -> Instant = Instant::now,
) {
    companion object {
        val MAX_AGE: Duration = Duration.ofHours(12)
    }

    private val cache = ConcurrentHashMap<String, StationStats>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    /** Code sous lequel les débits élaborés sont publiés : le site, à défaut la station. */
    fun dischargeEntity(station: Station): String = station.siteCode ?: station.id.code

    fun cached(station: Station): StationStats? = cache[station.id.toString()]

    /**
     * null : aucune chronique publiée pour cette station (ni débit, ni hauteur).
     * Échec : chronique impossible à télécharger et rien en mémoire locale.
     */
    suspend fun compute(station: Station, force: Boolean = false, today: LocalDate = LocalDate.now()): Result<StationStats?> {
        val key = station.id.toString()
        return locks.getOrPut(key) { Mutex() }.withLock {
            runCatching {
                if (!force) cache[key]?.let { if (Duration.between(it.computedAt, clock()) < MAX_AGE) return@runCatching it }
                val maxAge = if (force) Duration.ZERO else MAX_AGE
                val qEntity = dischargeEntity(station)
                val rq = observations.refreshElab(qEntity, ElabQuantity.QMNJ, maxAge)
                val daily = observations.elab(qEntity, ElabQuantity.QMNJ)
                val result: StationStats? = if (daily.isNotEmpty()) {
                    observations.refreshElab(qEntity, ElabQuantity.QIXNJ, maxAge)
                    val inst = observations.elab(qEntity, ElabQuantity.QIXNJ)
                    val s = withContext(Dispatchers.Default) { HydroStats.discharge(daily, inst, today) }
                    StationStats.Discharge(s, clock())
                } else {
                    val rh = observations.refreshElab(station.id.code, ElabQuantity.HIXNJ, maxAge)
                    val h = observations.elab(station.id.code, ElabQuantity.HIXNJ)
                    if (h.isEmpty()) {
                        (rq.exceptionOrNull() ?: rh.exceptionOrNull())?.let { throw it }
                        null
                    } else {
                        StationStats.Height(withContext(Dispatchers.Default) { HydroStats.height(h, today) }, clock())
                    }
                }
                result?.let { cache[key] = it }
                result
            }
        }
    }
}
