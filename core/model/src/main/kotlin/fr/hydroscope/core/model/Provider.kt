package fr.hydroscope.core.model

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
    private const val HUBEAU_LICENSE =
        "Licence Ouverte Etalab (conditions générales de Hub'Eau) : réutilisation libre, y compris commerciale, en citant la source."

    private fun hubeau(name: String, producer: String, page: String) = DataSourceInfo(
        name = name,
        producer = producer,
        url = "https://hubeau.eaufrance.fr/",
        documentationUrl = "https://hubeau.eaufrance.fr/page/$page",
        license = HUBEAU_LICENSE,
        attribution = "Source : Hub'Eau (eaufrance), $name",
    )

    val HUBEAU_HYDROMETRIE = hubeau(
        "Hydrométrie",
        "Hub'Eau (OFB, BRGM), données de la PHyC et de l'HydroPortail",
        "api-hydrometrie",
    ).copy(attribution = "Données Hub'Eau Hydrométrie (eaufrance)")
    val HUBEAU_PIEZOMETRIE = hubeau("Piézométrie (nappes)", "Hub'Eau, données ADES (BRGM et producteurs associés)", "api-piezometrie")
    val HUBEAU_TEMPERATURE = hubeau("Température des cours d'eau", "Hub'Eau (OFB) et producteurs des chroniques", "api-temperature-continu")
    val HUBEAU_ECOULEMENT = hubeau("Écoulement des cours d'eau (ONDE)", "Hub'Eau, observations ONDE de l'OFB", "api-ecoulement")
    val HUBEAU_QUALITE = hubeau("Qualité des cours d'eau", "Hub'Eau, base Naïades (OFB et agences de l'eau)", "api-qualite-cours-deau")
    val HUBEAU_HYDROBIOLOGIE = hubeau("Hydrobiologie", "Hub'Eau, base Naïades (OFB et agences de l'eau)", "api-hydrobiologie")
    val HUBEAU_POISSONS = hubeau("Poissons (état piscicole)", "Hub'Eau, pêches scientifiques de l'OFB", "api-poisson")

    val VIGICRUES = DataSourceInfo(
        name = "Vigicrues",
        producer = "Réseau Vigicrues (SCHAPI, services de prévision des crues)",
        url = "https://www.vigicrues.gouv.fr/",
        documentationUrl = "https://www.vigicrues.gouv.fr/services/v1.1",
        license = "Licence Ouverte Etalab 2.0 (mention du site Vigicrues)",
        attribution = "Source : Vigicrues",
    )
    val VIGIEAU = DataSourceInfo(
        name = "VigiEau (restrictions d'eau)",
        producer = "Ministère de la Transition écologique, arrêtés préfectoraux sécheresse",
        url = "https://vigieau.gouv.fr/",
        documentationUrl = "https://github.com/MTES-MCT/vigieau-api",
        license = "Licence Ouverte 2.0. Seul l'arrêté préfectoral fait foi.",
        attribution = "Source : VigiEau",
    )
    val IGN = DataSourceInfo(
        name = "Fonds de carte IGN",
        producer = "IGN, Géoplateforme (Plan IGN, photographies aériennes)",
        url = "https://www.ign.fr/",
        documentationUrl = "https://geoservices.ign.fr/",
        license = "Licence Ouverte Etalab 2.0",
        attribution = "© IGN",
    )

    val all = listOf(
        HUBEAU_HYDROMETRIE, VIGICRUES, HUBEAU_PIEZOMETRIE, HUBEAU_TEMPERATURE, HUBEAU_ECOULEMENT,
        HUBEAU_QUALITE, HUBEAU_HYDROBIOLOGIE, HUBEAU_POISSONS, VIGIEAU, IGN,
    )
}
