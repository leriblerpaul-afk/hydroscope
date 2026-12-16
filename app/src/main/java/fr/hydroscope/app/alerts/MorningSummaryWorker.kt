package fr.hydroscope.app.alerts

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.hydroscope.app.HydroScopeApplication
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.hydrology.MorningSummary
import fr.hydroscope.core.hydrology.RiverNeighbors
import fr.hydroscope.core.model.DataProvider
import fr.hydroscope.core.model.Observation
import fr.hydroscope.core.model.Quantity
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Résumé du matin (facultatif, désactivé par défaut) : vers 7 h 30, une notification avec la
 * dernière mesure des stations suivies et la vigilance crues en cours. Calculé sur le téléphone,
 * aucun serveur. Android peut décaler l'heure (économie d'énergie).
 */
class MorningSummaryWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? HydroScopeApplication ?: return Result.failure()
        if (!isEnabled(app)) return Result.success()
        val c = app.container
        val ids = c.favorites.all().filter { it.provider == DataProvider.HUBEAU_HYDROMETRIE }
        val stations = c.stations.getAll(ids)
        if (stations.isEmpty()) return Result.success()
        val codes = stations.map { it.id.code }
        val since = Instant.now().minus(Duration.ofHours(26))
        val q = c.observations.recentFor(codes, Quantity.DISCHARGE, since).getOrNull().orEmpty()
        val missing = codes.filter { q[it].isNullOrEmpty() }
        val h: Map<String, List<Observation>> = if (missing.isEmpty()) emptyMap() else c.observations.recentFor(missing, Quantity.HEIGHT, since).getOrNull().orEmpty()
        val lines = stations.map { s ->
            val obs: List<Observation> = (q[s.id.code].takeUnless { it.isNullOrEmpty() } ?: h[s.id.code].orEmpty()).sortedBy { it.time }
            val last = obs.lastOrNull()
            MorningSummary.Line(
                name = s.label,
                quantity = last?.quantity,
                value = last?.value,
                change24h = RiverNeighbors.change24h(obs.map { it.time to it.value }),
            )
        }
        val vigilance = runCatching {
            c.floods.refreshVigilance(force = false)
            if (c.floods.vigilanceAcquiredAt() == null) null
            else c.floods.activeVigilance().groupingBy { it.level.code }.eachCount()
        }.getOrNull()
        val text = MorningSummary.compose(lines, vigilance) ?: return Result.success()
        Notifier.show(app, "resume-matin", text.title, text.body, stationId = null, channel = Notifier.CHANNEL_SUMMARY)
        return Result.success()
    }

    companion object {
        private const val WORK = "resume-matin"
        private const val PREFS = "resume_matin"
        private const val KEY = "actif"

        fun isEnabled(ctx: Context): Boolean = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

        fun setEnabled(ctx: Context, enabled: Boolean) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
            sync(ctx)
        }

        /** Planifie (ou annule) le résumé quotidien selon le réglage. */
        fun sync(ctx: Context) {
            runCatching {
                val wm = WorkManager.getInstance(ctx)
                if (!isEnabled(ctx)) {
                    wm.cancelUniqueWork(WORK)
                    return@runCatching
                }
                val delay = MorningSummary.delayUntilNext(Instant.now(), Zones.PARIS)
                wm.enqueueUniquePeriodicWork(
                    WORK,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    PeriodicWorkRequestBuilder<MorningSummaryWorker>(24, TimeUnit.HOURS)
                        .setInitialDelay(delay.toMinutes(), TimeUnit.MINUTES)
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .build(),
                )
            }
        }
    }
}
