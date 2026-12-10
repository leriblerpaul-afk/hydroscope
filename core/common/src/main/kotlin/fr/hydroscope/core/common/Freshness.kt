package fr.hydroscope.core.common

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Ancienneté d'une mesure : une donnée ancienne n'est jamais présentée comme actuelle. */
enum class Freshness(val label: String) {
    CURRENT("Mesure récente"),
    RECENT("Mesure de plus de 2 h"),
    OLD("Mesure ancienne"),
    VERY_OLD("Mesure très ancienne"),
    ;

    companion object {
        fun of(observedAt: Instant, now: Instant): Freshness {
            val age = Duration.between(observedAt, now)
            return when {
                age <= Duration.ofHours(2) -> CURRENT
                age <= Duration.ofHours(12) -> RECENT
                age <= Duration.ofDays(3) -> OLD
                else -> VERY_OLD
            }
        }
    }
}

/** Dates et durées en français, dans le fuseau de la station. */
object FrenchDates {
    private val fr = Locale.FRANCE
    val dayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", fr)
    val dayShortFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM", fr)
    val hourFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH'h'mm", fr)
    val dateTimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH'h'mm", fr)
    val monthYearFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", fr)

    private val months = listOf(
        "janvier", "février", "mars", "avril", "mai", "juin",
        "juillet", "août", "septembre", "octobre", "novembre", "décembre",
    )

    fun monthName(month: Int): String = months[month - 1]

    /** « de décembre », « d'août », « d'avril », « d'octobre ». */
    fun ofMonth(month: Int): String {
        val name = monthName(month)
        return if (name.first() in "aeiouy") "d'$name" else "de $name"
    }

    fun dateTime(t: Instant, zone: ZoneId): String = t.atZone(zone).format(dateTimeFmt)

    /** « à l'instant », « il y a 12 min », « il y a 2 h 05 », « aujourd'hui à 08h40 », « hier à 14h30 », « le 28/11 à 14h30 ». */
    fun relative(t: Instant, now: Instant, zone: ZoneId): String {
        val d = Duration.between(t, now).seconds
        val z = t.atZone(zone)
        val today = now.atZone(zone).toLocalDate()
        return when {
            d < 0 -> "le ${z.format(dayShortFmt)} à ${z.format(hourFmt)}"
            d < 60 -> "à l'instant"
            d < 3600 -> "il y a ${d / 60} min"
            d < 6 * 3600 -> "il y a ${d / 3600} h ${"%02d".format((d % 3600) / 60)}"
            z.toLocalDate() == today -> "aujourd'hui à ${z.format(hourFmt)}"
            z.toLocalDate() == today.minusDays(1) -> "hier à ${z.format(hourFmt)}"
            z.year == today.year -> "le ${z.format(dayShortFmt)} à ${z.format(hourFmt)}"
            else -> "le ${z.format(dayFmt)}"
        }
    }

    /** Durée lisible : « 45 min », « 3 h », « 2 jours ». */
    fun duration(d: Duration): String {
        val minutes = d.toMinutes()
        return when {
            minutes < 60 -> "$minutes min"
            minutes < 48 * 60 -> "${minutes / 60} h"
            else -> "${minutes / (24 * 60)} jours"
        }
    }

    fun day(d: LocalDate): String = d.format(dayFmt)
}
