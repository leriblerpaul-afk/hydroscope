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
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.semantics.getOrNull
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
 * Onglet Analyses (Premium) d'une station réelle (la Loue à Champagne-sur-Loue) : présentation
 * en version gratuite, puis outils après un abonnement simulé par le faux Google Play des tests.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = fr.hydroscope.app.premium.FakeBillingApplication::class)
class AnalysesTest {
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

    private fun scrollTo(text: String) {
        rule.onAllNodesWithText(text, substring = true).onFirst().performScrollTo()
    }

    private fun clickText(text: String) = rule.onAllNodesWithText(text).onFirst().performClick()

    @Test fun analysesTab() {
        waitAny("Mes stations")
        rule.onAllNodesWithContentDescription("Rechercher une station").onFirst().performClick()
        rule.onNode(hasSetTextAction()).performTextInput("U263401001")
        val found = tryWaitAny("Code U263401001", timeoutMs = 240_000)
        assumeTrue("Référentiel Hub'Eau indisponible pendant le test", found)
        rule.onAllNodesWithText("Code U263401001", useUnmergedTree = true).onFirst().performClick()
        waitAny("En ce moment", timeoutMs = 180_000)
        // Comparateur : une autre station réelle de la Loue mise en favori (référentiel Hub'Eau).
        val c = (org.robolectric.RuntimeEnvironment.getApplication() as HydroScopeApplication).container
        val other = kotlinx.coroutines.runBlocking {
            // Première station de la Loue (hors celle affichée) qui publie réellement des débits journaliers.
            c.stations.search("Loue").filter { it.id.code != "U263401001" && it.id.code.startsWith("U26") }.take(6)
                .firstOrNull { st ->
                    c.stats.compute(st).isSuccess &&
                        c.observations.elab(c.stats.dischargeEntity(st), fr.hydroscope.data.hubeau.ElabQuantity.QMNJ).isNotEmpty()
                }
                ?.also { c.favorites.add(it.id) }
        }
        println("[labs] station comparée : ${other?.id} ${other?.label}")
        rule.onAllNodesWithContentDescription("Mode grand public actif, passer en mode expert").onFirst().performClick()
        waitAny("Analyses")
        clickText("Analyses")
        waitAny("Réservés à HydroScope Premium", timeoutMs = 30_000)
        shot("L0_analyses_free")
        fr.hydroscope.app.premium.FakeBillingGateway.current!!.snapshot.value = fr.hydroscope.app.premium.PlaySnapshot(
            fr.hydroscope.core.model.premium.SubscriptionState.Active("yearly", true, java.time.Instant.now()), null, java.time.Instant.now(),
        )
        waitAny("Comparaison interannuelle", "Chronique impossible", "ne publie pas", timeoutMs = 300_000)
        Thread.sleep(1_000)
        shot("L1_analyses_interannuel")
        // Infobulle aux bords du graphique (plantage du 11/12/2026 : infobulle plus large que le graphique).
        listOf(0.02f, 0.5f, 0.98f).forEach { fx ->
            rule.onAllNodesWithContentDescription("Débits de l'année comparés aux années passées").onFirst()
                .performTouchInput { click(androidx.compose.ui.geometry.Offset(width * fx, height / 2f)) }
            rule.waitForIdle()
        }
        shot("L1b_infobulle")
        assertTrue("Comparaison interannuelle absente", hasAny("Comparaison interannuelle"))
        scrollTo("Années remarquables")
        shot("L2_analyses_annees")
        // Ajoute l'année la plus sèche au graphique.
        rule.onAllNodesWithText("Plus sèche", substring = true).onFirst().performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        scrollTo("Comparaison interannuelle")
        shot("L3_analyses_annee_seche")

        // Seuils : médiane de la chronique, puis étiage sur l'été.
        scrollTo("Seuils et épisodes")
        val chips = rule.onAllNodesWithText("Médiane : ", substring = true).fetchSemanticsNodes()
        println("[labs] puces médiane trouvées : ${chips.size} ${chips.map { it.config }}")
        rule.onAllNodesWithText("Médiane : ", substring = true).onFirst().performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitForIdle()
        if (!tryWaitAny("Nombre d'épisodes", "Aucun jour mesuré", timeoutMs = 60_000)) {
            shot("L4_echec_seuil")
            val texts = rule.onAllNodes(androidx.compose.ui.test.hasText("", substring = true), useUnmergedTree = true)
                .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString() }
            println("[labs] textes à l'écran : " + texts.filter { "eui" in it || "édiane" in it || "Calculer" in it || "Période" in it }.joinToString(" | "))
            error("Résultat de l'analyse de seuil absent")
        }
        scrollTo("Nombre d'épisodes")
        shot("L4_seuil_mediane")
        scrollTo("du seuil, par année")
        shot("L5_seuil_par_annee")
        rule.onAllNodesWithText("En dessous (étiage)").onFirst().performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitAny("Déficit total", timeoutMs = 60_000)
        scrollTo("Étiages les plus marqués")
        shot("L6_etiages")

        // Calendrier : une année jour par jour, puis toutes les années par mois.
        scrollTo("Calendrier hydrologique")
        scrollTo("Une année, jour par jour")
        shot("L7_calendrier_annee")
        rule.onAllNodesWithText("Toutes les années, par mois").onFirst().performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        scrollTo("Mois classé selon")
        shot("L8_calendrier_mois")

        if (other != null) {
            scrollTo("Comparer avec d'autres stations")
            rule.onAllNodesWithText(other.label.take(40), substring = true).onFirst().performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            waitAny("Décalage temporel", "Chronique impossible à télécharger", "Pas de débits journaliers", timeoutMs = 300_000)
            Thread.sleep(1_000)
            val msgs = listOf("Décalage temporel", "Chronique impossible à télécharger", "Pas de débits journaliers", "Téléchargement de").filter { hasAny(it) }
            println("[labs] comparateur : $msgs")
            scrollTo("Comparer avec d'autres stations")
            shot("L9_comparateur")
            assertTrue("Comparateur : $msgs", hasAny("Décalage temporel"))
            scrollTo("Décalage temporel")
            shot("L10_decalage")
        }
    }
}
