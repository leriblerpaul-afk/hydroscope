package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.GeoPoint
import fr.hydroscope.core.model.Station
import fr.hydroscope.core.model.StationKind
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Stations voisines sur le même cours d'eau (même code Sandre du cours d'eau), de part et d'autre
 * de la station affichée. L'ordre amont → aval est celui du code hydrographique Sandre des stations,
 * attribué de l'amont vers l'aval le long d'un cours d'eau (même règle que l'accueil et le widget).
 * Rien n'est déduit d'un nom ni d'une position ; les stations fermées sont écartées.
 */
object RiverNeighbors {
    data class Neighbors(
        /** Stations en amont, de la plus éloignée à la plus proche (ordre amont → aval). */
        val upstream: List<Station>,
        /** Stations en aval, de la plus proche à la plus éloignée (ordre amont → aval). */
        val downstream: List<Station>,
    ) {
        val isEmpty: Boolean get() = upstream.isEmpty() && downstream.isEmpty()
    }

    fun pick(current: Station, sameRiver: List<Station>, perSide: Int = 3): Neighbors {
        val river = current.riverCode?.takeIf { it.isNotBlank() } ?: return Neighbors(emptyList(), emptyList())
        val line = sameRiver
            .filter { it.riverCode == river && it.kind == StationKind.HYDROMETRIC_STATION }
            .filter { it.id == current.id || (it.active != false && it.closedOn == null) }
            .distinctBy { it.id }
            .sortedBy { it.id.code }
        val i = line.indexOfFirst { it.id == current.id }
        if (i < 0) return Neighbors(emptyList(), emptyList())
        return Neighbors(
            upstream = line.subList(maxOf(0, i - perSide), i),
            downstream = line.subList(i + 1, minOf(line.size, i + 1 + perSide)),
        )
    }

    /** Distance à vol d'oiseau en kilomètres (pas la distance le long de la rivière). */
    fun crowFliesKm(a: GeoPoint?, b: GeoPoint?): Double? {
        if (a == null || b == null) return null
        val r = 6371.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(h))
    }

    /**
     * Évolution sur environ 24 h : dernière valeur comparée à la mesure la plus proche d'il y a 24 h
     * (à ± 2 h près). null si l'une des deux manque : jamais de valeur supposée.
     */
    fun change24h(points: List<Pair<java.time.Instant, Double>>): Double? {
        if (points.size < 2) return null
        val sorted = points.sortedBy { it.first }
        val (t, v) = sorted.last()
        val target = t.minusSeconds(24 * 3600)
        val past = sorted.minByOrNull { kotlin.math.abs(it.first.epochSecond - target.epochSecond) } ?: return null
        if (kotlin.math.abs(past.first.epochSecond - target.epochSecond) > 2 * 3600) return null
        if (past.second <= 0.0) return null
        return (v - past.second) / past.second
    }
}
