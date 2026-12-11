package fr.hydroscope.app.favorites

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Dossiers de favoris (feuille de route V1.1) : noms dans l'ordre choisi, et dossier de chaque station. */
@Serializable
data class Folders(
    val names: List<String> = emptyList(),
    /** Clé de station (StationId.toString()) → nom du dossier. */
    val assign: Map<String, String> = emptyMap(),
) {
    fun create(name: String): Folders {
        val n = name.trim()
        return if (n.isEmpty() || names.any { it.equals(n, ignoreCase = true) }) this else copy(names = names + n)
    }

    fun rename(old: String, new: String): Folders {
        val n = new.trim()
        if (n.isEmpty() || old !in names || names.any { it.equals(n, ignoreCase = true) && it != old }) return this
        return copy(names = names.map { if (it == old) n else it }, assign = assign.mapValues { (_, f) -> if (f == old) n else f })
    }

    /** Supprime le dossier : ses stations restent en favoris, sans dossier. */
    fun delete(name: String): Folders = copy(names = names - name, assign = assign.filterValues { it != name })

    fun move(station: String, folder: String?): Folders =
        if (folder == null || folder !in names) copy(assign = assign - station) else copy(assign = assign + (station to folder))

    fun folderOf(station: String): String? = assign[station]?.takeIf { it in names }
}

/** Stockage local (fichier de l'application, jamais envoyé ailleurs). */
class FavoriteFolders(context: Context) {
    private val file = File(context.applicationContext.filesDir, "favoris/dossiers.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow<Folders?>(null)
    private val lock = Mutex()

    private suspend fun load(): Folders {
        state.value?.let { return it }
        val f = withContext(Dispatchers.IO) {
            runCatching { if (file.exists()) json.decodeFromString(Folders.serializer(), file.readText()) else Folders() }.getOrDefault(Folders())
        }
        state.compareAndSet(null, f)
        return state.value ?: f
    }

    fun observe(): Flow<Folders> = flow {
        load()
        emitAll(state.filterNotNull())
    }

    suspend fun edit(change: (Folders) -> Folders) = lock.withLock {
        val next = change(load())
        state.value = next
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(Folders.serializer(), next))
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }
}
