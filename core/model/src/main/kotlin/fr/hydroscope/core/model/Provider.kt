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

/** Fiche descriptive d'une source, affichée dans « Informations techniques et sources ». */
data class DataSourceInfo(
    val provider: DataProvider,
    val producer: String,
    val url: String,
    val documentationUrl: String,
    val license: String,
    val attribution: String,
)

object DataSources {
    val HUBEAU_HYDROMETRIE = DataSourceInfo(
        provider = DataProvider.HUBEAU_HYDROMETRIE,
        producer = "Hub'Eau (OFB, BRGM), données de la PHyC et de l'HydroPortail",
        url = "https://hubeau.eaufrance.fr/",
        documentationUrl = "https://hubeau.eaufrance.fr/page/api-hydrometrie",
        license = "Voir DATA_SOURCES.md (licence à confirmer avant publication)",
        attribution = "Données Hub'Eau Hydrométrie (eaufrance)",
    )
    val VIGICRUES = DataSourceInfo(
        provider = DataProvider.VIGICRUES,
        producer = "Réseau Vigicrues (SCHAPI, services de prévision des crues)",
        url = "https://www.vigicrues.gouv.fr/",
        documentationUrl = "https://www.vigicrues.gouv.fr/services/v1.1",
        license = "Licence Ouverte Etalab 2.0 (mention du site Vigicrues)",
        attribution = "Source : Vigicrues",
    )

    val all = listOf(HUBEAU_HYDROMETRIE, VIGICRUES)
}
