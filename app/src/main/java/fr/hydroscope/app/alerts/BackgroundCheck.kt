package fr.hydroscope.app.alerts

import fr.hydroscope.core.model.i18n.tr
import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Diagnostic du contrôle des alertes appli fermée : Android (économie d'énergie, mise en veille,
 * réglages propres à chaque marque) peut retarder ou bloquer les contrôles en arrière-plan.
 * On enregistre chaque passage réel pour le montrer à l'utilisateur, sans rien supposer.
 */
object BackgroundCheck {
    private const val PREFS = "controle-arriere-plan"
    private const val KEY = "passages"
    private const val KEEP = 12

    data class Run(val epochSec: Long, val appVisible: Boolean)

    /** L'application est-elle à l'écran au moment du passage ? */
    fun appVisible(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    fun record(ctx: Context, epochSec: Long, appVisible: Boolean) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val list = (listOf(Run(epochSec, appVisible)) + history(ctx)).take(KEEP)
        p.edit().putString(KEY, list.joinToString(";") { "${it.epochSec}:${if (it.appVisible) 1 else 0}" }).apply()
    }

    /** Passages du plus récent au plus ancien. */
    fun history(ctx: Context): List<Run> =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null).orEmpty()
            .split(';').mapNotNull { s ->
                val (t, v) = s.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                t.toLongOrNull()?.let { Run(it, v == "1") }
            }

    /** true si HydroScope est exempté de l'optimisation de batterie (Doze). */
    fun ignoringBatteryOptimizations(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

    /** true si l'utilisateur a « restreint » l'appli en arrière-plan (Android 9+). */
    fun backgroundRestricted(ctx: Context): Boolean =
        Build.VERSION.SDK_INT >= 28 && ctx.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true

    /** Catégorie de mise en veille attribuée par Android (Android 9+), en clair. */
    fun standbyLabel(ctx: Context): String? {
        if (Build.VERSION.SDK_INT < 28) return null
        val b = ctx.getSystemService(UsageStatsManager::class.java)?.appStandbyBucket ?: return null
        return when {
            b <= UsageStatsManager.STANDBY_BUCKET_ACTIVE -> tr("active", "active")
            b <= UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> tr("utilisée souvent", "used often")
            b <= UsageStatsManager.STANDBY_BUCKET_FREQUENT -> tr("utilisée parfois (contrôles espacés)", "used sometimes (checks spaced out)")
            b <= UsageStatsManager.STANDBY_BUCKET_RARE -> tr("rarement utilisée (contrôles très espacés)", "rarely used (checks far apart)")
            else -> tr("restreinte (environ un contrôle par jour)", "restricted (about one check a day)")
        }
    }

    /** Page des réglages Android de l'appli (Batterie → « Sans restriction » selon les marques). */
    fun appSettings(ctx: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Liste « Optimisation de la batterie » d'Android (aucune autorisation spéciale requise). */
    fun batteryOptimizationSettings(): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
