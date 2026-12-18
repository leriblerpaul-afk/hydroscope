package fr.hydroscope.core.model

import fr.hydroscope.core.model.i18n.tr
/**
 * Fournisseur de données. L'identifiant est stable : il est stocké en base et ne doit
 * jamais être renommé. Ajouter un fournisseur (y compris international) = ajouter une entrée.
 */
enum class DataProvider(val id: String, val label: String) {
    HUBEAU_HYDROMETRIE("hubeau-hydrometrie", "Hub'Eau Hydrométrie"),
    VIGICRUES("vigicrues", "Vigicrues"),
    ;

    companion object {
        fun fromId(id: String): DataProvider? = entries.firstOrNull { it.id == id }
    }
}

/** Fiche descriptive d'une source, affichée dans « Sources et licences ». */
data class DataSourceInfo(
    val name: String,
    val producer: String,
    val url: String,
    val documentationUrl: String,
    val license: String,
    val attribution: String,
)

/**
 * Sources réellement interrogées par l'application. Licences vérifiées : conditions générales de
 * Hub'Eau (licence ouverte Etalab, réutilisation commerciale autorisée en citant l'auteur, consultées
 * le 16/12/2026) ; pages de Vigicrues, VigiEau et IGN (voir docs/DATA_SOURCES.md).
 */
object DataSources {
    private val HUBEAU_LICENSE: String get() = tr("Licence Ouverte Etalab (conditions générales de Hub'Eau) : réutilisation libre, y compris commerciale, en citant la source.", "Etalab Open Licence (Hub'Eau general terms): free reuse, including commercial, with the source credited.")

    private fun hubeau(name: String, producer: String, page: String) = DataSourceInfo(
        name = name,
        producer = producer,
        url = "https://hubeau.eaufrance.fr/",
        documentationUrl = "https://hubeau.eaufrance.fr/page/$page",
        license = HUBEAU_LICENSE,
        attribution = tr("Source : Hub'Eau (eaufrance), {0}", "Source: Hub'Eau (eaufrance), {0}", name),
    )

    val HUBEAU_HYDROMETRIE = hubeau(
        tr("Hydrométrie", "Hydrometry"),
        tr("Hub'Eau (OFB, BRGM), données de la PHyC et de l'HydroPortail", "Hub'Eau (OFB, BRGM), data from PHyC and HydroPortail"),
        "api-hydrometrie",
    ).copy(attribution = tr("Données Hub'Eau Hydrométrie (eaufrance)", "Hub'Eau Hydrometry data (eaufrance)"))
    val HUBEAU_PIEZOMETRIE = hubeau(tr("Piézométrie (nappes)", "Piezometry (groundwater)"), tr("Hub'Eau, données ADES (BRGM et producteurs associés)", "Hub'Eau, ADES data (BRGM and associated producers)"), "api-piezometrie")
    val HUBEAU_TEMPERATURE = hubeau(tr("Température des cours d'eau", "River temperature"), tr("Hub'Eau (OFB) et producteurs des chroniques", "Hub'Eau (OFB) and the series producers"), "api-temperature-continu")
    val HUBEAU_ECOULEMENT = hubeau(tr("Écoulement des cours d'eau (ONDE)", "River flow observations (ONDE)"), tr("Hub'Eau, observations ONDE de l'OFB", "Hub'Eau, OFB ONDE observations"), "api-ecoulement")
    val HUBEAU_QUALITE = hubeau(tr("Qualité des cours d'eau", "River water quality"), tr("Hub'Eau, base Naïades (OFB et agences de l'eau)", "Hub'Eau, Naïades database (OFB and water agencies)"), "api-qualite-cours-deau")
    val HUBEAU_HYDROBIOLOGIE = hubeau(tr("Hydrobiologie", "Hydrobiology"), tr("Hub'Eau, base Naïades (OFB et agences de l'eau)", "Hub'Eau, Naïades database (OFB and water agencies)"), "api-hydrobiologie")
    val HUBEAU_POISSONS = hubeau(tr("Poissons (état piscicole)", "Fish (fish populations)"), tr("Hub'Eau, pêches scientifiques de l'OFB", "Hub'Eau, OFB scientific fishing surveys"), "api-poisson")

    val VIGICRUES = DataSourceInfo(
        name = "Vigicrues",
        producer = tr("Réseau Vigicrues (SCHAPI, services de prévision des crues)", "Vigicrues network (SCHAPI, flood forecasting services)"),
        url = "https://www.vigicrues.gouv.fr/",
        documentationUrl = "https://www.vigicrues.gouv.fr/services/v1.1",
        license = tr("Licence Ouverte Etalab 2.0 (mention du site Vigicrues)", "Etalab Open Licence 2.0 (credit the Vigicrues site)"),
        attribution = tr("Source : Vigicrues", "Source: Vigicrues"),
    )
    val VIGIEAU = DataSourceInfo(
        name = tr("VigiEau (restrictions d'eau)", "VigiEau (water restrictions)"),
        producer = tr("Ministère de la Transition écologique, arrêtés préfectoraux sécheresse", "French Ministry of Ecological Transition, prefectoral drought orders"),
        url = "https://vigieau.gouv.fr/",
        documentationUrl = "https://github.com/MTES-MCT/vigieau-api",
        license = tr("Licence Ouverte 2.0. Seul l'arrêté préfectoral fait foi.", "Open Licence 2.0. Only the prefectoral order is legally binding."),
        attribution = tr("Source : VigiEau", "Source: VigiEau"),
    )
    val IGN = DataSourceInfo(
        name = tr("Fonds de carte IGN", "IGN base maps"),
        producer = tr("IGN, Géoplateforme (Plan IGN, photographies aériennes)", "IGN, Géoplateforme (Plan IGN, aerial photographs)"),
        url = "https://www.ign.fr/",
        documentationUrl = "https://geoservices.ign.fr/",
        license = tr("Licence Ouverte Etalab 2.0", "Etalab Open Licence 2.0"),
        attribution = "© IGN",
    )

    val all = listOf(
        HUBEAU_HYDROMETRIE, VIGICRUES, HUBEAU_PIEZOMETRIE, HUBEAU_TEMPERATURE, HUBEAU_ECOULEMENT,
        HUBEAU_QUALITE, HUBEAU_HYDROBIOLOGIE, HUBEAU_POISSONS, VIGIEAU, IGN,
    )
}
