package fr.hydroscope.core.hydrology

import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.model.Quantity
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Résumé du matin (notification facultative) : dernière mesure de chaque station suivie et
 * vigilance crues en cours. Uniquement des valeurs publiées : une station sans mesure récente est
 * dite « sans mesure récente », jamais à zéro.
 */
object MorningSummary {
    data class Line(
        val name: String,
        val quantity: Quantity?,
        val value: Double?,
        /** Évolution relative sur environ 24 h. */
        val change24h: Double?,
    )

    data class Text(val title: String, val body: String)

    /** Au-delà, les autres stations sont résumées par « et N autres ». */
    const val MAX_LINES = 6

    /** Heure du résumé (heure de Paris). */
    val TIME: LocalTime = LocalTime.of(7, 30)

    fun line(l: Line): String {
        val v = l.value
        val q = l.quantity
        if (v == null || q == null) return "${l.name} : pas de mesure récente"
        val change = l.change24h?.let { " (${FrenchFormat.signedPercent(it)} en 24 h)" }.orEmpty()
        return "${l.name} : ${FrenchFormat.valueWithUnit(q, v)}$change"
    }

    /** [vigilanceCounts] : nombre de tronçons par niveau (2 jaune, 3 orange, 4 rouge) ; null si inconnue. */
    fun compose(lines: List<Line>, vigilanceCounts: Map<Int, Int>?): Text? {
        if (lines.isEmpty()) return null
        val shown = lines.take(MAX_LINES).map(::line)
        val more = (lines.size - MAX_LINES).takeIf { it > 0 }?.let { listOf("et $it autre${if (it > 1) "s" else ""} station${if (it > 1) "s" else ""}") }.orEmpty()
        val vig = when {
            vigilanceCounts == null -> null
            vigilanceCounts.values.sum() == 0 -> "Aucune vigilance crues en cours (Vigicrues)."
            else -> "Vigilance crues (Vigicrues) : " + listOf(4 to "rouge", 3 to "orange", 2 to "jaune")
                .mapNotNull { (lvl, name) -> vigilanceCounts[lvl]?.takeIf { it > 0 }?.let { "$it tronçon${if (it > 1) "s" else ""} en $name" } }
                .joinToString(", ") + "."
        }
        val red = (vigilanceCounts?.get(4) ?: 0) + (vigilanceCounts?.get(3) ?: 0) > 0
        return Text(
            title = if (red) "Vos rivières ce matin · vigilance crues en cours" else "Vos rivières ce matin",
            body = (shown + more + listOfNotNull(vig)).joinToString("\n"),
        )
    }

    /** Délai jusqu'au prochain résumé (aujourd'hui si l'heure n'est pas passée, sinon demain). */
    fun delayUntilNext(now: Instant, zone: ZoneId, at: LocalTime = TIME): java.time.Duration {
        val local = now.atZone(zone)
        var next = LocalDateTime.of(local.toLocalDate(), at).atZone(zone)
        if (!next.toInstant().isAfter(now)) next = LocalDateTime.of(local.toLocalDate().plusDays(1), at).atZone(zone)
        return java.time.Duration.between(now, next.toInstant())
    }
}
