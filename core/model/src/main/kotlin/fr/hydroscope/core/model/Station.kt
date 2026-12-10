package fr.hydroscope.core.model

import java.time.Instant
import java.time.LocalDate

/** Type d'entité. Deux types différents ne sont jamais fusionnés automatiquement. */
enum class StationKind {
    /** Station hydrométrique Hub'Eau (mesures H et/ou Q temps réel). */
    HYDROMETRIC_STATION,

    /** Site hydrométrique Hub'Eau (tronçon où les débits sont comparables ; données élaborées). */
    HYDROMETRIC_SITE,

    /** Station de prévision ou d'observation Vigicrues. */
    FLOOD_STATION,
}

/** Identifiant officiel : fournisseur + code, jamais déduit d'un nom ou d'une position. */
data class StationId(val provider: DataProvider, val code: String) {
    override fun toString(): String = "${provider.id}:$code"

    companion object {
        fun parse(s: String): StationId? {
            val i = s.indexOf(':')
            if (i <= 0) return null
            val p = DataProvider.fromId(s.substring(0, i)) ?: return null
            return StationId(p, s.substring(i + 1))
        }
    }
}

data class GeoPoint(val latitude: Double, val longitude: Double)

/** Station du référentiel, indépendante de la structure propre à chaque API. */
data class Station(
    val id: StationId,
    val kind: StationKind,
    val label: String,
    val siteCode: String? = null,
    val siteLabel: String? = null,
    val riverCode: String? = null,
    val riverLabel: String? = null,
    val communeCode: String? = null,
    val communeLabel: String? = null,
    val departmentCode: String? = null,
    val departmentLabel: String? = null,
    val regionCode: String? = null,
    val regionLabel: String? = null,
    val location: GeoPoint? = null,
    val altitudeM: Double? = null,
    /** null si le producteur ne l'indique pas. */
    val active: Boolean? = null,
    val openedOn: LocalDate? = null,
    val closedOn: LocalDate? = null,
    val stationType: String? = null,
    val comment: String? = null,
    val influenceCode: Int? = null,
    val updatedAt: Instant? = null,
)

/** Site hydrométrique (métadonnées utiles aux statistiques). */
data class HydrometricSite(
    val code: String,
    val label: String,
    val riverLabel: String? = null,
    val catchmentAreaKm2: Double? = null,
    /** Mois de début de l'année hydrologique (1–12) indiqué par le producteur. */
    val hydroYearFirstMonth: Int? = null,
    val lowFlowYearFirstMonth: Int? = null,
    val generalInfluenceCode: Int? = null,
    val generalInfluenceComment: String? = null,
    val location: GeoPoint? = null,
)
