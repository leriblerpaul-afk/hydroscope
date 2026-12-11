package fr.hydroscope.core.hydrology

import java.time.LocalDate
import kotlin.math.ceil

/** Cinq classes de qualité, couleurs normalisées (bleu, vert, jaune, orange, rouge), comme Débits Doubs-Loue. */
enum class QualityClass(val label: String, val argb: Long, val darkText: Boolean) {
    TRES_BON("Très bon", 0xFF0070C0, false),
    BON("Bon", 0xFF00B050, false),
    MOYEN("Moyen", 0xFFFFE000, true),
    MEDIOCRE("Médiocre", 0xFFFFA000, true),
    MAUVAIS("Mauvais", 0xFFE53935, false),
    ;

    companion object {
        fun worst(list: Iterable<QualityClass?>): QualityClass? = list.filterNotNull().maxByOrNull { it.ordinal }
    }
}

/**
 * Limites de classes d'un paramètre dans une grille : [limits] = limites entre classes successives
 * (de « très bon » vers « mauvais »), 1 à 4 valeurs. [decreasing] : la qualité baisse quand la valeur
 * baisse (oxygène). [lowSide] : second jeu côté bas (pH minimum). [unit] : unité publiée attendue
 * (constatée dans Hub'Eau) ; une analyse dans une autre unité n'est pas classée.
 * Une valeur égale à une limite est rangée dans la classe la moins bonne (bornes « exclues en haut »).
 */
data class GridLimits(
    val limits: List<Double>,
    val unit: String,
    val decreasing: Boolean = false,
    val lowSide: List<Double>? = null,
    /** Remarque affichée (ex. « 1re catégorie piscicole », « au-delà de 50 : pas de limite fixée »). */
    val note: String? = null,
) {
    fun classOf(v: Double): QualityClass {
        val hi = if (decreasing) down(limits, v) else up(limits, v)
        val lo = lowSide?.let { down(it, v) }
        return QualityClass.worst(listOf(hi, lo))!!
    }

    private fun up(s: List<Double>, v: Double): QualityClass {
        val i = s.indexOfFirst { v < it }
        return QualityClass.entries[if (i < 0) s.size else i]
    }

    private fun down(s: List<Double>, v: Double): QualityClass {
        val i = s.indexOfFirst { v >= it }
        return QualityClass.entries[if (i < 0) s.size else i]
    }
}

/**
 * Grilles de comparaison. Sources relues le 11/12/2026 :
 * - DCE : arrêté du 27 juillet 2018 (état écologique), annexe 3, tableau 38 (cours d'eau, cas général) ;
 * - SEQ-Eau v2 : « Grilles d'évaluation SEQ-Eau version 2 », MEDD et agences de l'eau, 21 mars 2003,
 *   classes de qualité par altération (grille reprise de Débits Doubs-Loue, valeurs vérifiées une à une) ;
 * - Baignade : directive 2006/7/CE, annexe I, eaux intérieures (via baignades.sante.gouv.fr).
 */
enum class QualityGrid(val label: String, val short: String, val source: String, val rule: String) {
    DCE(
        "État écologique (DCE)", "DCE",
        "Arrêté du 27 juillet 2018 relatif à l'évaluation de l'état des eaux de surface, annexe 3, tableau 38 (cours d'eau, cas général).",
        "Classe d'une année : 90e percentile des analyses (10e pour l'oxygène et le pH minimum) ; une valeur sous le seuil de quantification compte pour la moitié de ce seuil.",
    ),
    SEQ_EAU(
        "SEQ-Eau", "SEQ-Eau",
        "Grilles d'évaluation SEQ-Eau version 2 (ministère de l'Écologie et agences de l'eau, 21 mars 2003), classes de qualité par altération.",
        "Classe d'une année : 90e percentile des analyses (10e pour l'oxygène) dès 10 analyses, sinon la valeur la plus défavorable.",
    ),
    BAIGNADE(
        "Baignade", "Baignade",
        "Directive 2006/7/CE, annexe I, eaux intérieures : excellente 500 E. coli et 200 entérocoques /100 ml, bonne 1 000 et 400 (95e percentile).",
        "Repère seulement : le classement officiel d'un site de baignade porte sur quatre saisons de contrôles sanitaires (ARS), pas sur ces analyses de rivière.",
    ),
    ;

