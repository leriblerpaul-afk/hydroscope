package fr.hydroscope.core.model

import fr.hydroscope.core.model.i18n.tr
import java.time.Instant

/** Niveaux de vigilance crues officiels. Jamais déduits d'un débit ou d'un percentile. */
enum class VigilanceLevel(val code: Int, val label: String, val meaning: String) {
    GREEN(1, tr("Vert", "Green"), tr("Pas de vigilance particulière requise.", "No particular vigilance required.")),
    YELLOW(2, tr("Jaune", "Yellow"), tr("Risque de crue génératrice de débordements et de dommages localisés.", "Risk of a flood causing overflows and localised damage.")),
    ORANGE(3, tr("Orange", "Orange"), tr("Risque de crue génératrice de débordements importants.", "Risk of a flood causing significant overflows.")),
    RED(4, tr("Rouge", "Red"), tr("Risque de crue majeure.", "Risk of a major flood.")),
    ;

    companion object {
        fun fromCode(code: Int?): VigilanceLevel? = entries.firstOrNull { it.code == code }
    }
}

/** Vigilance officielle d'un tronçon Vigicrues. */
data class OfficialVigilance(
    val sectionCode: String,
    val sectionLabel: String,
    val level: VigilanceLevel,
    /**
     * Champ `dhmentcru` : date de modification de l'entité tronçon (constaté : 2020), PAS la date
     * d'émission de la vigilance. Ne pas l'afficher comme date de vigilance.
     */
    val updatedAt: Instant?,
    /** Date à laquelle HydroScope a récupéré l'information. */
    val acquiredAt: Instant,
)

data class FloodSection(val code: String, val label: String)

data class ForecastPoint(val time: Instant, val min: Double?, val mean: Double, val max: Double?)

/** Prévision officielle Vigicrues (hauteur en m ou débit en m³/s). */
data class Forecast(
    val stationCode: String,
    val quantity: Quantity,
    val producedAt: Instant?,
    val points: List<ForecastPoint>,
    val comment: String?,
    val producer: String = "Vigicrues",
) {
    val horizon: Instant? get() = points.maxOfOrNull { it.time }
}

/** Crue historique de référence publiée par Vigicrues pour une station. */
data class HistoricFlood(val label: String, val heightM: Double?, val dischargeM3s: Double?)

data class FloodStationInfo(
    val code: String,
    val label: String,
    val riverLabel: String?,
    val isForecastStation: Boolean,
    val historicFloods: List<HistoricFlood>,
)
