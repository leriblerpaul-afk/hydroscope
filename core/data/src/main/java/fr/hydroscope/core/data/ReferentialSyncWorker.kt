package fr.hydroscope.core.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Fournit les dépendances aux tâches de fond (implémenté par l'Application). */
interface RepositoryProvider {
    val stationRepository: StationRepository
}

/**
 * Synchronisation hebdomadaire du référentiel national, sur réseau disponible et batterie
 * suffisante. Android peut différer l'exécution : aucune périodicité n'est garantie.
 */
class ReferentialSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val provider = applicationContext as? RepositoryProvider ?: return Result.failure()
        return provider.stationRepository.syncReferential(force = false).fold(
            onSuccess = { Result.success() },
            onFailure = { if (runAttemptCount < 3) Result.retry() else Result.failure() },
        )
    }

    companion object {
        private const val NAME = "referential-sync"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ReferentialSyncWorker>(7, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
