package fr.hydroscope.core.common

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import fr.hydroscope.core.model.i18n.Lang
import fr.hydroscope.core.model.i18n.tr

/** Ancienneté d'une mesure : une donnée ancienne n'est jamais présentée comme actuelle. */
enum class Freshness(private val fr: String, private val en: String) {
    CURRENT("Mesure récente", "Recent reading"),
    RECENT("Mesure de plus de 2 h", "Reading over 2 h old"),
    OLD("Mesure ancienne", "Old reading"),
    VERY_OLD("Mesure très ancienne", "Very old reading"),
    ;

    val label: String get() = tr(fr, en)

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
    val hourFmt: DateTimeFormatter get() = if (Lang.isFrench) hourFrFmt else hourEnFmt
    private val hourFrFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH'h'mm", fr)
    val dateTimeFmt: DateTimeFormatter get() =
        when {
            Lang.isFrench -> DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH'h'mm", fr)
            Lang.current == fr.hydroscope.core.model.i18n.AppLanguage.EN -> DateTimeFormatter.ofPattern("dd/MM/yyyy 'at' HH:mm", Locale.UK)
            else -> DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Lang.locale)
        }
    val monthYearFmt: DateTimeFormatter get() = DateTimeFormatter.ofPattern("LLLL yyyy", Lang.locale)
    private val hourEnFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)

    private val months = listOf(
        "janvier", "février", "mars", "avril", "mai", "juin",
        "juillet", "août", "septembre", "octobre", "novembre", "décembre",
    )

    private val monthsEn = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )

    fun monthName(month: Int): String = when {
        Lang.isFrench -> months[month - 1]
        Lang.current == fr.hydroscope.core.model.i18n.AppLanguage.EN -> monthsEn[month - 1]
        else -> java.time.Month.of(month).getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, Lang.locale)
    }

    /** « de décembre », « d'août », « d'avril », « d'octobre ». */
    fun ofMonth(month: Int): String {
        if (Lang.current == fr.hydroscope.core.model.i18n.AppLanguage.EN) return "of ${monthName(month)}"
        if (!Lang.isFrench) return monthName(month)
        val name = monthName(month)
        return if (name.first() in "aeiouy") "d'$name" else "de $name"
    }

    fun dateTime(t: Instant, zone: ZoneId): String = t.atZone(zone).format(dateTimeFmt)

    /** « à l'instant », « il y a 12 min », « il y a 2 h 05 », « aujourd'hui à 08h40 », « hier à 14h30 », « le 28/11 à 14h30 ». */
    fun relative(t: Instant, now: Instant, zone: ZoneId): String {
        val d = Duration.between(t, now).seconds
        val z = t.atZone(zone)
        val today = now.atZone(zone).toLocalDate()
        if (!Lang.isFrench) return when {
            d < 0 -> tr("on {0} at {1}", "on {0} at {1}", (z.format(dayShortFmt)), (z.format(hourEnFmt)))
            d < 60 -> tr("just now", "just now")
            d < 3600 -> tr("{0} min ago", "{0} min ago", (d / 60))
            d < 6 * 3600 -> tr("{0} h {1} ago", "{0} h {1} ago", (d / 3600), ("%02d".format((d % 3600) / 60)))
            z.toLocalDate() == today -> tr("today at {0}", "today at {0}", (z.format(hourEnFmt)))
            z.toLocalDate() == today.minusDays(1) -> tr("yesterday at {0}", "yesterday at {0}", (z.format(hourEnFmt)))
            z.year == today.year -> tr("on {0} at {1}", "on {0} at {1}", (z.format(dayShortFmt)), (z.format(hourEnFmt)))
            else -> tr("on {0}", "on {0}", (z.format(dayFmt)))
        }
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
            else -> "${minutes / (24 * 60)} ${tr("jours", "days")}"
        }
    }

    fun day(d: LocalDate): String = d.format(dayFmt)
}
