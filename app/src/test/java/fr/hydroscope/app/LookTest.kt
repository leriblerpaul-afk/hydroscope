package fr.hydroscope.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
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
 * Apparence : groupes de favoris repliables, réglages « Apparence » (couleurs du fond d'écran,
 * animations), panneau « Fond de carte et calques », animations actives sans plantage.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LookTest {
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
    private fun waitFor(t: String, ms: Long = 30_000) = rule.waitUntil(ms) { has(t) }
    private fun tap(t: String) = rule.onAllNodesWithText(t, substring = true).onFirst()
        .performScrollTo().performSemanticsAction(SemanticsActions.OnClick)

    private fun clickLabel(l: String) = androidx.compose.ui.test.SemanticsMatcher("clic « $l »") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == l
    }

    /** Liste verticale de l'accueil (les onglets que l'on glisse sont, eux, une liste horizontale). */
    private val homeList = androidx.compose.ui.test.hasScrollToNodeAction() and
        androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)

    /**
     * Amène à l'écran un élément de l'accueil. Liste paresseuse : hors de l'écran, il n'existe pas. Or la position
     * de la liste est retenue d'un écran à l'autre, et les jours de crue la carte « Vigilance crues » (jusqu'à
     * 6 tronçons) s'allonge au chargement et pousse la suite vers le bas.
     */
    private fun reveal(m: androidx.compose.ui.test.SemanticsMatcher) =
        runCatching { rule.onAllNodes(homeList).onFirst().performScrollToNode(m) }.isSuccess

    /** Amène l'élément à l'écran et le touche, une seule fois ; réessaie si la liste a bougé entre les deux. */
    private fun revealAndClick(m: androidx.compose.ui.test.SemanticsMatcher, ms: Long = 30_000) = rule.waitUntil(ms) {
        reveal(m) && runCatching { rule.onAllNodes(m).onFirst().performSemanticsAction(SemanticsActions.OnClick) }.isSuccess
    }

    @Test fun lookAndLayout() {
        waitFor("Mes stations")
        val c = (org.robolectric.RuntimeEnvironment.getApplication() as HydroScopeApplication).container
        // Le référentiel des stations se télécharge au premier lancement : on l'attend.
        kotlinx.coroutines.runBlocking { runCatching { c.stations.syncReferential(force = false) } }
        val added = kotlinx.coroutines.runBlocking {
            val loue = runCatching { c.stations.search("Loue").filter { it.id.code.startsWith("U26") }.take(3) }.getOrDefault(emptyList())
            val doubs = runCatching { c.stations.search("Doubs").filter { it.id.code.startsWith("U2") && !it.id.code.startsWith("U26") }.take(2) }.getOrDefault(emptyList())
            (loue + doubs).onEach { c.favorites.add(it.id) }
        }
        assumeTrue("Référentiel Hub'Eau indisponible pendant le test", added.isNotEmpty())
        rule.waitUntil(120_000) { reveal(clickLabel("Replier")) }
        Thread.sleep(1_000)
        shot("M1_accueil_groupes")
        // Replie le premier groupe : ses cartes disparaissent, le titre reste.
        revealAndClick(clickLabel("Replier"))
        rule.waitForIdle()
        assertTrue("Groupe non replié", reveal(clickLabel("Déplier")))
        shot("M2_accueil_groupe_replie")
        revealAndClick(clickLabel("Déplier"))
        rule.waitForIdle()

        // Réglages : carte « Apparence ».
        rule.onAllNodesWithText("Explorer").onFirst().performClick()
        waitFor("Aide et contact")
        // Liste paresseuse : amener « Réglages » à l'écran avant de le toucher.
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onFirst()
            .performScrollToNode(androidx.compose.ui.test.hasText("Réglages"))
        rule.onAllNodesWithText("Réglages").onFirst().performClick()
        waitFor("Apparence")
        rule.onAllNodesWithText("Apparence").onFirst().performScrollTo()
        shot("M3_reglages_apparence")
        assertTrue(has("Couleurs du fond d'écran") && has("Animations"))
        tap("Couleurs du fond d'écran")
        rule.waitForIdle()
        shot("M4_couleurs_fond_ecran")
        tap("Couleurs du fond d'écran") // retour à la palette HydroScope

        // Carte : bouton « Calques » et panneau des fonds de carte.
        rule.onAllNodesWithText("Carte").onFirst().performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Fond de carte et calques")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Fond de carte et calques")).onFirst().performClick()
        waitFor("Fond de carte")
        Thread.sleep(800)
        shot("M6_carte_calques")
        rule.onAllNodesWithText("Photo").onFirst().performClick()
        rule.waitForIdle()
        assertTrue("Choix du fond non mémorisé", c.look.baseLayer == "PHOTO")
        shot("M7_carte_photo_choisie")
        // Retour puis réouverture de la carte : le fond « Photo » doit être retenu.
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        rule.onAllNodesWithText("Carte").onFirst().performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Zoomer")).fetchSemanticsNodes().isNotEmpty()
        }
        // Zoom rapide très près puis retour (bug du 13/12/2026 : fond de carte disparu pour de bon).
        val photo = fr.hydroscope.app.feature.map.BaseLayer.PHOTO.layer
        fun tilesIn() = fr.hydroscope.app.feature.map.IgnTiles.countFor(photo).first
        fun zoomBtn(d: String, n: Int) = repeat(n) {
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(d)).onFirst().performClick()
            rule.mainClock.advanceTimeBy(50)
        }
        zoomBtn("Zoomer", 12)
        Thread.sleep(500)
        zoomBtn("Dézoomer", 6)
        val before = tilesIn()
        val ok = runCatching { rule.waitUntil(60_000) { rule.waitForIdle(); tilesIn() > before } }.isSuccess
        println("[carte] tuiles photo avant=$before après=${tilesIn()} erreur=${fr.hydroscope.app.feature.map.IgnTiles.lastError}")
        Thread.sleep(2_000)
        shot("M8_carte_photo_apres_zoom")
        assertTrue("Fond de carte jamais rechargé après un zoom rapide", ok || fr.hydroscope.app.feature.map.IgnTiles.loaded == 0)

        // Fiche station animée (débit qui défile, courbe qui se dessine).
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        rule.onAllNodesWithText("Accueil").onFirst().performClick()
        rule.waitUntil(30_000) { reveal(androidx.compose.ui.test.hasText("Mes stations", substring = true)) }
        val card = androidx.compose.ui.test.hasText(added.first().label, substring = true) and androidx.compose.ui.test.hasClickAction()
        if (reveal(card)) {
            revealAndClick(card)
            if (runCatching { waitFor("En ce moment", 120_000) }.isSuccess) {
                Thread.sleep(1_500)
                shot("M5_station_animee")
            }
        }
    }
}
