package fr.hydroscope.app.alerts

import fr.hydroscope.core.model.i18n.tr
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.hydroscope.app.HydroScopeApplication
import fr.hydroscope.app.MainActivity
import fr.hydroscope.app.R
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.hydrology.AlertLogic
import fr.hydroscope.core.model.Quantity
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Notifications locales : c'est le téléphone qui vérifie, aucun serveur. */
object Notifier {
    const val CHANNEL_ALERTS = "alertes"
    const val CHANNEL_SUMMARY = "resume-matin"
    const val EXTRA_STATION = "fr.hydroscope.app.STATION_ID"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, tr("Alertes personnelles", "Personal alerts"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("Franchissement d'un seuil que vous avez choisi, et dépassement prévu par Vigicrues", "A threshold you chose has been crossed, or Vigicrues forecasts an exceedance")
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SUMMARY, tr("Résumé du matin", "Morning summary"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = tr("Chaque matin, si vous l'avez activé : vos stations suivies et la vigilance crues", "Every morning, if you turned it on: your followed stations and the flood warning")
            },
        )
    }

    fun allowed(ctx: Context): Boolean =
        NotificationManagerCompat.from(ctx).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    @android.annotation.SuppressLint("MissingPermission") // vérifiée par allowed() juste avant
    fun show(ctx: Context, key: String, title: String, text: String, stationId: String?, channel: String = CHANNEL_ALERTS) {
        if (!allowed(ctx)) return
        val id = key.hashCode()
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (stationId != null) putExtra(EXTRA_STATION, stationId)
        }
        val pi = PendingIntent.getActivity(ctx, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setColor(0xFF009BBD.toInt())
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(if (channel == CHANNEL_ALERTS) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}

/**
 * Contrôle des seuils personnels toutes les 15 minutes environ (Android peut retarder l'exécution,
 * notamment en économie d'énergie). Seules des mesures réelles récentes déclenchent une alerte.
 */
class AlertWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? HydroScopeApplication ?: return Result.failure()
        val c = app.container
        // Seules les alertes actives selon la formule sont contrôlées (2 en version gratuite) :
        // les autres restent enregistrées et sont réactivées avec Premium.
        val active = runCatching { c.premium.activeAlertsNow() }.getOrNull()
        val rules = c.alerts.all().filter { it.enabled && (active == null || it.id in active) }
        if (rules.isEmpty()) return Result.success()
        val now = Instant.now()
        runCatching { BackgroundCheck.record(app, now.epochSecond, BackgroundCheck.appVisible()) }
        val updates = HashMap<String, AlertRule>()

        for ((key, group) in rules.groupBy { it.stationCode to it.quantityEnum }) {
            val (code, quantity) = key
            c.observations.refreshRealtime(code, quantity) // échec : on évalue avec ce qui est en base
            val last = c.observations.realtime(code, quantity, now.minus(Duration.ofHours(6))).lastOrNull()
            val latest = AlertLogic.currentValue(last?.time?.epochSecond, last?.value, now.epochSecond)
            val needForecast = group.any { r ->
                r.directionEnum == AlertLogic.Direction.ABOVE && latest != null && latest >= 0.7 * r.threshold
            }
            val forecast = if (needForecast) {
                c.floods.forecast(code, quantity).getOrNull()?.points.orEmpty()
                    .map { AlertLogic.ForecastValue(it.time.epochSecond, it.mean) }
            } else {
                emptyList()
            }
            for (r in group) {
                val e = AlertLogic.evaluate(r.threshold, r.directionEnum, r.active, latest, forecast, r.forecastNotifiedEpochSec)
                notify(r, e, latest, last?.time, forecast, quantity)
                val fcMark = when {
                    e.notifyForecast -> e.forecastHit?.epochSec
                    e.forecastHit == null && !e.active -> null
                    else -> r.forecastNotifiedEpochSec
                }
                updates[r.id] = r.copy(
                    active = e.active,
                    lastValue = latest ?: r.lastValue,
                    lastValueAtEpochSec = if (latest != null) last?.time?.epochSecond else r.lastValueAtEpochSec,
                    lastCheckEpochSec = now.epochSecond,
                    forecastNotifiedEpochSec = fcMark,
                )
            }
        }
        // Fusion par identifiant : une alerte modifiée ou supprimée entre-temps n'est pas écrasée.
        c.alerts.update { list ->
            list.map { r ->
                val u = updates[r.id] ?: return@map r
                if (!r.enabled) r else r.copy(
                    active = u.active,
                    lastValue = u.lastValue,
                    lastValueAtEpochSec = u.lastValueAtEpochSec,
                    lastCheckEpochSec = u.lastCheckEpochSec,
                    forecastNotifiedEpochSec = u.forecastNotifiedEpochSec,
                )
            }
        }
        return Result.success()
    }

    private fun notify(
        r: AlertRule,
        e: AlertLogic.Evaluation,
        latest: Double?,
        at: Instant?,
        forecast: List<AlertLogic.ForecastValue>,
        quantity: Quantity,
    ) {
        val ctx = applicationContext
        val v = { x: Double -> FrenchFormat.valueWithUnit(quantity, x) }
        val what = if (quantity == Quantity.DISCHARGE) tr("Débit", "Flow") else tr("Hauteur", "Level")
        val seuil = "${r.label.ifBlank { "seuil" }} (${r.directionEnum.symbol} ${v(r.threshold)})"
        val zone = Zones.PARIS
        val when_ = at?.let { tr(" le ${FrenchDates.dateTime(it, zone)}", " on ${FrenchDates.dateTime(it, zone)}") }.orEmpty()
        val footer = tr("\nAlerte personnelle HydroScope, pas une vigilance officielle.", "\nHydroScope personal alert, not an official warning.")
        when {
            e.notifyStart && latest != null -> Notifier.show(
                ctx, "rule-${r.id}",
                if (r.directionEnum == AlertLogic.Direction.ABOVE) tr("⚠ ${r.stationName} : $seuil dépassé", "⚠ ${r.stationName}: $seuil exceeded") else tr("${r.stationName} : sous $seuil", "${r.stationName}: below $seuil"),
                tr("$what mesuré ${v(latest)}$when_.$footer", "$what measured ${v(latest)}$when_.$footer"),
                r.stationId,
            )
            e.notifyEnd && latest != null -> Notifier.show(
                ctx, "rule-${r.id}",
                if (r.directionEnum == AlertLogic.Direction.ABOVE) tr("${r.stationName} : retour sous $seuil", "${r.stationName}: back below $seuil") else tr("${r.stationName} : retour au-dessus de $seuil", "${r.stationName}: back above $seuil"),
                tr("$what mesuré ${v(latest)}$when_.$footer", "$what measured ${v(latest)}$when_.$footer"),
                r.stationId,
            )
            e.notifyForecast -> {
                val hit = e.forecastHit ?: return
                val peak = forecast.maxByOrNull { it.mean }
                Notifier.show(
                    ctx, "rule-${r.id}",
                    tr("Prévision Vigicrues : ${r.stationName} dépasserait $seuil", "Vigicrues forecast: ${r.stationName} would exceed $seuil"),
                    tr("Vigicrues prévoit ${v(hit.mean)} le ${FrenchDates.dateTime(Instant.ofEpochSecond(hit.epochSec), zone)}", "Vigicrues forecasts ${v(hit.mean)} on ${FrenchDates.dateTime(Instant.ofEpochSecond(hit.epochSec), zone)}") +
                        (peak?.let { tr(", jusqu'à ${v(it.mean)} le ${FrenchDates.dateTime(Instant.ofEpochSecond(it.epochSec), zone)}.", ", up to ${v(it.mean)} on ${FrenchDates.dateTime(Instant.ofEpochSecond(it.epochSec), zone)}.") } ?: ".") +
                        tr("\nPrévision officielle Vigicrues ; alerte personnelle HydroScope.", "\nOfficial Vigicrues forecast; HydroScope personal alert."),
                    r.stationId,
                )
            }
        }
    }

    companion object {
        private const val PERIODIC = "alerts"
        private const val NOW = "alerts-now"

        private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Planifie (ou annule) le contrôle périodique selon qu'au moins une alerte est active. */
        fun sync(ctx: Context, rules: List<AlertRule>) {
            runCatching {
                val wm = WorkManager.getInstance(ctx)
                if (rules.none { it.enabled }) {
                    wm.cancelUniqueWork(PERIODIC)
                } else {
                    wm.enqueueUniquePeriodicWork(
                        PERIODIC,
                        ExistingPeriodicWorkPolicy.KEEP,
                        PeriodicWorkRequestBuilder<AlertWorker>(15, TimeUnit.MINUTES).setConstraints(constraints).build(),
                    )
                }
            }
        }

        /** Contrôle immédiat (après l'ajout d'une alerte). */
        fun runNow(ctx: Context) {
            runCatching {
                WorkManager.getInstance(ctx).enqueueUniqueWork(
                    NOW,
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<AlertWorker>().setConstraints(constraints).build(),
                )
            }
        }
    }
}
