package fr.hydroscope.app.widget

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import fr.hydroscope.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

/** Lignes fictives réservées au test (rendu du widget, capture si SCREENSHOTS est défini). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class StationsWidgetTest {
    @Test fun rendersRowsAndOverflow() {
        val ctx = RuntimeEnvironment.getApplication()
        val manager = AppWidgetManager.getInstance(ctx)
        val id = shadowOf(manager).createWidget(StationsWidgetProvider::class.java, R.layout.widget_stations)
        runCatching { manager.updateAppWidgetOptions(id, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 190) }) }
        val rows = listOf(
            WidgetRow("La Loue", "La Loue à Ornans", "↗ 28,6 m³/s", "mesure 17h00", "hubeau-hydrometrie:U263401001"),
            WidgetRow("La Loue", "La Loue à Champagne-sur-Loue", "→ 41,2 m³/s", "mesure 16h55", "hubeau-hydrometrie:U265401001"),
            WidgetRow("Le Doubs", "Le Doubs à Besançon", "↘ 95,0 m³/s", "mesure 16h50", null),
            WidgetRow("Le Cusancin", "Cusancin à Baume-les-Dames", "12,0 °C", "publiée 16/11 10h00", null),
            WidgetRow("Le Doubs", "Le Doubs à Dole", "—", "aucune mesure récente", null),
        )
        StationsWidget.render(ctx, rows, Instant.now())
        val view = shadowOf(manager).getViewFor(id)
        val container = view.findViewById<ViewGroup>(R.id.widget_rows)
        val shown = container.childCount
        println("[widget] lignes affichées : $shown sur ${rows.size}")
        assertTrue(shown >= 1)
        assertEquals("La Loue à Ornans", container.getChildAt(0).findViewById<TextView>(R.id.row_subtitle).text.toString())
        // Lignes en trop : toujours signalées, jamais masquées sans le dire.
        if (shown < rows.size) assertEquals(View.VISIBLE, view.findViewById<View>(R.id.widget_empty).visibility)

        System.getenv("SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let { dir ->
            val d = ctx.resources.displayMetrics.density
            val w = (360 * d).toInt()
            view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            val bmp = Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            File(dir).mkdirs()
            File(dir, "30_widget.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
