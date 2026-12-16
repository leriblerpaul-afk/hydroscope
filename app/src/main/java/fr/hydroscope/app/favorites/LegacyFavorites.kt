package fr.hydroscope.app.favorites

import android.content.Context
import fr.hydroscope.app.env.EnvFavorite
import fr.hydroscope.core.data.FavoritesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/** Préfixe des nappes suivies dans le stockage commun des favoris. */
const val NAPPE_PREFIX = "nappe:"

/**
 * Import unique des anciens fichiers de favoris (versions antérieures à la 1.0) dans le stockage
 * commun : nappes suivies (piezo/suivis.json) puis température, assecs et qualité (env/favoris.json),
 * dans leur ordre d'origine, après les stations. Les anciens fichiers sont conservés tels quels
 * (copie de secours) ; l'import n'est fait qu'une fois. Aucun favori n'est perdu ni dupliqué.
 */
class LegacyFavoritesImport(context: Context, private val favorites: FavoritesRepository) {
    private val files = context.applicationContext.filesDir
    private val prefs = context.applicationContext.getSharedPreferences("favoris_unifies", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    @Volatile private var done = false

    suspend fun ensure() {
        if (done) return
        mutex.withLock {
            if (done) return
            if (!prefs.getBoolean(KEY_DONE, false)) {
                val keys = withContext(Dispatchers.IO) {
                    keysFrom(read(File(files, "piezo/suivis.json")), read(File(files, "env/favoris.json")))
                }
                val existing = favorites.keys().toSet()
                keys.filter { it !in existing }.forEach { favorites.addKey(it) }
                prefs.edit().putBoolean(KEY_DONE, true).apply()
            }
            done = true
        }
    }

    private fun read(f: File): String? = runCatching { if (f.exists()) f.readText() else null }.getOrNull()

    companion object {
        private const val KEY_DONE = "import_fait"
        private val json = Json { ignoreUnknownKeys = true }

        /** Clés à importer : nappes (« nappe:CODE_BSS ») puis favoris environnement ; fichier illisible = rien. */
        fun keysFrom(piezoJson: String?, envJson: String?): List<String> {
            fun list(s: String?): List<String> =
                s?.let { runCatching { json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull() }.orEmpty()
            val nappes = list(piezoJson).filter { it.isNotBlank() }.map { NAPPE_PREFIX + it }
            val env = list(envJson).filter { EnvFavorite.parse(it) != null }
            return (nappes + env).distinct()
        }
    }
}
