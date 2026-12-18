package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.i18n.tr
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
        if (v == null || q == null) return tr("${l.name} : pas de mesure récente", "${l.name}: no recent measurement")
        val change = l.change24h?.let { tr(" (${FrenchFormat.signedPercent(it)} en 24 h)", " (${FrenchFormat.signedPercent(it)} in 24 h)") }.orEmpty()
        return tr("${l.name} : ${FrenchFormat.valueWithUnit(q, v)}$change", "${l.name}: ${FrenchFormat.valueWithUnit(q, v)}$change")
    }

    /** [vigilanceCounts] : nombre de tronçons par niveau (2 jaune, 3 orange, 4 rouge) ; null si inconnue. */
    fun compose(lines: List<Line>, vigilanceCounts: Map<Int, Int>?): Text? {
        if (lines.isEmpty()) return null
        val shown = lines.take(MAX_LINES).map(::line)
        val more = (lines.size - MAX_LINES).takeIf { it > 0 }?.let { listOf(tr("et $it autre${if (it > 1) "s" else ""} station${if (it > 1) "s" else ""}", "and $it other station${if (it > 1) "s" else ""}")) }.orEmpty()
        val vig = when {
            vigilanceCounts == null -> null
            vigilanceCounts.values.sum() == 0 -> tr("Aucune vigilance crues en cours (Vigicrues).", "No flood warning in progress (Vigicrues).")
            else -> tr("Vigilance crues (Vigicrues) : ", "Flood warning (Vigicrues): ") + listOf(4 to tr("rouge", "red"), 3 to "orange", 2 to tr("jaune", "yellow"))
                .mapNotNull { (lvl, name) -> vigilanceCounts[lvl]?.takeIf { it > 0 }?.let { tr("$it tronçon${if (it > 1) "s" else ""} en $name", "$it section${if (it > 1) "s" else ""} on $name") } }
                .joinToString(", ") + "."
        }
        val red = (vigilanceCounts?.get(4) ?: 0) + (vigilanceCounts?.get(3) ?: 0) > 0
        return Text(
            title = if (red) tr("Vos rivières ce matin · vigilance crues en cours", "Your rivers this morning · flood warning in progress") else tr("Vos rivières ce matin", "Your rivers this morning"),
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
