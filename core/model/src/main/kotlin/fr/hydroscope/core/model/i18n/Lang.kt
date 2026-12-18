package fr.hydroscope.core.model.i18n

/** Langues proposées dans Réglages. Le français reste la langue par défaut. */
enum class AppLanguage(val code: String, val flag: String, val label: String) {
    FR("fr", "🇫🇷", "Français"),
    EN("en", "🇬🇧", "English"),
    ;

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: FR
    }
}

/**
 * Langue courante de l'interface. Fixée au démarrage à partir des réglages, puis à chaque
 * changement (l'interface est alors entièrement recomposée).
 */
object Lang {
    @Volatile
    var current: AppLanguage = AppLanguage.FR

    val isEnglish: Boolean get() = current == AppLanguage.EN
}

/** Texte selon la langue courante : français d'abord, anglais ensuite. */
fun tr(fr: String, en: String): String = if (Lang.current == AppLanguage.EN) en else fr
