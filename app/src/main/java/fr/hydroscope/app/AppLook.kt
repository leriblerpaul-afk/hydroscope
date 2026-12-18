package fr.hydroscope.app

import android.content.Context
import android.provider.Settings
import fr.hydroscope.core.model.i18n.AppLanguage
import fr.hydroscope.core.model.i18n.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Réglages d'apparence (couleurs du fond d'écran, animations), stockés sur l'appareil. */
class AppLook(private val context: Context) {
    data class Look(val dynamicColor: Boolean = false, val animations: Boolean = true)

    private val prefs = context.getSharedPreferences("apparence", Context.MODE_PRIVATE)
    private val _look = MutableStateFlow(Look(prefs.getBoolean(KEY_DYNAMIC, false), prefs.getBoolean(KEY_ANIM, true)))
    val look: StateFlow<Look> = _look.asStateFlow()

    fun setDynamicColor(on: Boolean) { prefs.edit().putBoolean(KEY_DYNAMIC, on).apply(); _look.value = _look.value.copy(dynamicColor = on) }
    fun setAnimations(on: Boolean) { prefs.edit().putBoolean(KEY_ANIM, on).apply(); _look.value = _look.value.copy(animations = on) }

    private val _language = MutableStateFlow(initialLanguage().also(::apply))
    /** Langue de l'interface choisie dans Réglages. */
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    fun setLanguage(lang: AppLanguage) {
        // commit() : la valeur doit être écrite avant le redémarrage de l'appli.
        prefs.edit().putString(KEY_LANG, lang.code).commit()
        apply(lang)
        _language.value = lang
        // Android 13+ : même langue dans « Langues des applis » du système (et pour le widget).
        if (android.os.Build.VERSION.SDK_INT >= 33) runCatching {
            context.getSystemService(android.app.LocaleManager::class.java)?.applicationLocales = android.os.LocaleList.forLanguageTags(if (lang == AppLanguage.ZH) "zh-Hans" else lang.code)
        }
    }

    /** Rend la langue active : textes du code (français, anglais) ou fichier de traduction. */
    private fun apply(lang: AppLanguage) {
        Lang.table = if (lang == AppLanguage.FR || lang == AppLanguage.EN) emptyMap() else loadTable(lang)
        Lang.current = lang
    }

    /** Lit assets/i18n/<code>.json (texte anglais → traduction). Vide en cas d'erreur : l'anglais s'affiche. */
    private fun loadTable(lang: AppLanguage): Map<String, String> = runCatching {
        val json = org.json.JSONObject(context.assets.open("i18n/${lang.code}.json").bufferedReader().use { it.readText() })
        HashMap<String, String>(json.length() * 2).apply {
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, json.getString(k))
            }
        }
    }.getOrDefault(emptyMap())

    /**
     * Langue au démarrage : choix fait dans « Langues des applis » (Android 13+), sinon choix enregistré,
     * sinon langue du téléphone si elle est proposée, sinon anglais.
     */
    private fun initialLanguage(): AppLanguage {
        val saved = prefs.getString(KEY_LANG, null)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val sys = runCatching { context.getSystemService(android.app.LocaleManager::class.java)?.applicationLocales }.getOrNull()
            val fromSystem = sys?.takeIf { !it.isEmpty }?.get(0)?.language?.let { AppLanguage.fromCodeOrNull(it) }
            if (fromSystem != null) {
                if (fromSystem.code != saved) prefs.edit().putString(KEY_LANG, fromSystem.code).apply()
                return fromSystem
            }
        }
        AppLanguage.fromCodeOrNull(saved)?.let { return it }
        val detected = phoneLanguage()
        // Mise à jour depuis une version sans choix de langue : l'appli reste en français
        // et propose une fois la langue du téléphone (fenêtre LanguageOffer).
        val updating = context.getSharedPreferences("presentation", Context.MODE_PRIVATE).getBoolean("vue", false)
        if (updating) {
            prefs.edit().putString(KEY_LANG, AppLanguage.FR.code)
                .apply { if (detected != AppLanguage.FR) putString(KEY_OFFER, detected.code) }
                .apply()
            return AppLanguage.FR
        }
        prefs.edit().putString(KEY_LANG, detected.code).apply()
        return detected
    }

    /** Langue du téléphone à proposer une fois après la mise à jour, ou null. */
    val languageOffer: AppLanguage? get() = AppLanguage.fromCodeOrNull(prefs.getString(KEY_OFFER, null))
        ?.takeIf { it != _language.value }

    fun dismissLanguageOffer() { prefs.edit().remove(KEY_OFFER).commit() }

    /** Première langue du téléphone qui est proposée par l'appli ; anglais sinon. */
    private fun phoneLanguage(): AppLanguage {
        // Tests automatisés (Robolectric) : français, langue de référence des tests.
        if (android.os.Build.FINGERPRINT == "robolectric") return AppLanguage.FR
        val locales = context.resources.configuration.locales
        for (i in 0 until locales.size()) {
            AppLanguage.fromCodeOrNull(locales[i].language)?.let { return it }
        }
        return AppLanguage.EN
    }

    /** Dernier fond de carte choisi (nom de l'énumération), ou null. */
    val baseLayer: String? get() = prefs.getString(KEY_BASE, null)
    fun setBaseLayer(name: String) { prefs.edit().putString(KEY_BASE, name).apply() }

    /** Android permet de couper les animations (accessibilité) : on respecte ce choix. */
    fun systemAnimationsOn(): Boolean =
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) > 0f

    private companion object { const val KEY_DYNAMIC = "couleurs_dynamiques"; const val KEY_ANIM = "animations"; const val KEY_BASE = "fond_carte"; const val KEY_LANG = "langue"; const val KEY_OFFER = "langue_proposee" }
}
