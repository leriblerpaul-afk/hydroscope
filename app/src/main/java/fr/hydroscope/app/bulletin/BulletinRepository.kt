package fr.hydroscope.app.bulletin

import fr.hydroscope.app.env.OndeObs
import fr.hydroscope.app.env.OndeRepository
import fr.hydroscope.core.data.FloodRepository
import fr.hydroscope.core.data.StationPin
import fr.hydroscope.core.data.StationRepository
import fr.hydroscope.core.hydrology.Bulletin
import fr.hydroscope.core.hydrology.StationMove
import fr.hydroscope.core.model.OfficialVigilance
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.TimePoint
import fr.hydroscope.data.hubeau.HubEauHydrometryApi
import fr.hydroscope.data.hubeau.ObservationTrDto
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Nom d'une station absente du référentiel local (lu sur Hub'Eau à la demande). */
data class StationLabel(val label: String?, val river: String?, val departement: String?)

/** Variation d'une station, avec ce qu'il faut pour l'afficher. */
data class BulletinMove(val move: StationMove, val pin: StationPin?, val departement: String?)

data class DebitsPart(val moves: List<BulletinMove>, val acquiredAt: Instant)

data class VigilancePart(val active: List<OfficialVigilance>, val acquiredAt: Instant?)

/** Dernière campagne ONDE (observations du même mois que la plus récente). */
data class AssecsPart(val obs: List<OndeObs>, val lastDay: LocalDate?)

/**
 * Données du bulletin « météo des rivières ». Chaque partie est indépendante : une source en échec
 * est signalée sans empêcher les autres (jamais de valeur de remplacement).
 */
class BulletinRepository(
    private val hubEau: HubEauHydrometryApi,
    private val stations: StationRepository,
    private val floods: FloodRepository,
    private val onde: OndeRepository,
    private val clock: () -> Instant = Instant::now,
) {
    private val lock = Mutex()
    private var cached: DebitsPart? = null

    /**
     * Débits de toutes les stations : dernière mesure publiée (100 dernières minutes) comparée à
     * celle d'il y a 24 h. Mis en cache 30 min. Débits publiés en l/s, convertis en m³/s.
     */
    suspend fun debits(force: Boolean = false): Result<DebitsPart> = lock.withLock {
        val now = clock()
        cached?.takeIf { !force && Duration.between(it.acquiredAt, now) < Duration.ofMinutes(30) }?.let { return@withLock Result.success(it) }
        runCatching {
            // 1) Dernières mesures de toutes les stations (fenêtre couvrant les envois par lots horaires).
            val recent = points(hubEau.observationsAll(Quantity.DISCHARGE, now.minus(Bulletin.RECENT_WINDOW), null))
            // 2) Mesure d'il y a 24 h, station par station, par lots de codes sur des fenêtres étroites.
            val latest = recent.mapValues { (_, pts) -> pts.maxOf { it.time } }
            val batches = Bulletin.pastBatches(latest)
            val gate = kotlinx.coroutines.sync.Semaphore(6)
            val past = coroutineScope {
                batches.map { b ->
                    async {
                        gate.withPermit {
                            // Un nouvel essai, puis l'échec remonte : pas de bulletin partiel silencieux.
                            runCatching { hubEau.observationsBetween(b.codes, Quantity.DISCHARGE, b.from, b.to) }
                                .getOrElse { hubEau.observationsBetween(b.codes, Quantity.DISCHARGE, b.from, b.to) }
                        }
                    }
                }.flatMap { it.await() }
            }
            val moves = Bulletin.moves(recent, points(past), tolerance = Duration.ofMinutes(20))
            val pins = runCatching { stations.pins() }.getOrDefault(emptyList()).associateBy { it.id.code }
            val part = DebitsPart(
                moves.map { m -> pins[m.code].let { p -> BulletinMove(m, p, Departements.normalize(p?.departmentCode)) } },
                now,
            )
            cached = part
            part
        }
    }

    private val labels = HashMap<String, StationLabel>()

    /**
     * Noms des stations affichées dans les classements quand le référentiel local n'est pas encore
     * téléchargé (premier lancement) : une requête Hub'Eau par station, au plus une dizaine.
     */
    suspend fun labels(codes: List<String>): Map<String, StationLabel> = coroutineScope {
        codes.filter { it !in labels }.map { code ->
            async { code to runCatching { hubEau.station(code) }.getOrNull() }
        }.forEach { d ->
            val (code, dto) = d.await()
            if (dto != null) labels[code] = StationLabel(dto.libelleStation, dto.libelleCoursEau, Departements.normalize(dto.codeDepartement))
        }
        codes.mapNotNull { c -> labels[c]?.let { c to it } }.toMap()
    }

    private fun points(rows: List<ObservationTrDto>): Map<String, List<TimePoint>> = rows.mapNotNull { r ->
        val code = r.codeStation ?: return@mapNotNull null
        val v = r.resultatObs ?: return@mapNotNull null
        val t = runCatching { Instant.parse(r.dateObs) }.getOrNull() ?: return@mapNotNull null
        code to TimePoint(t, v / 1000.0)
    }.groupBy({ it.first }, { it.second })

    /** Vigilance Vigicrues : la dernière carte enregistrée sert si l'actualisation échoue (date affichée). */
    suspend fun vigilance(): Result<VigilancePart> {
        val r = floods.refreshVigilance()
        val at = floods.vigilanceAcquiredAt()
            ?: return Result.failure(r.exceptionOrNull() ?: IllegalStateException("Vigilance indisponible"))
        return runCatching { VigilancePart(floods.activeVigilance(), at) }
    }

    suspend fun assecs(): Result<AssecsPart> = onde.latestByStation().map { list ->
        val last = list.mapNotNull { it.day }.maxOrNull()
        val campaign = if (last == null) emptyList() else list.filter { o -> o.day?.let { it.year == last.year && it.month == last.month } == true }
        AssecsPart(campaign, last)
    }
}
