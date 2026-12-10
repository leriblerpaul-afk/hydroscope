package fr.hydroscope.app

import android.app.Application
import fr.hydroscope.core.data.ReferentialSyncWorker
import fr.hydroscope.core.data.RepositoryProvider
import fr.hydroscope.core.data.StationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HydroScopeApplication : Application(), RepositoryProvider {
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
    }
}
