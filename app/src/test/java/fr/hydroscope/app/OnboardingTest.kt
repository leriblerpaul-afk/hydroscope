package fr.hydroscope.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.printToString
import fr.hydroscope.app.feature.onboarding.Onboarding
import fr.hydroscope.app.review.ReviewPrompt
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

/** Présentation au premier lancement : trois écrans, puis l'accueil ; jamais revue ensuite. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnboardingTest {
    private val enable = object : ExternalResource() {
        override fun before() { Onboarding.enabledOverride = true }
        override fun after() { Onboarding.enabledOverride = null }
    }
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val chain: RuleChain = RuleChain.outerRule(enable).around(compose)

    private fun has(t: String) = compose.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(t: String) = compose.waitUntil(30_000) { has(t) }
    private fun click(t: String) = compose.onAllNodesWithText(t).onFirst().performClick()

    @Test fun threeScreensThenHome() {
        waitFor("L'eau en France, en direct")
        click("Suivant")
        waitFor("Suivez vos rivières")
        click("Suivant")
        waitFor("À votre niveau")
        assertTrue(has("Grand public") && has("Expert"))
        waitFor("Commencer") // fin du défilement vers le dernier écran
        click("Commencer")
        runCatching { waitFor("Mes stations") }.onFailure {
            compose.onRoot().printToLog("presentation")
            println(compose.onRoot().printToString())
            throw it
        }
        assertFalse("Présentation toujours affichée", has("Suivant"))
        assertFalse(Onboarding.shouldShow(compose.activity))
    }

    @Test fun reviewIsAskedRarely() {
        val t0 = Instant.parse("2026-12-01T08:00:00Z")
        assertFalse(ReviewPrompt.shouldAsk(opens = 2, firstOpen = t0, lastAsked = null, now = t0.plus(Duration.ofDays(10))))
        assertFalse(ReviewPrompt.shouldAsk(opens = 10, firstOpen = t0, lastAsked = null, now = t0.plus(Duration.ofDays(1))))
        assertTrue(ReviewPrompt.shouldAsk(opens = 10, firstOpen = t0, lastAsked = null, now = t0.plus(Duration.ofDays(4))))
        assertFalse(ReviewPrompt.shouldAsk(opens = 10, firstOpen = t0, lastAsked = t0.plus(Duration.ofDays(4)), now = t0.plus(Duration.ofDays(30))))
    }
}
