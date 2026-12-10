package fr.hydroscope.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Démarrage réel de l'application (Robolectric) : l'accueil doit s'afficher sans plantage,
 * puis les onglets principaux. Captures d'écran si SCREENSHOTS désigne un dossier (CI).
 * Les appels réseau éventuels partent vers les vrais services ; le test ne dépend pas de leur réponse.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AppStartTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val outDir = System.getenv("SCREENSHOTS")?.takeIf { it.isNotBlank() }

    private fun shot(name: String) {
        val dir = outDir ?: return
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitText(text: String, timeoutMs: Long = 30_000) {
        rule.waitUntil(timeoutMs) {
            rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun startsAndShowsMainTabs() {
        waitText("Mes stations")
        waitText("Vigilance crues officielle")
        Thread.sleep(5_000)
        shot("01_accueil")

        rule.onAllNodesWithText("Explorer").onFirst().performClick()
        waitText("Modules")
        shot("02_explorer")

        rule.onAllNodesWithText("Réglages").onFirst().performClick()
        waitText("Niveau de lecture")
        shot("03_reglages")
    }
}