    fun limits(p: QualityParam): GridLimits? = when (this) {
        DCE -> when (p) {
            QualityParam.OXYGENE -> GridLimits(listOf(8.0, 6.0, 4.0, 3.0), "mg(O2)/L", decreasing = true)
            QualityParam.SATURATION -> GridLimits(listOf(90.0, 70.0, 50.0, 30.0), "%", decreasing = true)
            QualityParam.DBO5 -> GridLimits(listOf(3.0, 6.0, 10.0, 25.0), "mg(O2)/L")
            QualityParam.CARBONE -> GridLimits(listOf(5.0, 7.0, 10.0, 15.0), "mg(C)/L", note = "carbone organique dissous")
            QualityParam.ORTHOPHOSPHATES -> GridLimits(listOf(0.1, 0.5, 1.0, 2.0), "mg(PO4)/L")
            QualityParam.PHOSPHORE -> GridLimits(listOf(0.05, 0.2, 0.5, 1.0), "mg(P)/L")
            QualityParam.AMMONIUM -> GridLimits(listOf(0.1, 0.5, 2.0, 5.0), "mg(NH4)/L")
            QualityParam.NITRITES -> GridLimits(listOf(0.1, 0.3, 0.5, 1.0), "mg(NO2)/L")
            QualityParam.NITRATES -> GridLimits(listOf(10.0, 50.0), "mg(NO3)/L", note = "au-delà de 50 mg/l, l'arrêté ne fixe pas de limite plus fine : « moins que bon »")
            QualityParam.PH -> GridLimits(listOf(8.2, 9.0, 9.5, 10.0), "unité pH", lowSide = listOf(6.5, 6.0, 5.5, 4.5))
            else -> null
        }
        SEQ_EAU -> when (p) {
            QualityParam.OXYGENE -> GridLimits(listOf(8.0, 6.0, 4.0, 3.0), "mg(O2)/L", decreasing = true)
            QualityParam.SATURATION -> GridLimits(listOf(90.0, 70.0, 50.0, 30.0), "%", decreasing = true)
            QualityParam.DBO5 -> GridLimits(listOf(3.0, 6.0, 10.0, 25.0), "mg(O2)/L")
            QualityParam.DCO -> GridLimits(listOf(20.0, 30.0, 40.0, 80.0), "mg(O2)/L")
            QualityParam.CARBONE -> GridLimits(listOf(5.0, 7.0, 10.0, 15.0), "mg(C)/L")
            QualityParam.AMMONIUM -> GridLimits(listOf(0.1, 0.5, 2.0, 5.0), "mg(NH4)/L")
            QualityParam.NKJ -> GridLimits(listOf(1.0, 2.0, 4.0, 10.0), "mg(N)/L")
            QualityParam.NITRITES -> GridLimits(listOf(0.03, 0.3, 0.5, 1.0), "mg(NO2)/L")
            QualityParam.NITRATES -> GridLimits(listOf(2.0, 10.0, 25.0, 50.0), "mg(NO3)/L")
            QualityParam.ORTHOPHOSPHATES -> GridLimits(listOf(0.1, 0.5, 1.0, 2.0), "mg(PO4)/L")
            QualityParam.PHOSPHORE -> GridLimits(listOf(0.05, 0.2, 0.5, 1.0), "mg(P)/L")
            QualityParam.CHLOROPHYLLE -> GridLimits(listOf(10.0, 60.0, 120.0, 240.0), "µg/L")
            QualityParam.TEMPERATURE -> GridLimits(listOf(20.0, 21.5, 25.0, 28.0), "°C", note = "limites des cours d'eau de 1re catégorie piscicole")
            QualityParam.PH -> GridLimits(listOf(8.2, 9.0, 9.5, 10.0), "unité pH", lowSide = listOf(6.5, 6.0, 5.5, 4.5))
            else -> null
        }
        // Trois niveaux de la directive : excellente (bleu), bonne (vert), au-delà (rouge).
        BAIGNADE -> when (p) {
            QualityParam.E_COLI -> GridLimits(listOf(500.0, 1000.0), "n/(100mL)", note = "excellente ≤ 500, bonne ≤ 1 000 (95e percentile)")
            QualityParam.ENTEROCOQUES -> GridLimits(listOf(200.0, 400.0), "n/(100mL)", note = "excellente ≤ 200, bonne ≤ 400 (95e percentile)")
            else -> null
        }
    }

