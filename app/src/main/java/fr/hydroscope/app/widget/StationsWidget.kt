package fr.hydroscope.app.widget

import fr.hydroscope.core.model.i18n.tr
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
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
import fr.hydroscope.app.alerts.Notifier
import fr.hydroscope.app.env.EnvKind
import fr.hydroscope.app.feature.home.FavoriteSummary
import fr.hydroscope.app.feature.home.groupFavoritesByRiver
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.data.SituationCalculator
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.toTimePoint
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Une ligne du widget, déjà mise en forme (aucune valeur n'est inventée : « — » si absente). */
data class WidgetRow(
    val title: String,
    val subtitle: String,
    val value: String,
    val detail: String,
    val stationId: String?,
    /** Clé de choix (« station:… » ou « temperature:… ») utilisée par [WidgetChoice]. */
    val key: String = stationId?.let { "station:$it" } ?: subtitle,
)

/**
 * Widget « Mes stations » : stations favorites rangées comme à l'accueil (cours d'eau, amont → aval),
 * puis températures suivies. Le nombre de lignes suit la hauteur choisie par l'utilisateur.
 */
class StationsWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        StationsWidget.render(context, StationsWidget.lastRows, StationsWidget.lastUpdate)
        StationsWidget.schedule(context)
        StationsWidget.refreshNow(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        // Taille changée : redessiner avec les dernières lignes connues, sans réseau.
        StationsWidget.render(context, StationsWidget.lastRows, StationsWidget.lastUpdate)
    }

    override fun onEnabled(context: Context) = StationsWidget.schedule(context)

    override fun onDisabled(context: Context) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(StationsWidget.PERIODIC) }
    }
}

object StationsWidget {
    const val PERIODIC = "widget-stations"
    private const val NOW = "widget-stations-now"
    private const val MAX_ROWS = 8
    private val hm = DateTimeFormatter.ofPattern(if (fr.hydroscope.core.model.i18n.Lang.isEnglish) "HH:mm" else "HH'h'mm", fr.hydroscope.core.model.i18n.Lang.locale)
    private val dayHm = DateTimeFormatter.ofPattern(if (fr.hydroscope.core.model.i18n.Lang.isEnglish) "dd/MM HH:mm" else "dd/MM HH'h'mm", fr.hydroscope.core.model.i18n.Lang.locale)

    private fun component(ctx: Context) = ComponentName(ctx, StationsWidgetProvider::class.java)

    /** Nombre de widgets HydroScope posés sur l'écran d'accueil. */
    fun installedCount(ctx: Context): Int = runCatching { AppWidgetManager.getInstance(ctx).getAppWidgetIds(component(ctx)).size }.getOrDefault(0)

    /** Le lanceur accepte-t-il l'ajout direct depuis l'appli (Android 8+, selon le lanceur) ? */
    fun canRequestPin(ctx: Context): Boolean = runCatching { AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported }.getOrDefault(false)

    /** Demande au lanceur d'ajouter le widget (le lanceur affiche sa propre confirmation). */
    fun requestPin(ctx: Context): Boolean = runCatching { AppWidgetManager.getInstance(ctx).requestPinAppWidget(component(ctx), null, null) }.getOrDefault(false)

    @Volatile var lastRows: List<WidgetRow>? = null
        private set
    @Volatile var lastUpdate: Instant? = null
        private set

    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Lignes visibles sur le plus grand widget posé (selon sa hauteur), null si aucun widget. */
    fun capacity(ctx: Context): Int? {
        val manager = AppWidgetManager.getInstance(ctx)
        return ids(ctx).maxOfOrNull { id ->
            val minH = manager.getAppWidgetOptions(id)?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 110
            ((minH - 36) / 46).coerceIn(1, MAX_ROWS)
        }
    }

