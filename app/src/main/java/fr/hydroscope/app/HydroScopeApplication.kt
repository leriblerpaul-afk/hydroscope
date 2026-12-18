package fr.hydroscope.app

import android.app.Application
import fr.hydroscope.app.alerts.AlertWorker
import fr.hydroscope.app.alerts.Notifier
import fr.hydroscope.core.data.ReferentialSyncWorker
import fr.hydroscope.core.data.RepositoryProvider
import fr.hydroscope.core.data.StationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import fr.hydroscope.app.widget.StationsWidget

open class HydroScopeApplication : Application(), RepositoryProvider {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var container: AppContainer
        private set

    override val stationRepository: StationRepository get() = container.stations

    override fun onCreate() {
        super.onCreate()
        CrashRecorder.install(this)
        container = AppContainer(this)
        // Ne jamais empêcher l'application de démarrer si la planification échoue
        // (WorkManager peut ne pas être encore initialisé, notamment sous Robolectric).
        appScope.launch { runCatching { ReferentialSyncWorker.schedule(this@HydroScopeApplication) } }
        // Langue choisie dans Réglages : appliquée avant tout texte (notifications, widget, écrans).
        runCatching { container.look.language }
        runCatching { Notifier.createChannels(this) }
        // Restauration automatique de l'abonnement au démarrage (et à chaque retour au premier plan).
        runCatching { container.premium.refresh(force = true) }
        appScope.launch { runCatching { AlertWorker.sync(this@HydroScopeApplication, container.alerts.all()) } }
        // Widget : redessiné dès que les favoris changent (rien n'est fait sans widget posé).
        appScope.launch {
            runCatching {
                combine(container.favorites.observe(), container.envFavorites.observe()) { a, b -> a to b }
                    .distinctUntilChanged()
                    .collect { StationsWidget.refreshNow(this@HydroScopeApplication) }
            }
        }
    }
}
