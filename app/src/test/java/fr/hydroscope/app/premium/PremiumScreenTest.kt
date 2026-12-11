package fr.hydroscope.app.premium

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import fr.hydroscope.app.CrashRecorder
import fr.hydroscope.app.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Écran Premium et statut d'abonnement, avec un faux Google Play (prix fictifs de test). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = FakeBillingApplication::class)
class PremiumScreenTest {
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

    private fun has(t: String) = rule.onAllNodesWithText(t, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(t: String, ms: Long = 20_000) = rule.waitUntil(ms) { has(t) }
    private fun click(t: String) = rule.onAllNodesWithText(t, substring = true).onFirst().performClick()
    /** Fait défiler la liste jusqu'au texte (les éléments hors écran d'une liste ne sont pas composés). */
    private fun reveal(t: String) {
        rule.waitUntil(20_000) { rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(t, substring = true))
    }
    private fun scrollTo(t: String) = rule.onAllNodesWithText(t, substring = true).onFirst().performScrollTo()

    @Test fun premiumScreenAndSubscriptionStatus() {
        waitFor("Mes stations", 30_000)
        click("Explorer")
        reveal("HydroScope Premium")
        waitFor("HydroScope Premium")
        click("HydroScope Premium")
        waitFor("Comprenez l'eau")
        shot("40_premium_haut")
        scrollTo("Offre annuelle")
        waitFor("5,99 €/an")
        assertTrue("économie calculée d'après les prix Google Play", has("Près de 50 % d'économie"))
        assertTrue(has("Essayer gratuitement 7 jours"))
        assertTrue(has("0,99 €/mois"))
        shot("41_premium_offres")
        scrollTo("Continuer gratuitement")
        assertTrue(has("Restaurer mes achats"))
        shot("42_premium_bas")

        // Statut gratuit dans les réglages.
        rule.activity.onBackPressedDispatcher.let { rule.runOnUiThread { it.onBackPressed() } }
        reveal("Réglages")
        waitFor("Réglages")
        click("Réglages")
        waitFor("Offre actuelle : HydroScope Free")
        assertTrue(has("Favoris : 0 sur 5"))
        shot("43_reglages_free")

        // Achat (faux Google Play) : les droits suivent l'état renvoyé.
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        reveal("HydroScope Premium")
        click("HydroScope Premium")
        waitFor("Offre annuelle")
        scrollTo("Essayer gratuitement 7 jours")
        click("Essayer gratuitement 7 jours")
        waitFor("Merci ! HydroScope Premium est activé.")
        assertEquals(1, FakeBillingGateway.current?.purchases)
        waitFor("Votre formule actuelle")
        scrollTo("Votre formule actuelle")
        assertTrue("formule mémorisée après achat", has("Passer à l'offre mensuelle"))
        shot("44_premium_actif")
    }
}