    fun ids(ctx: Context): IntArray = runCatching {
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, StationsWidgetProvider::class.java))
    }.getOrDefault(IntArray(0))

    fun schedule(ctx: Context) {
        runCatching {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<StationsWidgetWorker>(30, TimeUnit.MINUTES).setConstraints(constraints).build(),
            )
        }
    }

    /** Actualisation immédiate (favoris modifiés, widget ajouté) ; ne fait rien sans widget posé. */
    fun refreshNow(ctx: Context) {
        if (ids(ctx).isEmpty()) return
        runCatching {
            WorkManager.getInstance(ctx).enqueueUniqueWork(
                NOW,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<StationsWidgetWorker>().setConstraints(constraints).build(),
            )
        }
    }

    private fun time(t: Instant, zone: ZoneId, now: Instant): String {
        val z = t.atZone(zone)
        return if (z.toLocalDate() == now.atZone(zone).toLocalDate()) z.format(hm) else z.format(dayHm)
    }

    /** Calcule les lignes : mêmes favoris, même ordre et mêmes calculs que l'accueil. */
    suspend fun computeRows(app: HydroScopeApplication, refresh: Boolean): List<WidgetRow> {
        val c = app.container
        val now = Instant.now()
        // Droits : seuls les favoris actifs, et une station en version gratuite (§ 24 et § 30).
        val active = runCatching { c.premium.activeFavoritesNow() }.getOrNull()
        val ids = c.favorites.observe().first().filter { active == null || "s:$it" in active }
        val stations = c.stations.getAll(ids)
        val summaries = stations.map { s ->
            if (refresh) {
                c.observations.refreshRealtime(s.id.code, Quantity.DISCHARGE)
                c.observations.refreshRealtime(s.id.code, Quantity.HEIGHT)
            }
            val zone = Zones.forDepartment(s.departmentCode)
            val since = now.minus(Duration.ofDays(2))
            val q = c.observations.realtime(s.id.code, Quantity.DISCHARGE, since)
            val h = c.observations.realtime(s.id.code, Quantity.HEIGHT, since)
            val main = when {
                q.isNotEmpty() -> SituationCalculator.compute(Quantity.DISCHARGE, q.map { it.toTimePoint() }, emptyList(), now, zone)
                h.isNotEmpty() -> SituationCalculator.compute(Quantity.HEIGHT, h.map { it.toTimePoint() }, emptyList(), now, zone)
                else -> null
            }
            FavoriteSummary(s, main)
        }
        val rows = ArrayList<WidgetRow>()
        groupFavoritesByRiver(summaries).forEach { (river, list) ->
            list.forEach { f ->
                val s = f.station
                val m = f.main
                val latest = m?.latest
                val zone = Zones.forDepartment(s.departmentCode)
                rows += WidgetRow(
                    title = river,
                    subtitle = s.label,
                    value = if (m != null && latest != null) {
                        (m.trend?.main?.direction?.arrow?.let { "$it " } ?: "") + FrenchFormat.value(m.quantity, latest.value) + " " + m.quantity.unit.symbol
                    } else "—",
                    detail = latest?.let { tr("mesure ${time(it.time, zone, now)}", "reading ${time(it.time, zone, now)}") } ?: tr("aucune mesure récente", "no recent measurement"),
                    stationId = s.id.toString(),
                )
            }
        }
        c.envFavorites.observe().first().filter { it.kind == EnvKind.TEMPERATURE && (active == null || "e:${it.key}" in active) }.forEach { f ->
            val st = c.temperature.station(f.code)
            val p = c.temperature.latest(f.code).getOrNull()
            rows += WidgetRow(
                title = st?.coursEau ?: tr("Température de l'eau", "Water temperature"),
                subtitle = st?.libelle?.let { FrenchFormat.placeName(it) } ?: f.code,
                value = p?.let { "${FrenchFormat.number(it.celsius, 1)} °C" } ?: "—",
                detail = p?.let { tr("publiée ${time(it.time, Zones.PARIS, now)}", "published ${time(it.time, Zones.PARIS, now)}") } ?: tr("aucune mesure", "no measurement"),
                stationId = null,
                key = f.key,
            )
        }
        val chosen = WidgetChoice.apply(rows, WidgetChoice.load(app)) { it.key }
        val limit = runCatching { c.premium.entitlementNow().widgetStations }.getOrNull()
        return if (limit != null) chosen.take(limit) else chosen
    }

    /** Dessine tous les widgets posés ; le nombre de lignes dépend de la hauteur de chacun. */
    fun render(ctx: Context, rows: List<WidgetRow>?, updated: Instant?) {
        val manager = AppWidgetManager.getInstance(ctx)
        for (id in ids(ctx)) {
            val minH = manager.getAppWidgetOptions(id)?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 110
            val capacity = ((minH - 36) / 46).coerceIn(1, MAX_ROWS)
            val views = RemoteViews(ctx.packageName, R.layout.widget_stations)
            views.setTextViewText(R.id.widget_updated, updated?.let { tr("à jour ${time(it, Zones.PARIS, Instant.now())}", "updated ${time(it, Zones.PARIS, Instant.now())}") } ?: "")
            views.setOnClickPendingIntent(R.id.widget_root, openApp(ctx, null, 0))
            views.removeAllViews(R.id.widget_rows)
            when {
                rows == null -> {
                    views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                    views.setTextViewText(R.id.widget_empty, tr("Chargement…", "Loading…"))
                }
                rows.isEmpty() -> {
                    views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                    views.setTextViewText(R.id.widget_empty, tr("Ajoutez des stations favorites (étoile) dans HydroScope pour les voir ici.", "Add favourite stations (star) in HydroScope to see them here."))
                }
                else -> {
                    views.setViewVisibility(R.id.widget_empty, View.GONE)
                    rows.take(capacity).forEachIndexed { i, r ->
                        val row = RemoteViews(ctx.packageName, R.layout.widget_station_row)
                        row.setTextViewText(R.id.row_title, r.title)
                        row.setTextViewText(R.id.row_subtitle, r.subtitle)
                        row.setTextViewText(R.id.row_value, r.value)
                        row.setTextViewText(R.id.row_detail, r.detail)
                        row.setOnClickPendingIntent(R.id.row_root, openApp(ctx, r.stationId, i + 1))
                        views.addView(R.id.widget_rows, row)
                    }
                    if (rows.size > capacity) {
                        views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                        views.setTextViewText(R.id.widget_empty, tr("+ ${rows.size - capacity} autre(s) : agrandissez le widget", "+ ${rows.size - capacity} more: enlarge the widget"))
                    }
                }
            }
            runCatching { manager.updateAppWidget(id, views) }
        }
    }

    private fun openApp(ctx: Context, stationId: String?, code: Int): PendingIntent {
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (stationId != null) putExtra(Notifier.EXTRA_STATION, stationId)
        }
        return PendingIntent.getActivity(ctx, 7_000 + code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    internal fun remember(rows: List<WidgetRow>, at: Instant) {
        lastRows = rows
        lastUpdate = at
    }
}

class StationsWidgetWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (StationsWidget.ids(ctx).isEmpty()) return Result.success()
        val app = ctx as? HydroScopeApplication ?: return Result.success()
        // D'abord les données enregistrées (affichage immédiat), puis actualisation réseau.
        runCatching { StationsWidget.computeRows(app, refresh = false) }.getOrNull()?.let {
            StationsWidget.render(ctx, it, StationsWidget.lastUpdate)
        }
        val rows = runCatching { StationsWidget.computeRows(app, refresh = true) }.getOrNull() ?: return Result.retry()
        val now = Instant.now()
        StationsWidget.remember(rows, now)
        StationsWidget.render(ctx, rows, now)
        return Result.success()
    }
}
