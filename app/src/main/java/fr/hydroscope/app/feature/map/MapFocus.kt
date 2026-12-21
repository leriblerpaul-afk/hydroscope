package fr.hydroscope.app.feature.map

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Demande d'ouverture de la carte centrée sur un tronçon Vigicrues (appui sur un nom de tronçon
 * dans la carte « Vigilance crues officielle » de l'accueil). La carte la consomme puis la remet à null.
 */
object MapFocus {
    val section = MutableStateFlow<String?>(null)
}
