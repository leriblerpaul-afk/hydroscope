package fr.hydroscope.core.common

import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.i18n.Lang
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

/**
 * Formats numériques français : virgule décimale, espace fine insécable comme séparateur
 * de milliers, espace insécable avant l'unité. Une valeur absente s'affiche « — », jamais 0.
 */
object FrenchFormat {
    const val NBSP = ' '
    const val NARROW_NBSP = ' '
    const val MISSING = "—"

    private val symbols = DecimalFormatSymbols(Locale.FRANCE).apply {
        groupingSeparator = NARROW_NBSP
        decimalSeparator = ','
        minusSign = '−'
    }

    /** En anglais : point décimal et virgule pour les milliers. */
    private val symbolsEn = DecimalFormatSymbols(Locale.UK).apply {
        groupingSeparator = ','
        decimalSeparator = '.'
        minusSign = '−'
    }

    /** Séparateurs selon la langue : ceux du pays pour les langues européennes, anglais sinon. */
    private val symbolsByLanguage = java.util.concurrent.ConcurrentHashMap<fr.hydroscope.core.model.i18n.AppLanguage, DecimalFormatSymbols>()

    private fun currentSymbols(): DecimalFormatSymbols {
        val lang = Lang.current
        return when (lang) {
            fr.hydroscope.core.model.i18n.AppLanguage.FR -> symbols
            fr.hydroscope.core.model.i18n.AppLanguage.DE, fr.hydroscope.core.model.i18n.AppLanguage.ES,
            fr.hydroscope.core.model.i18n.AppLanguage.IT, fr.hydroscope.core.model.i18n.AppLanguage.PT,
            fr.hydroscope.core.model.i18n.AppLanguage.NL, fr.hydroscope.core.model.i18n.AppLanguage.PL,
            -> symbolsByLanguage.getOrPut(lang) {
                DecimalFormatSymbols(Lang.locale).apply {
                    minusSign = '−'
                    // Espace insécable fine plutôt qu'une espace ordinaire comme séparateur des milliers.
                    if (groupingSeparator.isWhitespace()) groupingSeparator = NARROW_NBSP
                }
            }
            else -> symbolsEn
        }
    }

    private fun pattern(decimals: Int): DecimalFormat =
        DecimalFormat(if (decimals == 0) "#,##0" else "#,##0." + "0".repeat(decimals), currentSymbols())

    fun number(value: Double, decimals: Int): String = pattern(decimals).format(value)

    /** Décimales adaptées au débit : 3 sous 1 m³/s, 2 sous 10, 1 sous 1 000, 0 au-delà. */
    fun dischargeDecimals(m3s: Double): Int = when {
        abs(m3s) < 1.0 -> 3
        abs(m3s) < 10.0 -> 2
        abs(m3s) < 1000.0 -> 1
        else -> 0
    }

    fun discharge(m3s: Double): String = number(m3s, dischargeDecimals(m3s))

    fun height(m: Double): String = number(m, 2)

    fun value(quantity: Quantity, v: Double): String = when (quantity) {
        Quantity.DISCHARGE -> discharge(v)
        Quantity.HEIGHT -> height(v)
    }

    fun valueWithUnit(quantity: Quantity, v: Double?): String =
        if (v == null || v.isNaN()) MISSING else "${value(quantity, v)}$NBSP${quantity.unit.symbol}"

    /** Variation signée : « +1,2 m³/s », « −0,05 m ». */
    fun signedValueWithUnit(quantity: Quantity, delta: Double): String {
        val sign = if (delta > 0) "+" else ""
        return "$sign${value(quantity, delta)}$NBSP${quantity.unit.symbol}"
    }

    /** Pourcentage signé : « +12 % », « −3,5 % » (1 décimale sous 10 %). */
    fun signedPercent(fraction: Double): String {
        val pct = fraction * 100.0
        val decimals = if (abs(pct) < 10.0) 1 else 0
        val sign = if (pct > 0) "+" else ""
        return "$sign${number(pct, decimals)}$NBSP%"
    }

    fun percentile(p: Double): String = "P${number(p, 0)}"

    fun areaKm2(km2: Double): String = "${number(km2, if (km2 < 10) 1 else 0)}${NBSP}km²"

    private val minorWords = setOf("sur", "sous", "les", "lès", "la", "le", "de", "du", "des", "en", "et", "aux", "au", "d", "l")

    /** « CHAMPAGNE-SUR-LOUE » → « Champagne-sur-Loue ». */
    fun placeName(raw: String): String {
        if (raw.any { it.isLowerCase() }) return raw
        val sb = StringBuilder()
        var word = StringBuilder()
        var first = true
        fun flush() {
            if (word.isEmpty()) return
            val w = word.toString().lowercase(Locale.FRANCE)
            sb.append(if (!first && w in minorWords) w else w.replaceFirstChar { it.titlecase(Locale.FRANCE) })
            first = false
            word = StringBuilder()
        }
        for (c in raw) {
            if (c == ' ' || c == '-' || c == '\'' || c == '’') {
                flush(); sb.append(c)
            } else {
                word.append(c)
            }
        }
        flush()
        return sb.toString()
    }
}
