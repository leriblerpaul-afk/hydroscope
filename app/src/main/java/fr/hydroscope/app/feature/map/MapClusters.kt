package fr.hydroscope.app.feature.map

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.env.OndeObs
import fr.hydroscope.app.env.TempStation
import fr.hydroscope.app.feature.env.OndeColors
import fr.hydroscope.app.feature.env.OndeLegend
import fr.hydroscope.app.feature.env.TEMP_COLOR
import fr.hydroscope.app.feature.env.QUALITY_COLOR
import fr.hydroscope.app.feature.env.BIO_COLOR
import fr.hydroscope.app.feature.env.FISH_COLOR
import fr.hydroscope.app.piezo.Piezometer
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.util.shortCause
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.data.StationPin
import fr.hydroscope.core.designsystem.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.ln
import kotlin.math.pow

/** Regroupement à l'écran : une cellule de grille → un cercle avec le nombre de stations. */
internal data class Cluster(val x: Float, val y: Float, val pins: List<MapPoint>)

/** Au-delà de ce zoom, chaque station est dessinée individuellement. */
private const val CLUSTER_UNTIL_ZOOM = 10.5

/**
 * Regroupements calculés une fois par niveau de zoom entier, sur une grille fixée au monde (et non à
 * l'écran) : quand on déplace la carte, les ronds restent accrochés au fond ; ils ne changent qu'en
 * passant d'un niveau de zoom à l'autre (demande du 11/12/2026).
 */
internal class StableClusters {
    private var source: List<MapPoint>? = null
    private var level = Int.MIN_VALUE
    private var cell = 0f
    private var groups: List<Pair<DoubleArray, List<MapPoint>>> = emptyList()

    /** Groupes (lon, lat du centre ; stations) pour ce niveau de zoom. */
    fun groups(pins: List<MapPoint>, zoom: Double, cellPx: Float): List<Pair<DoubleArray, List<MapPoint>>> {
        val lv = kotlin.math.floor(zoom).toInt()
        if (pins === source && lv == level && cellPx == cell) return groups
        val cells = HashMap<Long, MutableList<MapPoint>>()
        for (pin in pins) {
            val cx = kotlin.math.floor(WebMercator.worldX(pin.lon, lv.toDouble()) / cellPx).toLong()
            val cy = kotlin.math.floor(WebMercator.worldY(pin.lat, lv.toDouble()) / cellPx).toLong()
            cells.getOrPut(cx * 1_000_000 + cy) { ArrayList() } += pin
        }
        groups = cells.values.map { list ->
            val wx = list.sumOf { WebMercator.worldX(it.lon, lv.toDouble()) } / list.size
            val wy = list.sumOf { WebMercator.worldY(it.lat, lv.toDouble()) } / list.size
            doubleArrayOf(WebMercator.lon(wx, lv.toDouble()), WebMercator.lat(wy, lv.toDouble())) to list
        }
        source = pins; level = lv; cell = cellPx
        return groups
    }
}

internal fun clusters(pins: List<MapPoint>, p: Projector, cellPx: Float, zoom: Double, stable: StableClusters): List<Cluster> {
    val w = p.size.width
    val h = p.size.height
    val margin = cellPx
    fun inView(o: Offset) = o.x >= -margin && o.x <= w + margin && o.y >= -margin && o.y <= h + margin
    if (zoom >= CLUSTER_UNTIL_ZOOM) {
        return pins.mapNotNull { pin -> p.toScreen(pin.lon, pin.lat).takeIf { inView(it) }?.let { Cluster(it.x, it.y, listOf(pin)) } }
    }
    return stable.groups(pins, zoom, cellPx).mapNotNull { (c, list) ->
        // Une station seule est dessinée à sa place exacte ; un groupe au centre de ses stations.
        val o = if (list.size == 1) p.toScreen(list[0].lon, list[0].lat) else p.toScreen(c[0], c[1])
        if (inView(o)) Cluster(o.x, o.y, list) else null
    }
}
