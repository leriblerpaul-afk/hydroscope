package fr.hydroscope.app

import android.content.Context
import android.provider.Settings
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

    /** Android permet de couper les animations (accessibilité) : on respecte ce choix. */
    fun systemAnimationsOn(): Boolean =
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) > 0f

    private companion object { const val KEY_DYNAMIC = "couleurs_dynamiques"; const val KEY_ANIM = "animations" }
}
