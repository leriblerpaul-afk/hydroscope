package fr.hydroscope.app.util

import fr.hydroscope.core.model.i18n.tr
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Couleurs de l'image partagée (celles du thème affiché, pour que les axes restent lisibles). */
data class ImageColors(val background: Int, val title: Int, val text: Int, val accent: Int)

@Composable
fun imageColors(): ImageColors {
    val c = MaterialTheme.colorScheme
    return ImageColors(c.surface.toArgb(), c.primary.toArgb(), c.onSurfaceVariant.toArgb(), c.secondary.toArgb())
}

/**
 * Capture d'un graphique affiché, pour le partager en image PNG avec un titre et sa source.
 * Le graphique est enregistré tel qu'il est dessiné à l'écran : aucune donnée n'est recalculée.
 */
class ChartCapture(private val layer: GraphicsLayer) {
    val modifier: Modifier = Modifier.drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }

    suspend fun share(context: Context, colors: ImageColors, title: String, subtitle: String, source: String, fileName: String) {
        if (layer.size.width <= 0 || layer.size.height <= 0) return
        // Sur téléphone, la capture est un bitmap « matériel » que le Canvas logiciel ne peut pas
        // dessiner (plantage du 10/12/2026 sur Android 17) : copie en mémoire ordinaire.
        val chart = layer.toImageBitmap().asAndroidBitmap().let {
            if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it
        }
        val file = withContext(Dispatchers.Default) { compose(context, chart, colors, title, subtitle, source, fileName) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, tr("Partager le graphique", "Share the chart")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private suspend fun compose(
        context: Context,
        chart: Bitmap,
        colors: ImageColors,
        title: String,
        subtitle: String,
        source: String,
        fileName: String,
    ): File {
        val d = context.resources.displayMetrics.density
        val pad = 16 * d
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.title; textSize = 18 * d; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.text; textSize = 13 * d }
        val srcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.text; textSize = 11 * d }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.accent; textSize = 12 * d; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val width = chart.width + (2 * pad).toInt()
        val maxText = width - 2 * pad
        val titleLine = ellipsize(title, titlePaint, maxText)
        val subLines = wrap(subtitle, subPaint, maxText).take(2)
        val srcLines = wrap(source, srcPaint, maxText).take(3)
        val headerH = pad + titlePaint.textSize + subLines.size * (subPaint.textSize * 1.3f) + pad / 2
        val footerH = pad / 2 + srcLines.size * (srcPaint.textSize * 1.35f) + brandPaint.textSize * 1.5f + pad / 2
        val height = (headerH + chart.height + footerH).toInt()
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(colors.background)
            var y = pad + titlePaint.textSize
            drawText(titleLine, pad, y, titlePaint)
            subLines.forEach { y += subPaint.textSize * 1.3f; drawText(it, pad, y, subPaint) }
            drawBitmap(chart, pad, headerH, null)
            y = headerH + chart.height + pad / 2
            srcLines.forEach { y += srcPaint.textSize * 1.35f; drawText(it, pad, y, srcPaint) }
            y += brandPaint.textSize * 1.5f
            drawText("HydroScope", pad, y, brandPaint)
        }
        return withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000L) it.delete() }
            val f = File(dir, fileName.replace(Regex("[^A-Za-z0-9._-]"), "_"))
            f.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
            f
        }
    }

    private fun ellipsize(s: String, p: Paint, max: Float): String {
        if (p.measureText(s) <= max) return s
        var t = s
        while (t.isNotEmpty() && p.measureText("$t…") > max) t = t.dropLast(1)
        return "$t…"
    }

    private fun wrap(s: String, p: Paint, max: Float): List<String> {
        val lines = mutableListOf<String>()
        var line = ""
        for (w in s.split(' ')) {
            val candidate = if (line.isEmpty()) w else "$line $w"
            if (p.measureText(candidate) <= max || line.isEmpty()) line = candidate else { lines += line; line = w }
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }
}

@Composable
fun rememberChartCapture(): ChartCapture {
    val layer = rememberGraphicsLayer()
    return remember(layer) { ChartCapture(layer) }
}
