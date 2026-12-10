package fr.hydroscope.app

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import fr.hydroscope.app.feature.env.OndeScreen
import fr.hydroscope.app.feature.env.TemperatureScreen
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.core.designsystem.HydroScopeTheme
import fr.hydroscope.core.hydrology.OndeStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Fiches « température de l'eau » et « observations ONDE » avec les vrais services Hub'Eau
 * (les points de la carte ne se touchent pas facilement en test). Captures si SCREENSHOTS est défini.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class EnvScreensTest {
    @get:Rule val rule = createComposeRule()
    private val outDir = System.getenv("SCREENSHOTS")?.takeIf { it.isNotBlank() }
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as HydroScopeApplication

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

    private fun tryWaitAny(vararg texts: String, timeoutMs: Long) = runCatching { rule.waitUntil(timeoutMs) { hasAny(*texts) } }.isSuccess

    @Test fun temperature() {
        // Station en service choisie au moment du test (la plus récemment publiée) ; à défaut,
        // Cusancin à Baume-les-Dames (06462950), sans mesure depuis plus d'un an le 10/12/2026.
        val active = runBlocking { app.container.temperature.active() }
        println("[env] température en service : ${active.getOrNull()?.size} ${active.exceptionOrNull() ?: ""}")
        val code = active.getOrNull()?.maxByOrNull { it.lastDay }?.code ?: "06462950"
        println("[env] température station choisie : $code")
        rule.setContent {
            CompositionLocalProvider(LocalAppContainer provides app.container) {
                HydroScopeTheme(darkTheme = false) { TemperatureScreen(code = code, onBack = {}) }
            }
        }
        tryWaitAny("Dernière mesure publiée", "Aucune mesure publiée", "indisponibles", timeoutMs = 180_000)
        Thread.sleep(1_000)
        shot("27_temperature")
        if (hasAny("Année ")) {
            runCatching { rule.onAllNodesWithText("Année ", substring = true).onFirst().performScrollTo(); shot("28_temperature_annee") }
        }
        println("[env] température : " + listOf("Dernière mesure publiée", "Aucune mesure publiée", "indisponibles").filter { hasAny(it) })
    }

    @Test fun onde() {
        val latest = runBlocking { app.container.onde.latestByStation() }.getOrNull().orEmpty()
        println("[env] ONDE : ${latest.size} sites, dernière observation ${latest.maxOfOrNull { it.date }}")
        assumeTrue("Observations ONDE indisponibles pendant le test", latest.isNotEmpty())
        // Un site du Doubs de préférence, avec un assec s'il y en a un (données réelles, choisies au moment du test).
        val pick = latest.filter { it.departement == "25" }.maxByOrNull { it.status?.severity ?: -1 }
            ?: latest.firstOrNull { it.status == OndeStatus.ASSEC } ?: latest.first()
        println("[env] ONDE site choisi : ${pick.code} ${pick.libelle} ${pick.date} ${pick.codeEcoulement}")
        rule.setContent {
            CompositionLocalProvider(LocalAppContainer provides app.container) {
                HydroScopeTheme(darkTheme = false) { OndeScreen(code = pick.code, onBack = {}) }
            }
        }
        tryWaitAny("Observations 20", "Historique indisponible", timeoutMs = 120_000)
        Thread.sleep(1_000)
        shot("29_onde")
    }
}
