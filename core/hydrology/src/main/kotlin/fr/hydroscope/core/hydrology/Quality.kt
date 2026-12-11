package fr.hydroscope.core.hydrology

import java.time.LocalDate

/**
 * Repère réglementaire pour un paramètre : limite entre les classes « bon » et « moyen » de
 * l'arrêté du 25 janvier 2010 (évaluation de l'état écologique des eaux de surface). Valeurs
 * relues sur la fiche « physico-chimie » de la DRIEAT Île-de-France (11/12/2026).
 *
 * Ce n'est PAS un état officiel : l'état d'une masse d'eau est évalué par les agences de l'eau sur
 * plusieurs prélèvements. Une analyse isolée ne fait que se situer par rapport à ce repère.
 */
data class QualityLimit(
    /** Bon si la valeur est au plus [max] (nitrates, phosphore…) ; null si sans borne haute. */
    val max: Double? = null,
    /** Bon si la valeur est au moins [min] (oxygène) ; null si sans borne basse. */
    val min: Double? = null,
) {
    fun isWithin(v: Double): Boolean = (max == null || v <= max) && (min == null || v >= min)
}

/**
 * Paramètres physico-chimiques suivis par HydroScope (codes Sandre, constatés dans Hub'Eau Qualité des
 * cours d'eau le 11/12/2026 avec leurs libellés et unités). [unit] : unité affichée, l'unité publiée
 * avec chaque analyse fait foi.
 */
enum class QualityParam(
    val code: String,
    val label: String,
    val unit: String,
    val decimals: Int,
    val limit: QualityLimit?,
    /** Unité publiée (constatée le 11/12/2026) dans laquelle le repère s'exprime ; autre unité = pas de repère. */
    val limitUnit: String?,
    val help: String,
) {
    NITRATES("1340", "Nitrates", "mg/l", 1, QualityLimit(max = 50.0), "mg(NO3)/L", "Surtout d'origine agricole (engrais) ; favorisent les algues."),
    ORTHOPHOSPHATES("1433", "Orthophosphates", "mg/l", 2, QualityLimit(max = 0.5), "mg(PO4)/L", "Phosphore dissous, issu des rejets domestiques et agricoles."),
    PHOSPHORE("1350", "Phosphore total", "mg/l", 2, QualityLimit(max = 0.2), "mg(P)/L", "Tout le phosphore de l'eau ; en excès, il fait proliférer les algues."),
    AMMONIUM("1335", "Ammonium", "mg/l", 2, QualityLimit(max = 0.5), "mg(NH4)/L", "Signe de rejets organiques récents (assainissement, élevage)."),
    NITRITES("1339", "Nitrites", "mg/l", 2, QualityLimit(max = 0.3), "mg(NO2)/L", "Forme intermédiaire de l'azote, toxique pour les poissons."),
    OXYGENE("1311", "Oxygène dissous", "mg/l", 1, QualityLimit(min = 6.0), "mg(O2)/L", "Indispensable à la vie aquatique ; baisse quand l'eau est chaude ou polluée."),
    SATURATION("1312", "Saturation en oxygène", "%", 0, QualityLimit(min = 70.0), "%", "Part de l'oxygène dissous par rapport au maximum possible à cette température."),
    DBO5("1313", "DBO5", "mg/l", 1, QualityLimit(max = 6.0), "mg(O2)/L", "Matière organique consommant l'oxygène (demande biochimique en 5 jours)."),
    CARBONE("1841", "Carbone organique", "mg/l", 1, null, null, "Matière organique."),
    PH("1302", "pH", "", 1, QualityLimit(min = 6.0, max = 9.0), "unité pH", "Acidité de l'eau (7 = neutre)."),
    CONDUCTIVITE("1303", "Conductivité", "µS/cm", 0, null, null, "Quantité de sels dissous ; dépend beaucoup de la géologie."),
    MES("1305", "Matières en suspension", "mg/l", 1, null, null, "Particules transportées (terre, limons) ; augmentent après les pluies."),
    TEMPERATURE("1301", "Température de l'eau", "°C", 1, null, null, "Mesurée au moment du prélèvement."),
    ;

    companion object {
        private val byCode = entries.associateBy { it.code }
        fun fromCode(code: String?): QualityParam? = code?.trim()?.let { byCode[it] }
        val codes: String get() = entries.joinToString(",") { it.code }
    }
}

/**
 * Résultat d'analyse publié. Si [belowLq], la valeur publiée est le seuil de quantification du
 * laboratoire : la concentration réelle est inférieure (affichée « < valeur »), jamais remplacée par 0.
 */
data class QualityResult(
    val param: QualityParam,
    val day: LocalDate,
    val value: Double,
    val unit: String?,
    val belowLq: Boolean,
    /** Libellé de qualification du producteur (« Correcte », « Incorrecte », « Incertaine »…). */
    val qualification: String?,
) {
    /** Le producteur a qualifié la valeur d'incorrecte : exclue des graphiques et des repères. */
    val incorrect: Boolean get() = qualification?.trim()?.equals("Incorrecte", ignoreCase = true) == true

    /** L'unité publiée est celle dans laquelle s'exprime le repère. */
    val unitMatchesLimit: Boolean get() = sameUnit(unit, param.limitUnit)

    /** Position par rapport au repère : null si pas de repère ou valeur sous le seuil de quantification au-dessus du repère bas. */
    val withinLimit: Boolean? get() {
        val l = param.limit ?: return null
        if (!unitMatchesLimit) return null
        // « < LQ » : on sait seulement que la valeur est inférieure ; conclusif pour une borne haute seulement.
        if (belowLq) return if (l.min == null && l.max != null && value <= l.max) true else null
        return l.isWithin(value)
    }
}

/** Unités comparées sans tenir compte de la casse ni des espaces ; unité absente = celle du catalogue. */
internal fun sameUnit(published: String?, expected: String?): Boolean {
    if (expected == null) return false
    if (published.isNullOrBlank()) return true
    fun n(u: String) = u.replace(" ", "").lowercase()
    return n(published) == n(expected)
}

object QualityStats {
    /** Codes de remarque Sandre constatés le 11/12/2026 : 10 = « Résultat < au seuil de quantification ». */
    fun isBelowLq(codeRemarque: String?, mnemo: String?): Boolean =
        codeRemarque?.trim() == "10" || mnemo?.contains("< au seuil de quantification", ignoreCase = true) == true

    /** Dernier résultat utilisable de chaque paramètre, dans l'ordre du catalogue. */
    fun latest(results: List<QualityResult>): List<QualityResult> =
        results.filter { !it.incorrect }.groupBy { it.param }.mapNotNull { (_, l) -> l.maxByOrNull { it.day } }.sortedBy { it.param.ordinal }

    /** Série chronologique d'un paramètre (valeurs incorrectes exclues ; un résultat par jour, le premier publié). */
    fun series(results: List<QualityResult>, p: QualityParam): List<QualityResult> =
        results.filter { it.param == p && !it.incorrect }.sortedBy { it.day }.distinctBy { it.day }

    /** Date du prélèvement le plus récent. */
    fun lastSample(results: List<QualityResult>): LocalDate? = results.maxOfOrNull { it.day }

    /** Nombre d'analyses hors du repère, sur le nombre d'analyses qu'on peut situer (null sans repère). */
    fun outsideLimit(series: List<QualityResult>): Pair<Int, Int>? {
        if (series.isEmpty() || series.first().param.limit == null) return null
        val judged = series.mapNotNull { it.withinLimit }
        return judged.count { !it } to judged.size
    }
}
