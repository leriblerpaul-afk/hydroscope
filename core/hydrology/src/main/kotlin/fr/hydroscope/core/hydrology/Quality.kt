package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.i18n.tr
import java.time.LocalDate
import kotlin.math.ceil

/** Cinq classes de qualité, couleurs normalisées (bleu, vert, jaune, orange, rouge), comme Débits Doubs-Loue. */
enum class QualityClass(val label: String, val argb: Long, val darkText: Boolean) {
    TRES_BON(tr("Très bon", "Very good"), 0xFF0070C0, false),
    BON(tr("Bon", "Good"), 0xFF00B050, false),
    MOYEN(tr("Moyen", "Moderate"), 0xFFFFE000, true),
    MEDIOCRE(tr("Médiocre", "Poor"), 0xFFFFA000, true),
    MAUVAIS(tr("Mauvais", "Bad"), 0xFFE53935, false),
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
        tr("État écologique (DCE)", "Ecological status (WFD)"), "DCE",
        tr("Arrêté du 27 juillet 2018 relatif à l'évaluation de l'état des eaux de surface, annexe 3, tableau 38 (cours d'eau, cas général).", "French order of 27 July 2018 on surface water status assessment, annex 3, table 38 (rivers, general case)."),
        tr("Classe d'une année : 90e percentile des analyses (10e pour l'oxygène et le pH minimum) ; une valeur sous le seuil de quantification compte pour la moitié de ce seuil.", "Class for one year: 90th percentile of analyses (10th for oxygen and minimum pH); a value below the quantification limit counts as half of that limit."),
    ),
    SEQ_EAU(
        "SEQ-Eau", "SEQ-Eau",
        tr("Grilles d'évaluation SEQ-Eau version 2 (ministère de l'Écologie et agences de l'eau, 21 mars 2003), classes de qualité par altération.", "SEQ-Eau assessment grids version 2 (French Ministry of Ecology and water agencies, 21 March 2003), quality classes by alteration."),
        tr("Classe d'une année : 90e percentile des analyses (10e pour l'oxygène) dès 10 analyses, sinon la valeur la plus défavorable.", "Class for one year: 90th percentile of analyses (10th for oxygen) from 10 analyses, otherwise the least favourable value."),
    ),
    BAIGNADE(
        tr("Baignade", "Bathing"), tr("Baignade", "Bathing"),
        tr("Directive 2006/7/CE, annexe I, eaux intérieures : excellente 500 E. coli et 200 entérocoques /100 ml, bonne 1 000 et 400 (95e percentile).", "Directive 2006/7/EC, annex I, inland waters: excellent 500 E. coli and 200 enterococci /100 ml, good 1,000 and 400 (95th percentile)."),
        tr("Repère seulement : le classement officiel d'un site de baignade porte sur quatre saisons de contrôles sanitaires (ARS), pas sur ces analyses de rivière.", "Guide only: the official classification of a bathing site is based on four seasons of health checks (ARS), not on these river analyses."),
    ),
    ;

    fun limits(p: QualityParam): GridLimits? = when (this) {
        DCE -> when (p) {
            QualityParam.OXYGENE -> GridLimits(listOf(8.0, 6.0, 4.0, 3.0), "mg(O2)/L", decreasing = true)
            QualityParam.SATURATION -> GridLimits(listOf(90.0, 70.0, 50.0, 30.0), "%", decreasing = true)
            QualityParam.DBO5 -> GridLimits(listOf(3.0, 6.0, 10.0, 25.0), "mg(O2)/L")
            QualityParam.CARBONE -> GridLimits(listOf(5.0, 7.0, 10.0, 15.0), "mg(C)/L", note = tr("carbone organique dissous", "dissolved organic carbon"))
            QualityParam.ORTHOPHOSPHATES -> GridLimits(listOf(0.1, 0.5, 1.0, 2.0), "mg(PO4)/L")
            QualityParam.PHOSPHORE -> GridLimits(listOf(0.05, 0.2, 0.5, 1.0), "mg(P)/L")
            QualityParam.AMMONIUM -> GridLimits(listOf(0.1, 0.5, 2.0, 5.0), "mg(NH4)/L")
            QualityParam.NITRITES -> GridLimits(listOf(0.1, 0.3, 0.5, 1.0), "mg(NO2)/L")
            QualityParam.NITRATES -> GridLimits(listOf(10.0, 50.0), "mg(NO3)/L", note = tr("au-delà de 50 mg/l, l'arrêté ne fixe pas de limite plus fine : « moins que bon »", "above 50 mg/l, the order sets no finer limit: “less than good”"))
            QualityParam.PH -> GridLimits(listOf(8.2, 9.0, 9.5, 10.0), tr("unité pH", "pH unit"), lowSide = listOf(6.5, 6.0, 5.5, 4.5))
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
            QualityParam.TEMPERATURE -> GridLimits(listOf(20.0, 21.5, 25.0, 28.0), "°C", note = tr("limites des cours d'eau de 1re catégorie piscicole", "limits for salmonid (1st category) rivers"))
            QualityParam.PH -> GridLimits(listOf(8.2, 9.0, 9.5, 10.0), tr("unité pH", "pH unit"), lowSide = listOf(6.5, 6.0, 5.5, 4.5))
            else -> null
        }
        // Trois niveaux de la directive : excellente (bleu), bonne (vert), au-delà (rouge).
        BAIGNADE -> when (p) {
            QualityParam.E_COLI -> GridLimits(listOf(500.0, 1000.0), "n/(100mL)", note = tr("excellente ≤ 500, bonne ≤ 1 000 (95e percentile)", "excellent ≤ 500, good ≤ 1,000 (95th percentile)"))
            QualityParam.ENTEROCOQUES -> GridLimits(listOf(200.0, 400.0), "n/(100mL)", note = tr("excellente ≤ 200, bonne ≤ 400 (95e percentile)", "excellent ≤ 200, good ≤ 400 (95th percentile)"))
            else -> null
        }
    }

    /** Libellé d'une classe dans cette grille (la baignade a ses propres mots). */
    fun label(c: QualityClass, p: QualityParam): String = when {
        this == BAIGNADE -> when (c) { QualityClass.TRES_BON -> tr("Excellente", "Excellent"); QualityClass.BON -> tr("Bonne", "Good"); else -> tr("Au-delà de « bonne »", "Worse than “good”") }
        this == DCE && p == QualityParam.NITRATES && c == QualityClass.MOYEN -> tr("Moins que bon", "Less than good")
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
    NITRATES("1340", tr("Nitrates", "Nitrates"), "mg/l", 1, tr("Surtout d'origine agricole (engrais) ; favorisent les algues.", "Mostly from agriculture (fertilisers); they feed algae.")),
    ORTHOPHOSPHATES("1433", tr("Orthophosphates", "Orthophosphates"), "mg/l", 2, tr("Phosphore dissous, issu des rejets domestiques et agricoles.", "Dissolved phosphorus, from domestic and farm discharges.")),
    PHOSPHORE("1350", tr("Phosphore total", "Total phosphorus"), "mg/l", 2, tr("Tout le phosphore de l'eau ; en excès, il fait proliférer les algues.", "All the phosphorus in the water; in excess, it makes algae proliferate.")),
    AMMONIUM("1335", tr("Ammonium", "Ammonium"), "mg/l", 2, tr("Signe de rejets organiques récents (assainissement, élevage).", "Sign of recent organic discharges (sewage, livestock).")),
    NITRITES("1339", tr("Nitrites", "Nitrites"), "mg/l", 2, tr("Forme intermédiaire de l'azote, toxique pour les poissons.", "Intermediate form of nitrogen, toxic to fish.")),
    NKJ("1319", tr("Azote Kjeldahl", "Kjeldahl nitrogen"), "mg/l", 1, tr("Azote organique et ammoniacal.", "Organic and ammoniacal nitrogen.")),
    OXYGENE("1311", tr("Oxygène dissous", "Dissolved oxygen"), "mg/l", 1, tr("Indispensable à la vie aquatique ; baisse quand l'eau est chaude ou polluée.", "Essential for aquatic life; drops when water is warm or polluted.")),
    SATURATION("1312", tr("Saturation en oxygène", "Oxygen saturation"), "%", 0, tr("Part de l'oxygène dissous par rapport au maximum possible à cette température.", "Dissolved oxygen as a share of the maximum possible at this temperature.")),
    DBO5("1313", "DBO5", "mg/l", 1, tr("Matière organique consommant l'oxygène (demande biochimique en 5 jours).", "Organic matter consuming oxygen (5-day biochemical oxygen demand).")),
    DCO("1314", "DCO", "mg/l", 0, tr("Demande chimique en oxygène : matières oxydables.", "Chemical oxygen demand: oxidisable matter.")),
    CARBONE("1841", tr("Carbone organique", "Organic carbon"), "mg/l", 1, tr("Matière organique dissoute.", "Dissolved organic matter.")),
    CHLOROPHYLLE("1439", tr("Chlorophylle a", "Chlorophyll a"), "µg/l", 1, tr("Algues en suspension dans l'eau.", "Algae suspended in the water.")),
    PH("1302", "pH", "", 1, tr("Acidité de l'eau (7 = neutre).", "Acidity of the water (7 = neutral).")),
    CONDUCTIVITE("1303", tr("Conductivité", "Conductivity"), "µS/cm", 0, tr("Quantité de sels dissous ; dépend beaucoup de la géologie.", "Amount of dissolved salts; depends a lot on geology.")),
    MES("1305", tr("Matières en suspension", "Suspended solids"), "mg/l", 1, tr("Particules transportées (terre, limons) ; augmentent après les pluies.", "Transported particles (soil, silt); increase after rain.")),
    TEMPERATURE("1301", tr("Température de l'eau", "Water temperature"), "°C", 1, tr("Mesurée au moment du prélèvement.", "Measured at sampling time.")),
    E_COLI("1449", "Escherichia coli", "n/100 ml", 0, tr("Bactérie d'origine fécale (rejets, élevage) : indicateur sanitaire pour la baignade.", "Faecal bacterium (discharges, livestock): health indicator for bathing.")),
    ENTEROCOQUES("6455", tr("Entérocoques", "Enterococci"), "n/100 ml", 0, tr("Bactéries d'origine fécale : indicateur sanitaire pour la baignade.", "Faecal bacteria: health indicator for bathing.")),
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
    I2M2("7613", "I2M2", tr("Indice invertébrés multimétrique", "Multimetric invertebrate index"), tr("Macroinvertébrés", "Macroinvertebrates"), 3),
    IBGN("5910", "IBG", tr("Indice biologique global (équivalent IBGN, sur 20)", "Global biological index (IBGN equivalent, out of 20)"), tr("Macroinvertébrés", "Macroinvertebrates"), 0),
    IBD("5856", "IBD", tr("Indice biologique diatomées (sur 20)", "Biological diatom index (out of 20)"), tr("Diatomées", "Diatoms"), 1),
    IBMR("2928", "IBMR", tr("Indice biologique macrophytique en rivière", "Macrophyte biological index for rivers"), tr("Plantes aquatiques", "Aquatic plants"), 1),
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
            BioGrid(tr("grand ou moyen cours d'eau", "large or medium river"), listOf(14.0, 12.0, 9.0, 5.0)),
            BioGrid(tr("petit ou très petit cours d'eau", "small or very small river"), listOf(16.0, 14.0, 10.0, 6.0)),
        )
        IBD -> listOf(BioGrid(null, listOf(17.0, 14.5, 10.5, 6.0)))
        // « 20 à 14,1 / 14 à 12,1 / 12 à 10,1 / 10 à 8,1 / 8 à 0 » : la limite appartient à la classe inférieure.
        IBMR -> listOf(BioGrid(null, listOf(14.0, 12.0, 10.0, 8.0), strict = true))
    }

    /** D'où viennent les limites (affiché sous les classes). */
    val gridSource: String get() = when (this) {
        I2M2 -> tr("Arrêté du 27 juillet 2018 (tableau 16, cas le plus courant ; les limites varient selon le type de cours d'eau).", "French order of 27 July 2018 (table 16, most common case; limits vary with river type).")
        else -> tr("Grille indicative en note sur 20 (DRIEAT Île-de-France, d'après l'arrêté du 25 janvier 2010). ", "Indicative grid scored out of 20 (DRIEAT Île-de-France, based on the order of 25 January 2010). ") +
            tr("L'évaluation officielle actuelle de l'état écologique utilise des grilles propres à chaque type de cours d'eau.", "The current official ecological status assessment uses grids specific to each river type.")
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
        val IPR_LIMITS = GridLimits(listOf(5.0, 16.0, 25.0, 36.0), "", note = tr("au-dessus de 500 m d'altitude, la limite bon/moyen est 14,5", "above 500 m altitude, the good/moderate limit is 14.5"))
    }
}
