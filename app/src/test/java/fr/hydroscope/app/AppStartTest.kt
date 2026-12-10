package fr.hydroscope.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Lancement réel de l'application (Robolectric), avec les vrais services Hub'Eau et Vigicrues.
 * Échoue si un plantage est enregistré, y compris dans un fil d'arrière-plan (cas du 10/12/2026 :
 * exception dans le fil OkHttp, invisible sans cette vérification).
 * Captures d'écran si SCREENSHOTS désigne un dossier (CI).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AppStartTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val outDir = System.getenv("SCREENSHOTS")?.takeIf { it.isNotBlank() }

    @After fun noCrashRecorded() {
        assertNull("Plantage enregistré pendant le test", CrashRecorder.pending(rule.activity.applicationContext))
    }

    private fun shot(name: String) {
        val dir = outDir ?: return
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun hasAny(vararg texts: String) = texts.any { t ->
        rule.onAllNodesWithText(t, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitAny(vararg texts: String, timeoutMs: Long = 30_000) = rule.waitUntil(timeoutMs) { hasAny(*texts) }

    private fun tryWaitAny(vararg texts: String, timeoutMs: Long): Boolean =
        runCatching { waitAny(*texts, timeoutMs = timeoutMs) }.isSuccess

    @Test fun startsAndShowsMainTabs() {
        waitAny("Mes stations")
        // Requête Vigicrues réelle : succès (source affichée) ou échec signalé, mais jamais de plantage.
        waitAny("Source : Vigicrues", "Vigilance indisponible", "n'a pas pu", timeoutMs = 120_000)
        shot("01_accueil")

        rule.onAllNodesWithText("Explorer").onFirst().performClick()
        waitAny("Modules")
        shot("02_explorer")

        rule.onAllNodesWithText("Réglages").onFirst().performClick()
        waitAny("Niveau de lecture")
        shot("03_reglages")
    }

    /** Parcours complet : référentiel national, recherche par code, fiche station. */
    @Test fun searchAndOpenStation() {
        waitAny("Mes stations")
        rule.onAllNodesWithContentDescription("Rechercher une station").onFirst().performClick()
        rule.onNode(hasSetTextAction()).performTextInput("U263401001")
        val found = tryWaitAny("Code U263401001", timeoutMs = 240_000)
        shot("04_recherche")
        assumeTrue("Référentiel Hub'Eau indisponible pendant le test", found)

        rule.onAllNodesWithText("Code U263401001", useUnmergedTree = true).onFirst().performClick()
        waitAny("Situation actuelle")
        // Fin de la récupération temps réel : valeur affichée, ou absence/erreur explicitement signalée.
        waitAny("Dernière mesure", "indisponibles pour le moment", "Aucune mesure récente", timeoutMs = 120_000)
        println("[parcours] mesure temps réel affichée : ${hasAny("Dernière mesure")}")
        Thread.sleep(2_000)
        shot("05_fiche_station")

        // Les sections hors écran ne sont composées qu'une fois amenées à l'écran (liste paresseuse).
        val scroller = rule.onAllNodes(hasScrollToNodeAction()).onFirst()
        scroller.performScrollToNode(hasText("Crues et prévisions officielles"))
        waitAny("Crues historiques", "aucune prévision", "Vigicrues momentanément", "ne bénéficie", timeoutMs = 120_000)
        shot("06_fiche_crues")
        runCatching {
            scroller.performScrollToNode(hasText("Évolution récente"))
            shot("07_fiche_graphique")
        }.onFailure { println("[parcours] défilement graphique impossible : $it") }
        runCatching {
            scroller.performScrollToNode(hasText("Historique des débits journaliers"))
            rule.onAllNodesWithText("Historique des débits journaliers").onFirst().performClick()
            waitAny("Chronique disponible", "Aucun débit moyen", "n'a pas pu être actualisé", timeoutMs = 180_000)
            scroller.performScrollToNode(hasText("Toute la chronique"))
            shot("08_fiche_historique")
        }.onFailure { println("[parcours] historique : $it") }
    }
}
