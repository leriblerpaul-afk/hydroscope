package fr.hydroscope.app

/**
 * Nouveautés en test (feuille de route post-lancement) : actives seulement dans la version perso
 * (BuildConfig.LABS). Les tests automatisés peuvent les activer pour vérifier les écrans.
 */
object Labs {
    @androidx.annotation.VisibleForTesting
    var override: Boolean? = null

    val enabled: Boolean get() = override ?: BuildConfig.LABS
}