    /** Libellé d'une classe dans cette grille (la baignade a ses propres mots). */
    fun label(c: QualityClass, p: QualityParam): String = when {
        this == BAIGNADE -> when (c) { QualityClass.TRES_BON -> "Excellente"; QualityClass.BON -> "Bonne"; else -> "Au-delà de « bonne »" }
        this == DCE && p == QualityParam.NITRATES && c == QualityClass.MOYEN -> "Moins que bon"
        else -> c.label
    }

    /** Couleur affichée : en baignade, ce qui dépasse « bonne » est en rouge. */
    fun displayClass(c: QualityClass): QualityClass =
        if (this == BAIGNADE && c.ordinal >= QualityClass.MOYEN.ordinal) QualityClass.MAUVAIS else c
}

/**
 * Paramètres physico-chimiques et bactériologiques suivis (codes Sandre constatés dans Hub'Eau Qualité
 * des cours d'eau le 11/12/2026 avec leurs libellés et unités). [unit] : unité affichée à défaut de
 * celle publiée avec l'analyse, qui fait foi.
 */
enum class QualityParam(val code: String, val label: String, val unit: String, val decimals: Int, val help: String) {
    NITRATES("1340", "Nitrates", "mg/l", 1, "Surtout d'origine agricole (engrais) ; favorisent les algues."),
    ORTHOPHOSPHATES("1433", "Orthophosphates", "mg/l", 2, "Phosphore dissous, issu des rejets domestiques et agricoles."),
    PHOSPHORE("1350", "Phosphore total", "mg/l", 2, "Tout le phosphore de l'eau ; en excès, il fait proliférer les algues."),
    AMMONIUM("1335", "Ammonium", "mg/l", 2, "Signe de rejets organiques récents (assainissement, élevage)."),
    NITRITES("1339", "Nitrites", "mg/l", 2, "Forme intermédiaire de l'azote, toxique pour les poissons."),
    NKJ("1319", "Azote Kjeldahl", "mg/l", 1, "Azote organique et ammoniacal."),
    OXYGENE("1311", "Oxygène dissous", "mg/l", 1, "Indispensable à la vie aquatique ; baisse quand l'eau est chaude ou polluée."),
    SATURATION("1312", "Saturation en oxygène", "%", 0, "Part de l'oxygène dissous par rapport au maximum possible à cette température."),
    DBO5("1313", "DBO5", "mg/l", 1, "Matière organique consommant l'oxygène (demande biochimique en 5 jours)."),
    DCO("1314", "DCO", "mg/l", 0, "Demande chimique en oxygène : matières oxydables."),
    CARBONE("1841", "Carbone organique", "mg/l", 1, "Matière organique dissoute."),
    CHLOROPHYLLE("1439", "Chlorophylle a", "µg/l", 1, "Algues en suspension dans l'eau."),
    PH("1302", "pH", "", 1, "Acidité de l'eau (7 = neutre)."),
    CONDUCTIVITE("1303", "Conductivité", "µS/cm", 0, "Quantité de sels dissous ; dépend beaucoup de la géologie."),
    MES("1305", "Matières en suspension", "mg/l", 1, "Particules transportées (terre, limons) ; augmentent après les pluies."),
    TEMPERATURE("1301", "Température de l'eau", "°C", 1, "Mesurée au moment du prélèvement."),
    E_COLI("1449", "Escherichia coli", "n/100 ml", 0, "Bactérie d'origine fécale (rejets, élevage) : indicateur sanitaire pour la baignade."),
    ENTEROCOQUES("6455", "Entérocoques", "n/100 ml", 0, "Bactéries d'origine fécale : indicateur sanitaire pour la baignade."),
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
    /** Le producteur a qualifié la valeur d'incorrecte : exclue des graphiques et des classes. */
    val incorrect: Boolean get() = qualification?.trim()?.equals("Incorrecte", ignoreCase = true) == true

