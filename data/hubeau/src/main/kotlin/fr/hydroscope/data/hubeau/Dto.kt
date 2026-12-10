package fr.hydroscope.data.hubeau

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Structures Hub'Eau Hydrométrie v2 (api_version 2.0.1), champs vérifiés sur des réponses réelles
 * le 10/12/2026. Tous les champs sont facultatifs : un champ absent ou nouveau ne casse pas la lecture.
 */
@Serializable
data class HubEauPage<T>(
    val count: Int? = null,
    val first: String? = null,
    val prev: String? = null,
    val next: String? = null,
    @SerialName("api_version") val apiVersion: String? = null,
    val data: List<T> = emptyList(),
) {
    /**
     * Page suivante, toujours en HTTPS. Constaté le 10/12/2026 : l'API Écoulement (ONDE) renvoie
     * des liens « http:// », refusés par Android (trafic non chiffré interdit) mais acceptés en
     * test sur ordinateur : la couche Assecs échouait donc uniquement sur téléphone.
     */
    val nextUrl: String?
        get() = next?.trim()?.takeIf { it.isNotBlank() && data.isNotEmpty() }
            ?.let { if (it.startsWith("http://hubeau.eaufrance.fr/", ignoreCase = true)) "https://" + it.substring(7) else it }
}

@Serializable
data class StationDto(
    @SerialName("code_station") val codeStation: String,
    @SerialName("libelle_station") val libelleStation: String? = null,
    @SerialName("code_site") val codeSite: String? = null,
    @SerialName("libelle_site") val libelleSite: String? = null,
    @SerialName("type_station") val typeStation: String? = null,
    @SerialName("longitude_station") val longitude: Double? = null,
    @SerialName("latitude_station") val latitude: Double? = null,
    @SerialName("altitude_ref_alti_station") val altitude: Double? = null,
    @SerialName("influence_locale_station") val influenceLocale: Int? = null,
    @SerialName("commentaire_station") val commentaire: String? = null,
    @SerialName("code_commune_station") val codeCommune: String? = null,
    @SerialName("libelle_commune") val libelleCommune: String? = null,
    @SerialName("code_departement") val codeDepartement: String? = null,
    @SerialName("libelle_departement") val libelleDepartement: String? = null,
    @SerialName("code_region") val codeRegion: String? = null,
    @SerialName("libelle_region") val libelleRegion: String? = null,
    @SerialName("code_cours_eau") val codeCoursEau: String? = null,
    @SerialName("libelle_cours_eau") val libelleCoursEau: String? = null,
    @SerialName("date_maj_station") val dateMaj: String? = null,
    @SerialName("date_ouverture_station") val dateOuverture: String? = null,
    @SerialName("date_fermeture_station") val dateFermeture: String? = null,
    @SerialName("en_service") val enService: Boolean? = null,
    @SerialName("qualification_donnees_station") val qualificationDonnees: Int? = null,
)

@Serializable
data class SiteDto(
    @SerialName("code_site") val codeSite: String,
    @SerialName("libelle_site") val libelleSite: String? = null,
    @SerialName("type_site") val typeSite: String? = null,
    @SerialName("longitude_site") val longitude: Double? = null,
    @SerialName("latitude_site") val latitude: Double? = null,
    @SerialName("altitude_site") val altitude: Double? = null,
    @SerialName("surface_bv") val surfaceBv: Double? = null,
    @SerialName("statut_site") val statut: Int? = null,
    @SerialName("premier_mois_etiage_site") val premierMoisEtiage: Int? = null,
    @SerialName("premier_mois_annee_hydro_site") val premierMoisAnneeHydro: Int? = null,
    @SerialName("influence_generale_site") val influenceGenerale: Int? = null,
    @SerialName("commentaire_influence_generale_site") val commentaireInfluenceGenerale: String? = null,
    @SerialName("code_cours_eau") val codeCoursEau: String? = null,
    @SerialName("libelle_cours_eau") val libelleCoursEau: String? = null,
    @SerialName("code_zone_hydro_site") val codeZoneHydro: String? = null,
    @SerialName("grandeur_hydro") val grandeurHydro: String? = null,
)

/** Observation « temps réel » (observations_tr) : H en mm, Q en l/s. */
@Serializable
data class ObservationTrDto(
    @SerialName("code_station") val codeStation: String? = null,
    @SerialName("code_site") val codeSite: String? = null,
    @SerialName("grandeur_hydro") val grandeurHydro: String? = null,
    @SerialName("date_obs") val dateObs: String,
    @SerialName("resultat_obs") val resultatObs: Double? = null,
    @SerialName("code_methode_obs") val codeMethode: Int? = null,
    @SerialName("libelle_methode_obs") val libelleMethode: String? = null,
    @SerialName("code_qualification_obs") val codeQualification: Int? = null,
    @SerialName("libelle_qualification_obs") val libelleQualification: String? = null,
    @SerialName("code_statut") val codeStatut: Int? = null,
    @SerialName("libelle_statut") val libelleStatut: String? = null,
    @SerialName("code_continuite") val codeContinuite: Int? = null,
    @SerialName("libelle_continuite") val libelleContinuite: String? = null,
)

/** Observation élaborée (obs_elab) : QmnJ et QmM en l/s, HIXnJ/HIXM en mm. */
@Serializable
data class ObservationElabDto(
    @SerialName("code_site") val codeSite: String? = null,
    @SerialName("code_station") val codeStation: String? = null,
    @SerialName("date_obs_elab") val dateObsElab: String,
    @SerialName("resultat_obs_elab") val resultatObsElab: Double? = null,
    @SerialName("date_prod") val dateProd: String? = null,
    @SerialName("code_statut") val codeStatut: Int? = null,
    @SerialName("libelle_statut") val libelleStatut: String? = null,
    @SerialName("code_methode") val codeMethode: Int? = null,
    @SerialName("libelle_methode") val libelleMethode: String? = null,
    @SerialName("code_qualification") val codeQualification: Int? = null,
    @SerialName("libelle_qualification") val libelleQualification: String? = null,
    @SerialName("grandeur_hydro_elab") val grandeurHydroElab: String? = null,
)
