package fr.hydroscope.core.common

import java.time.ZoneId

/**
 * Fuseau d'affichage selon le département. Les dates sont stockées en UTC
 * et affichées dans le fuseau du territoire de la station.
 */
object Zones {
    val PARIS: ZoneId = ZoneId.of("Europe/Paris")

    private val overseas: Map<String, ZoneId> = mapOf(
        "971" to ZoneId.of("America/Guadeloupe"),
        "972" to ZoneId.of("America/Martinique"),
        "973" to ZoneId.of("America/Cayenne"),
        "974" to ZoneId.of("Indian/Reunion"),
        "975" to ZoneId.of("America/Miquelon"),
        "976" to ZoneId.of("Indian/Mayotte"),
        "977" to ZoneId.of("America/St_Barthelemy"),
        "978" to ZoneId.of("America/Marigot"),
    )

    fun forDepartment(code: String?): ZoneId = code?.let { overseas[it.trim()] } ?: PARIS
}