    /** Classe de cette analyse dans la grille (null : pas de limite, autre unité, ou « < seuil » non concluant). */
    fun classIn(grid: QualityGrid): QualityClass? {
        val l = grid.limits(param) ?: return null
        if (!sameUnit(unit, l.unit)) return null
        // « < seuil » : la valeur réelle est plus basse ; on ne conclut que pour une grandeur croissante.
        if (belowLq && (l.decreasing || l.lowSide != null)) return null
        return l.classOf(value)
    }
}

/** Unités comparées sans tenir compte de la casse ni des espaces ; unité absente = celle de la grille. */
internal fun sameUnit(published: String?, expected: String?): Boolean {
    if (expected == null) return false
    if (published.isNullOrBlank()) return true
    fun n(u: String) = u.replace(" ", "").lowercase()
    return n(published) == n(expected)
}

/** Classe d'une année pour un paramètre, avec la valeur retenue et le nombre d'analyses. */
data class QualityYear(val year: Int, val count: Int, val retained: Double?, val cls: QualityClass)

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

    /** Percentile par rang (rang supérieur), [sorted] trié par ordre croissant. */
    fun percentile(sorted: List<Double>, q: Double): Double {
        val rank = ceil(q / 100.0 * sorted.size).toInt().coerceIn(1, sorted.size)
        return sorted[rank - 1]
    }

    /**
     * Classe d'une année selon la règle de la grille (voir [QualityGrid.rule]). Analyses dans une autre
     * unité que celle de la grille ignorées ; null si aucune analyse classable.
     */
    fun yearClass(grid: QualityGrid, p: QualityParam, yearResults: List<QualityResult>): QualityYear? {
        val l = grid.limits(p) ?: return null
        val rs = yearResults.filter { it.param == p && !it.incorrect && sameUnit(it.unit, l.unit) }
        if (rs.isEmpty()) return null
        val year = rs.first().day.year
        val values = rs.map { if (it.belowLq && grid == QualityGrid.DCE) it.value / 2 else it.value }.sorted()
        val few = grid != QualityGrid.DCE && values.size < 10
        val hi = if (few) values.last() else percentile(values, if (grid == QualityGrid.BAIGNADE) 95.0 else 90.0)
        val lo = if (few) values.first() else percentile(values, 10.0)
        return when {
            l.lowSide != null -> QualityYear(year, rs.size, null, QualityClass.worst(listOf(l.classOf(hi), l.classOf(lo)))!!)
            l.decreasing -> QualityYear(year, rs.size, lo, l.classOf(lo))
            else -> QualityYear(year, rs.size, hi, l.classOf(hi))
        }
    }

    /** Classes des [years] dernières années ayant des analyses (plus récente en dernier). */
    fun years(grid: QualityGrid, p: QualityParam, results: List<QualityResult>, years: Int = 6): List<QualityYear> =
        results.filter { it.param == p }.groupBy { it.day.year }.entries.sortedBy { it.key }.takeLast(years)
            .mapNotNull { (_, l) -> yearClass(grid, p, l) }
}

// ---------------------------------------------------------------------------------------------
// Hydrobiologie et poissons
// ---------------------------------------------------------------------------------------------

/**
 * Indices biologiques publiés par Hub'Eau Hydrobiologie (codes constatés le 11/12/2026).
 * Seules les limites de l'I2M2 ont été relues dans l'arrêté du 27 juillet 2018 (tableau 16, cas le
 * plus courant ; la limite exacte dépend du type de cours d'eau) : les autres indices sont affichés
 * sans classe.
 */
enum class BioIndex(val code: String, val short: String, val label: String, val group: String, val decimals: Int) {
    I2M2("7613", "I2M2", "Indice invertébrés multimétrique", "Macroinvertébrés", 3),
    IBGN("5910", "IBG", "Indice biologique global (équivalent IBGN, sur 20)", "Macroinvertébrés", 0),
    IBD("5856", "IBD", "Indice biologique diatomées (sur 20)", "Diatomées", 1),
    IBMR("2928", "IBMR", "Indice biologique macrophytique en rivière", "Plantes aquatiques", 1),
    ;

