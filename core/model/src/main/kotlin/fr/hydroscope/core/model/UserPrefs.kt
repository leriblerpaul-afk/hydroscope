package fr.hydroscope.core.model

/** Niveau de lecture, indépendant de l'offre gratuite ou Premium. */
enum class ReadingMode { PUBLIC, EXPERT }

enum class ThemePreference { SYSTEM, LIGHT, DARK }

data class Favorite(
    val stationId: StationId,
    val customName: String? = null,
    val position: Int = 0,
    val group: String? = null,
)
