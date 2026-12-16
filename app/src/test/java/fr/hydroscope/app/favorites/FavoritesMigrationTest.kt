package fr.hydroscope.app.favorites

import fr.hydroscope.app.HydroScopeApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Mise à jour depuis une ancienne version : les favoris des anciens fichiers rejoignent le stockage commun. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FavoritesMigrationTest {
    @Test fun importsOldFilesOnceWithoutDuplicates() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as HydroScopeApplication
        // L'import lancé au démarrage de l'appli (fichiers encore absents) doit être terminé avant de
        // préparer les anciens fichiers, sinon il marquerait l'import comme fait pendant le test.
        app.container.legacyFavorites.ensure()
        val piezoFile = File(app.filesDir, "piezo/suivis.json").apply { parentFile?.mkdirs(); writeText("""["BSS1","BSS2"]""") }
        val envFile = File(app.filesDir, "env/favoris.json").apply { parentFile?.mkdirs(); writeText("""["temperature:T1"]""") }
        app.getSharedPreferences("favoris_unifies", 0).edit().clear().commit()
        val fav = app.container.favorites
        fav.addKey("nappe:BSS1") // déjà présent : pas de doublon

        LegacyFavoritesImport(app, fav).ensure()
        assertEquals(listOf("nappe:BSS1", "nappe:BSS2", "temperature:T1"), fav.keys())
        assertEquals(listOf("BSS1", "BSS2"), app.container.piezo.observeFollowed().first())
        assertEquals(listOf("T1"), app.container.envFavorites.observe().first().map { it.code })
        // Les stations ne voient que les stations.
        assertEquals(emptyList<Any>(), fav.all())

        // Import unique : un ancien fichier modifié ensuite n'est pas relu ; les fichiers restent en copie.
        envFile.writeText("""["temperature:T2"]""")
        LegacyFavoritesImport(app, fav).ensure()
        assertEquals(3, fav.keys().size)
        assertEquals(true, piezoFile.exists())

        // Retrait d'une nappe : seule sa clé disparaît.
        app.container.piezo.setFollowed("BSS1", false)
        assertEquals(listOf("nappe:BSS2", "temperature:T1"), fav.keys())
    }
}