    /**
     * Grilles de classes de qualité (note décroissante : plus la note est haute, meilleur est l'état).
     * I2M2 : arrêté du 27 juillet 2018, tableau 16, cas le plus courant.
     * IBG (équivalent IBGN), IBD, IBMR : grille indicative en note sur 20 publiée par la DRIEAT
     * Île-de-France (fiche « biologie »), d'après l'arrêté du 25 janvier 2010 ; l'IBG y dépend de
     * la taille du cours d'eau, d'où deux grilles. Vérifié le 11/12/2026.
     */
    val grids: List<BioGrid> get() = when (this) {
        I2M2 -> listOf(BioGrid(null, listOf(0.665, 0.443, 0.295, 0.148)))
        IBGN -> listOf(
            BioGrid("grand ou moyen cours d'eau", listOf(14.0, 12.0, 9.0, 5.0)),
            BioGrid("petit ou très petit cours d'eau", listOf(16.0, 14.0, 10.0, 6.0)),
        )
        IBD -> listOf(BioGrid(null, listOf(17.0, 14.5, 10.5, 6.0)))
        // « 20 à 14,1 / 14 à 12,1 / 12 à 10,1 / 10 à 8,1 / 8 à 0 » : la limite appartient à la classe inférieure.
        IBMR -> listOf(BioGrid(null, listOf(14.0, 12.0, 10.0, 8.0), strict = true))
    }

    /** D'où viennent les limites (affiché sous les classes). */
    val gridSource: String get() = when (this) {
        I2M2 -> "Arrêté du 27 juillet 2018 (tableau 16, cas le plus courant ; les limites varient selon le type de cours d'eau)."
        else -> "Grille indicative en note sur 20 (DRIEAT Île-de-France, d'après l'arrêté du 25 janvier 2010). " +
            "L'évaluation officielle actuelle de l'état écologique utilise des grilles propres à chaque type de cours d'eau."
    }

    /** Classe selon chaque grille. */
    fun classes(v: Double): List<Pair<BioGrid, QualityClass>> = grids.map { it to it.classOf(v) }

    /** Classe unique, ou null quand les grilles (IBG selon la taille du cours d'eau) ne concordent pas. */
    fun classOf(v: Double): QualityClass? = classes(v).map { it.second }.distinct().singleOrNull()

    companion object {
        private val byCode = entries.associateBy { it.code }
        fun fromCode(c: String?): BioIndex? = c?.trim()?.let { byCode[it] }
        val codes: String get() = entries.joinToString(",") { it.code }
    }
}

/** Limites inférieures des classes très bon, bon, moyen, médiocre (note décroissante). */
data class BioGrid(val name: String?, val limits: List<Double>, val strict: Boolean = false) {
    fun classOf(v: Double): QualityClass {
        val i = limits.indexOfFirst { if (strict) v > it else v >= it }
        return QualityClass.entries[if (i < 0) limits.size else i]
    }
}

data class BioResult(val index: BioIndex, val day: LocalDate, val value: Double)

/** Pêche électrique : note IPR et classe fournies par le service (OFB). */
data class FishResult(val operation: String, val day: LocalDate, val ipr: Double?, val cls: QualityClass?, val protocol: String?) {
    companion object {
        /** Codes de classe IPR publiés (1 très bon … 5 mauvais), parfois « 5.0 ». */
        fun classOf(code: String?): QualityClass? = code?.trim()?.toDoubleOrNull()?.toInt()?.let { QualityClass.entries.getOrNull(it - 1) }

        /**
         * Limites de l'IPR (plus la note est basse, meilleur est l'état) : arrêté du 27 juillet 2018,
         * tableau 34, cas général (16 devient 14,5 au-dessus de 500 m d'altitude). Servent aux bandes
         * du graphique ; la classe affichée reste celle publiée par l'OFB.
         */
        val IPR_LIMITS = GridLimits(listOf(5.0, 16.0, 25.0, 36.0), "", note = "au-dessus de 500 m d'altitude, la limite bon/moyen est 14,5")
    }
}
