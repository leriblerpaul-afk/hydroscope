package fr.hydroscope.core.model.i18n

/**
 * Langues proposées dans Réglages. Le français et l'anglais sont écrits dans le code ; les autres
 * langues sont des fichiers de traduction (assets/i18n/<code>.json) indexés par le texte anglais.
 */
enum class AppLanguage(
    val code: String,
    val flag: String,
    val label: String,
    /** Étiquette BCP 47 des dates et nombres (chiffres latins pour l'arabe). */
    val tag: String,
    val rtl: Boolean = false,
) {
    FR("fr", "🇫🇷", "Français", "fr-FR"),
    EN("en", "🇬🇧", "English", "en-GB"),
    DE("de", "🇩🇪", "Deutsch", "de-DE"),
    ES("es", "🇪🇸", "Español", "es-ES"),
    IT("it", "🇮🇹", "Italiano", "it-IT"),
    PT("pt", "🇵🇹", "Português", "pt-PT"),
    NL("nl", "🇳🇱", "Nederlands", "nl-NL"),
    PL("pl", "🇵🇱", "Polski", "pl-PL"),
    KO("ko", "🇰🇷", "한국어", "ko-KR"),
    JA("ja", "🇯🇵", "日本語", "ja-JP"),
    ZH("zh", "🇨🇳", "简体中文", "zh-CN"),
    AR("ar", "🇲🇦 🇩🇿 🇹🇳", "العربية", "ar-u-nu-latn", rtl = true),
    ;

    companion object {
        /** Langue d'après un code (« fr », « en »…) ; null si elle n'est pas proposée. */
        fun fromCodeOrNull(code: String?): AppLanguage? = entries.firstOrNull { it.code == code }

        fun fromCode(code: String?): AppLanguage = fromCodeOrNull(code) ?: FR
    }
}

/**
 * Langue courante de l'interface. Fixée au démarrage à partir des réglages ; un changement de langue
 * redémarre l'application pour que tous les textes changent.
 */
object Lang {
    @Volatile
    var current: AppLanguage = AppLanguage.FR

    /** Traductions de la langue courante (texte anglais → texte traduit), vide pour le français et l'anglais. */
    @Volatile
    var table: Map<String, String> = emptyMap()

    val isFrench: Boolean get() = current == AppLanguage.FR
    val isEnglish: Boolean get() = current == AppLanguage.EN

    /** Locale des dates et nombres affichés (noms de mois et de jours). */
    val locale: java.util.Locale
        get() = when (current) {
            AppLanguage.FR -> java.util.Locale.FRANCE
            AppLanguage.EN -> java.util.Locale.UK
            else -> java.util.Locale.forLanguageTag(current.tag)
        }
}

/**
 * Texte selon la langue courante : français d'abord, anglais ensuite (clé des autres langues).
 * Les valeurs variables sont notées {0}, {1}… dans les deux textes et passées dans [args].
 */
fun tr(fr: String, en: String, vararg args: Any?): String {
    val template = when (Lang.current) {
        AppLanguage.FR -> fr
        AppLanguage.EN -> en
        else -> Lang.table[en] ?: en
    }
    return if (args.isEmpty()) template else fill(template, args)
}

private fun fill(template: String, args: Array<out Any?>): String {
    val sb = StringBuilder(template.length + 16)
    var i = 0
    while (i < template.length) {
        val c = template[i]
        if (c == '{') {
            val end = template.indexOf('}', i + 1)
            val index = if (end > i + 1) template.substring(i + 1, end).toIntOrNull() else null
            if (index != null && index in args.indices) {
                sb.append(args[index].toString())
                i = end + 1
                continue
            }
        }
        sb.append(c)
        i++
    }
    return sb.toString()
}
