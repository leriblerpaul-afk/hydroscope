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

    private val _language = MutableStateFlow(AppLanguage.fromCode(prefs.getString(KEY_LANG, null)).also { Lang.current = it })
    /** Langue de l'interface choisie dans Réglages (français par défaut). */
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    fun setLanguage(lang: AppLanguage) {
        // commit() : la valeur doit être écrite avant le redémarrage de l'appli.
        prefs.edit().putString(KEY_LANG, lang.code).commit()
        Lang.current = lang
        _language.value = lang
    }

    /** Dernier fond de carte choisi (nom de l'énumération), ou null. */
    val baseLayer: String? get() = prefs.getString(KEY_BASE, null)
    fun setBaseLayer(name: String) { prefs.edit().putString(KEY_BASE, name).apply() }

    /** Android permet de couper les animations (accessibilité) : on respecte ce choix. */
    fun systemAnimationsOn(): Boolean =
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) > 0f

    private companion object { const val KEY_DYNAMIC = "couleurs_dynamiques"; const val KEY_ANIM = "animations"; const val KEY_BASE = "fond_carte"; const val KEY_LANG = "langue" }
}
