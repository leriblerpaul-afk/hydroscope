package fr.hydroscope.app.feature.radar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import fr.hydroscope.core.designsystem.HydroScopeTheme
import fr.hydroscope.data.hubeau.RadarRelayApi
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

/**
 * Écran radar avec un index et une image FICTIFS (réservés au test et aux captures) :
 * vérifie que la date affichée est celle de l'image réellement dessinée.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class RadarScreenTest {
    @get:Rule val rule = createComposeRule()

    private val index = RadarRelayApi.parse(
        """
        {"kind":"observation","source":"Météo-France","bounds":[-9.97,35.6,20.2,53.67],"unit":"mm/h",
         "legend":[{"min":0.1,"color":"#A6DCF2","label":"0,1"},{"min":1,"color":"#4FB3E8","label":"1"},{"min":2,"color":"#1F78C8","label":"2"},
                   {"min":5,"color":"#2DB34A","label":"5"},{"min":10,"color":"#F2D024","label":"10"},{"min":20,"color":"#F28C1E","label":"20"},
                   {"min":50,"color":"#D7301F","label":"50"},{"min":100,"color":"#8E1A7A","label":"100"}],
         "nodata":{"color":"#9AA3AD","label":"Pas de donnée radar"},
         "frames":[{"time":"2026-12-10T17:05:00Z","url":"frames/a.png"},{"time":"2026-12-10T17:10:00Z","url":"frames/b.png"},
                   {"time":"2026-12-10T17:15:00Z","url":"frames/c.png"}]}
        """.trimIndent(),
        "https://relais.invalid/",
    )

    private fun fakeImage(): Bitmap {
        val b = Bitmap.createBitmap(400, 340, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        listOf(0xFFA6DCF2.toInt() to 90f, 0xFF4FB3E8.toInt() to 60f, 0xFF2DB34A.toInt() to 35f, 0xFFF2D024.toInt() to 15f).forEach { (col, r) ->
            p.color = col; c.drawCircle(150f, 120f, r, p)
        }
        return b
    }

    @Test fun showsDateOfDrawnImage() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        fr.hydroscope.app.feature.map.IgnTiles.init(okhttp3.OkHttpClient(), ctx.cacheDir)
        val st = RadarUiState(loading = false, index = index, selected = 2, shown = RadarShown(2, fakeImage().asImageBitmap()))
        rule.setContent {
            HydroScopeTheme(darkTheme = false) {
                RadarContent(st, pins = listOf(6.02 to 47.24), {}, {}, {}, {}, {}, now = Instant.parse("2026-12-10T17:18:00Z"))
            }
        }
        rule.waitForIdle()
        val label = "Observation radar : ${radarTime(index.frames[2].time)}"
        println("[radar] libellé attendu : $label")
        assertTrue(rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodesWithText("pas une prévision", substring = true).fetchSemanticsNodes().isNotEmpty())
        // Tuiles IGN si le réseau le permet (CI), puis capture.
        runCatching { rule.waitUntil(8_000) { false } }
        System.getenv("SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let { dir ->
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            File(dir).mkdirs()
            File(dir, "31_radar.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun pendingImageNeverTakesTheNewDate() {
        // Curseur sur la 3e image, mais seule la 1re est chargée : la date affichée reste la sienne.
        val st = RadarUiState(loading = false, index = index, selected = 2, shown = RadarShown(0, fakeImage().asImageBitmap()))
        rule.setContent { HydroScopeTheme(darkTheme = false) { RadarContent(st, emptyList(), {}, {}, {}, {}, {}, now = Instant.parse("2026-12-10T17:18:00Z")) } }
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("Observation radar : ${radarTime(index.frames[0].time)}").fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodesWithText("Chargement de l'image de", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun staleRelayIsSignalled() {
        val st = RadarUiState(loading = false, index = index, selected = 2, shown = RadarShown(2, fakeImage().asImageBitmap()))
        rule.setContent { HydroScopeTheme(darkTheme = false) { RadarContent(st, emptyList(), {}, {}, {}, {}, {}, now = Instant.parse("2026-12-10T19:30:00Z")) } }
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("ne s'est pas mis à jour", substring = true).fetchSemanticsNodes().isNotEmpty())
    }
}
