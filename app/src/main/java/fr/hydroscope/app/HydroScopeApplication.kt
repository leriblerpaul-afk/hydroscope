package fr.hydroscope.app

import android.app.Application
import fr.hydroscope.core.data.ReferentialSyncWorker
import fr.hydroscope.core.data.RepositoryProvider
import fr.hydroscope.core.data.StationRepository

class HydroScopeApplication : Application(), RepositoryProvider {
    lateinit var container: AppContainer
        private set

    override val stationRepository: StationRepository get() = container.stations

    override fun onCreate() {
        super.onCreate()
        CrashRecorder.install(this)
        container = AppContainer(this)
        ReferentialSyncWorker.schedule(this)
    }
}
