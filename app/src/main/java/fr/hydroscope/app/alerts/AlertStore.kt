package fr.hydroscope.app.alerts

import android.content.Context
import fr.hydroscope.core.hydrology.AlertLogic
import fr.hydroscope.core.model.Quantity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** Seuil personnel sur une station. Tout reste sur le téléphone (aucun compte, aucun serveur). */
@Serializable
data class AlertRule(
    val id: String = UUID.randomUUID().toString(),
    /** « fournisseur:code ». */
    val stationId: String,
    val stationName: String,
    /** Nom de [Quantity] : DISCHARGE ou HEIGHT. */
    val quantity: String,
    /** Nom de [AlertLogic.Direction] : ABOVE ou BELOW. */
    val direction: String = AlertLogic.Direction.ABOVE.name,
    val threshold: Double,
    val label: String = "",
    val enabled: Boolean = true,
    /** État lors du dernier contrôle : condition remplie. */
    val active: Boolean = false,
    /** Dernière valeur réellement mesurée lors du contrôle (jamais inventée), avec son instant. */
    val lastValue: Double? = null,
    val lastValueAtEpochSec: Long? = null,
    val lastCheckEpochSec: Long? = null,
    /** Instant (epoch s) du dépassement prévu déjà signalé. */
    val forecastNotifiedEpochSec: Long? = null,
    val createdAtEpochSec: Long = System.currentTimeMillis() / 1000,
) {
    val quantityEnum: Quantity get() = runCatching { Quantity.valueOf(quantity) }.getOrDefault(Quantity.DISCHARGE)
    val directionEnum: AlertLogic.Direction get() = runCatching { AlertLogic.Direction.valueOf(direction) }.getOrDefault(AlertLogic.Direction.ABOVE)
    val stationCode: String get() = stationId.substringAfter(':')
}

/** Stockage des alertes dans un petit fichier JSON privé de l'application. */
class AlertStore(
    context: Context,
    /** Appelé après chaque modification faite par l'utilisateur (planification du contrôle). */
    private val onUserChange: (List<AlertRule>) -> Unit = {},
) {
    private val file = File(context.applicationContext.filesDir, "alerts.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(AlertRule.serializer())
    private val mutex = Mutex()
    private val state = MutableStateFlow<List<AlertRule>>(emptyList())
    private var loaded = false

    private suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            state.value = withContext(Dispatchers.IO) {
                runCatching { if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList() }.getOrDefault(emptyList())
            }
            loaded = true
        }
    }

    fun observe(): Flow<List<AlertRule>> = flow {
        ensureLoaded()
        emitAll(state)
    }

    suspend fun all(): List<AlertRule> {
        ensureLoaded()
        return state.value
    }

    /** Modification atomique (écriture dans un fichier temporaire puis renommage). */
    suspend fun update(transform: (List<AlertRule>) -> List<AlertRule>): List<AlertRule> {
        ensureLoaded()
        return mutex.withLock {
            val next = transform(state.value)
            withContext(Dispatchers.IO) {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(json.encodeToString(serializer, next))
                if (!tmp.renameTo(file)) {
                    file.delete()
                    tmp.renameTo(file)
                }
            }
            state.value = next
            next
        }
    }

    suspend fun add(rule: AlertRule) = onUserChange(update { it + rule })
    suspend fun remove(id: String) = onUserChange(update { list -> list.filterNot { it.id == id } })
    suspend fun setEnabled(id: String, enabled: Boolean) = onUserChange(
        update { list ->
            list.map { if (it.id == id) it.copy(enabled = enabled, active = if (enabled) it.active else false, forecastNotifiedEpochSec = null) else it }
        },
    )
}
