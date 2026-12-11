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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Nouveautés en test (visibles dans la version « perso » ; activées ici par [Labs.override]) :
 * onglet Analyses d'une station réelle (la Loue à Champagne-sur-Loue).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LabsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val outDir = System.getenv("SCREENSHOTS")?.takeIf { it.isNotBlank() }

    @After fun noCrashRecorded() {
        Labs.override = null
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

    private fun scrollTo(text: String) {
        rule.onAllNodesWithText(text, substring = true).onFirst().performScrollTo()
    }

    private fun clickText(text: String) = rule.onAllNodesWithText(text).onFirst().performClick()

    @Test fun analysesTab() {
        Labs.override = true
        waitAny("Mes stations")
        rule.onAllNodesWithContentDescription("Rechercher une station").onFirst().performClick()
        rule.onNode(hasSetTextAction()).performTextInput("U263401001")
        val found = tryWaitAny("Code U263401001", timeoutMs = 240_000)
        assumeTrue("Référentiel Hub'Eau indisponible pendant le test", found)
        rule.onAllNodesWithText("Code U263401001", useUnmergedTree = true).onFirst().performClick()
        waitAny("En ce moment", timeoutMs = 180_000)
        rule.onAllNodesWithContentDescription("Mode grand public actif, passer en mode expert").onFirst().performClick()
        waitAny("Analyses")
        clickText("Analyses")
        waitAny("Comparaison interannuelle", "Chronique impossible", "ne publie pas", timeoutMs = 300_000)
        Thread.sleep(1_000)
        shot("L1_analyses_interannuel")
        assertTrue("Comparaison interannuelle absente", hasAny("Comparaison interannuelle"))
        scrollTo("Années remarquables")
        shot("L2_analyses_annees")
        // Ajoute l'année la plus sèche au graphique.
        rule.onAllNodesWithText("Plus sèche", substring = true).onFirst().performClick()
        scrollTo("Comparaison interannuelle")
        shot("L3_analyses_annee_seche")

        // Seuils : médiane de la chronique, puis étiage sur l'été.
        scrollTo("Seuils et épisodes")
        rule.onAllNodesWithText("Médiane : ", substring = true).onFirst().performScrollTo().performClick()
        waitAny("Nombre d'épisodes", timeoutMs = 60_000)
        scrollTo("Nombre d'épisodes")
        shot("L4_seuil_mediane")
        scrollTo("du seuil, par année")
        shot("L5_seuil_par_annee")
        rule.onAllNodesWithText("En dessous (étiage)").onFirst().performScrollTo().performClick()
        waitAny("Déficit total", "Nombre d'épisodes", timeoutMs = 60_000)
        scrollTo("Étiages les plus marqués")
        shot("L6_etiages")

        // Calendrier : une année jour par jour, puis toutes les années par mois.
        scrollTo("Calendrier hydrologique")
        scrollTo("Une année, jour par jour")
        shot("L7_calendrier_annee")
        rule.onAllNodesWithText("Toutes les années, par mois").onFirst().performScrollTo().performClick()
        scrollTo("Mois classé selon")
        shot("L8_calendrier_mois")
    }
}
