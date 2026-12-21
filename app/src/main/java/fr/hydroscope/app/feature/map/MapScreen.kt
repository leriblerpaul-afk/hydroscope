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

data class MapUiState(
    val pins: List<StationPin> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    /** Piézomètres actifs géolocalisés (chargés à la première demande de la couche « Nappes »). */
    val piezos: List<Piezometer> = emptyList(),
    val piezoLoading: Boolean = false,
    val piezoError: String? = null,
    val piezoProgress: String? = null,
    /** Dernière observation ONDE de chaque station (400 derniers jours). */
    val onde: List<OndeObs> = emptyList(),
    val ondeLoading: Boolean = false,
    val ondeError: String? = null,
    /** Stations de mesure de la température de l'eau. */
    val temps: List<TempStation> = emptyList(),
    /** Dernier jour sondé avec mesure publiée, par station (null : activité inconnue). */
    val tempLast: Map<String, String>? = null,
    val tempTotal: Int = 0,
    val tempLoading: Boolean = false,
    val tempProgress: String? = null,
    val tempError: String? = null,
    /** Tronçons Vigicrues avec tracé et vigilance officielle (chargés à la première demande). */
    val vigilance: List<fr.hydroscope.data.vigicrues.VigilanceShape> = emptyList(),
    val vigilanceAt: java.time.Instant? = null,
    val vigilanceLoading: Boolean = false,
    val vigilanceError: String? = null,
    /** Stations « qualité de l'eau » prélevées depuis un an (chargées à la première demande). */
    val qualities: List<fr.hydroscope.app.env.QualityStation> = emptyList(),
    val qualityLoading: Boolean = false,
    val qualityError: String? = null,
    /** Stations macroinvertébrés (I2M2 depuis 3 ans) et poissons (pêches depuis 4 ans). */
    val bioSites: List<fr.hydroscope.app.env.BioSite> = emptyList(),
    val bioLoading: Boolean = false,
    val bioError: String? = null,
    val fishSites: List<fr.hydroscope.app.env.BioSite> = emptyList(),
    val fishLoading: Boolean = false,
    val fishError: String? = null,
)

/** Couches de la carte « Qualité », cumulables. */
enum class QualityLayer(val label: String, val prefix: String) { PHYSICO(tr("Physico-chimie", "Physico-chemistry"), "pc"), MACROINV(tr("Macroinvertébrés", "Macroinvertebrates"), "bio"), POISSONS(tr("Poissons", "Fish"), "fish") }

/** Données affichées sur la carte. */
enum class MapData(val label: String) { RIVIERES(tr("Rivières", "Rivers")), NAPPES(tr("Nappes", "Groundwater")), TEMPERATURE(tr("Température", "Temperature")), ASSECS(tr("Assecs", "Dry beds")), QUALITE(tr("Qualité", "Quality")) }

/** Point générique de la carte : station hydrométrique ou piézomètre. */
internal data class MapPoint(val key: String, val lon: Double, val lat: Double, val active: Boolean?, val color: Color? = null)

class MapViewModel(private val c: AppContainer) : ViewModel() {
    /** Position de la carte gardée ici : au retour d'une fiche, la vue est la même (pas de retour à la France entière). */
    val mapState = MapState(2.4, 46.6, 5.5).also { it.requestFit(FRANCE[0], FRANCE[1], FRANCE[2], FRANCE[3]) }
    private val _state = MutableStateFlow(MapUiState())
    val state: StateFlow<MapUiState> = _state

    init {
        viewModelScope.launch {
            var pins = c.stations.pins()
            if (pins.isEmpty()) {
                // Premier lancement : le référentiel national n'est pas encore enregistré.
                c.stations.syncReferential(force = false)
                pins = c.stations.pins()
            }
            _state.update {
                it.copy(
                    pins = pins,
                    loading = false,
                    error = if (pins.isEmpty()) tr("Référentiel des stations indisponible (connexion ?). Réessayez plus tard.", "Station directory unavailable (connection?). Try again later.") else null,
                )
            }
        }
    }

    /** Vigilance crues : rechargée si elle date de plus de 10 minutes. */
    fun loadVigilance() {
        val st = _state.value
        val fresh = st.vigilanceAt?.let { java.time.Duration.between(it, java.time.Instant.now()).toMinutes() < 10 } == true
        if (st.vigilanceLoading || (fresh && st.vigilance.isNotEmpty())) return
        _state.update { it.copy(vigilanceLoading = true, vigilanceError = null) }
        viewModelScope.launch {
            val r = runCatching { c.vigicrues.vigilanceShapes() }
            _state.update {
                val list = r.getOrNull()
                if (list.isNullOrEmpty()) {
                    it.copy(
                        vigilanceLoading = false,
                        vigilanceError = tr("Vigilance Vigicrues indisponible pour le moment", "Vigicrues warning unavailable for now") +
                            (r.exceptionOrNull()?.let { e -> " (${e.shortCause()})" } ?: "") + tr(". Réessayez plus tard.", ". Try again later."),
                    )
                } else {
                    it.copy(vigilance = list, vigilanceAt = java.time.Instant.now(), vigilanceLoading = false)
                }
            }
        }
    }

    fun loadOnde() {
        val st = _state.value
        if (st.ondeLoading || st.onde.isNotEmpty()) return
        _state.update { it.copy(ondeLoading = true, ondeError = null) }
        viewModelScope.launch {
            val r = c.onde.latestByStation()
            val list = r.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null }
            _state.update {
                it.copy(
                    onde = list, ondeLoading = false,
                    ondeError = if (list.isEmpty()) {
                        tr("Observations ONDE indisponibles pour le moment (Hub'Eau", "ONDE observations unavailable for now (Hub'Eau") +
                            (r.exceptionOrNull()?.let { e -> " : ${e.shortCause()}" } ?: "") + tr("). Réessayez plus tard.", "). Try again later.")
                    } else null,
                )
            }
        }
    }

    fun loadQualities() {
        val st = _state.value
        if (st.qualityLoading || st.qualities.isNotEmpty()) return
        _state.update { it.copy(qualityLoading = true, qualityError = null) }
        viewModelScope.launch {
            val r = c.quality.stations()
            val list = r.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null }
            _state.update {
                it.copy(
                    qualities = list, qualityLoading = false,
                    qualityError = if (list.isEmpty()) {
                        tr("Stations de qualité de l'eau indisponibles pour le moment (Hub'Eau", "Water quality stations unavailable for now (Hub'Eau") +
                            (r.exceptionOrNull()?.let { e -> " : ${e.shortCause()}" } ?: "") + tr("). Réessayez plus tard.", "). Try again later.")
                    } else null,
                )
            }
        }
    }

    fun loadBio() {
        val st = _state.value
        if (st.bioLoading || st.bioSites.isNotEmpty()) return
        _state.update { it.copy(bioLoading = true, bioError = null) }
        viewModelScope.launch {
            val r = c.quality.macroinvertebrateSites()
            val list = r.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null }
            _state.update {
                it.copy(
                    bioSites = list, bioLoading = false,
                    bioError = if (list.isEmpty()) tr("Stations macroinvertébrés indisponibles pour le moment (Hub'Eau", "Macroinvertebrate stations unavailable for now (Hub'Eau") +
                        (r.exceptionOrNull()?.let { e -> " : ${e.shortCause()}" } ?: "") + ")." else null,
                )
            }
        }
    }

    fun loadFish() {
        val st = _state.value
        if (st.fishLoading || st.fishSites.isNotEmpty()) return
        _state.update { it.copy(fishLoading = true, fishError = null) }
        viewModelScope.launch {
            val r = c.quality.fishSites()
            val list = r.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null }
            _state.update {
                it.copy(
                    fishSites = list, fishLoading = false,
                    fishError = if (list.isEmpty()) tr("Stations de pêche indisponibles pour le moment (Hub'Eau", "Fishing stations unavailable for now (Hub'Eau") +
                        (r.exceptionOrNull()?.let { e -> " : ${e.shortCause()}" } ?: "") + ")." else null,
                )
            }
        }
    }

    fun loadTemps() {
        val st = _state.value
        if (st.tempLoading || st.temps.isNotEmpty()) return
        _state.update { it.copy(tempLoading = true, tempError = null) }
        viewModelScope.launch {
            val r = c.temperature.stations()
            val all = r.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null }
            // Seules les stations ayant publié des mesures depuis un an sont affichées.
            val act = if (all.isEmpty()) null else c.temperature.active { n, t ->
                _state.update { it.copy(tempProgress = tr("Recherche des stations en service ({0} / {1})…", "Looking for active stations ({0} / {1})…", n, t)) }
            }
            val last = act?.getOrNull()?.associate { a -> a.code to a.lastDay }
            val shown = if (last != null) all.filter { st -> st.code in last } else all
            _state.update {
                it.copy(
                    temps = shown, tempLast = last, tempTotal = all.size, tempLoading = false, tempProgress = null,
                    tempError = when {
                        all.isEmpty() -> tr("Stations de température indisponibles pour le moment (Hub'Eau", "Temperature stations unavailable for now (Hub'Eau") +
                            (r.exceptionOrNull()?.let { e -> " : ${e.shortCause()}" } ?: "") + tr("). Réessayez plus tard.", "). Try again later.")
                        last == null -> tr("Impossible de vérifier quelles stations sont en service (", "Unable to check which stations are active (") +
                            (act?.exceptionOrNull()?.shortCause() ?: "Hub'Eau") + tr(") : toutes sont affichées, beaucoup n'ont plus de mesures.", "): all are shown, many no longer have measurements.")
                        else -> null
                    },
                )
            }
        }
    }

    fun loadPiezos() {
        val st = _state.value
        if (st.piezoLoading || st.piezos.isNotEmpty()) return
        _state.update { it.copy(piezoLoading = true, piezoError = null) }
        viewModelScope.launch {
            val today = java.time.LocalDate.now()
            val res = c.piezo.referential { n, total ->
                _state.update { it.copy(piezoProgress = tr("Téléchargement des piézomètres : {0}", "Downloading piezometers: {0}", n) + (total?.let { t -> " / $t" } ?: "")) }
            }
            val list = res.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null && it.isActive(today) }
            _state.update {
                it.copy(
                    piezos = list,
                    piezoLoading = false,
                    piezoProgress = null,
                    piezoError = if (list.isEmpty()) tr("Piézomètres indisponibles pour le moment (Hub'Eau). Réessayez plus tard.", "Piezometers unavailable for now (Hub'Eau). Try again later.") else null,
                )
            }
        }
    }
}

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

/** Couleur des piézomètres (eau souterraine), distincte des stations de rivière. */
private val NAPPE_COLOR = Color(0xFF6D4C41)

/** Emprise de la France métropolitaine (ouest, sud, est, nord). */
private val FRANCE = doubleArrayOf(-5.2, 41.3, 9.6, 51.1)

@Composable
fun MapScreen(
    onOpenStation: (String) -> Unit,
    onOpenPiezo: (String) -> Unit,
    onOpenOnde: (String) -> Unit,
    onOpenTemperature: (String) -> Unit,
    onOpenQuality: (String) -> Unit,
    onSearch: (nappes: Boolean) -> Unit,
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    remember { IgnTiles.init(container.httpClient, context.cacheDir); true }
    val vm: MapViewModel = viewModel { MapViewModel(container) }
    val ui by vm.state.collectAsStateWithLifecycle()
    val mapState = vm.mapState
    // Fond de carte : dernier choix mémorisé (panneau « Fond de carte et calques »).
    var layerName by rememberSaveable {
        mutableStateOf(container.look.baseLayer.takeIf { n -> BaseLayer.entries.any { it.name == n } } ?: BaseLayer.GRIS.name)
    }
    var layersSheet by rememberSaveable { mutableStateOf(false) }
    val layer = BaseLayer.valueOf(layerName)
    var dataName by rememberSaveable { mutableStateOf(MapData.RIVIERES.name) }
    val data = MapData.valueOf(dataName)
    var qualityLayersText by rememberSaveable { mutableStateOf(QualityLayer.PHYSICO.name) }
    val qualityLayers = qualityLayersText.split(',').mapNotNull { n -> QualityLayer.entries.firstOrNull { it.name == n } }.toSet()
    androidx.compose.runtime.LaunchedEffect(data, qualityLayersText) {
        if (data == MapData.QUALITE) {
            if (QualityLayer.PHYSICO in qualityLayers) vm.loadQualities()
            if (QualityLayer.MACROINV in qualityLayers) vm.loadBio()
            if (QualityLayer.POISSONS in qualityLayers) vm.loadFish()
        }
    }
    androidx.compose.runtime.LaunchedEffect(data) {
        when (data) {
            MapData.NAPPES -> vm.loadPiezos()
            MapData.ASSECS -> vm.loadOnde()
            MapData.TEMPERATURE -> vm.loadTemps()
            MapData.QUALITE -> Unit
            MapData.RIVIERES -> Unit
        }
    }
    val points = remember(ui.pins, ui.piezos, ui.onde, ui.temps, ui.qualities, ui.bioSites, ui.fishSites, qualityLayersText, data) {
        when (data) {
            MapData.RIVIERES -> ui.pins.map { MapPoint(it.id.toString(), it.longitude, it.latitude, it.active) }
            MapData.NAPPES -> ui.piezos.map { MapPoint(it.bssId, it.longitude!!, it.latitude!!, true) }
            // Les assecs sont dessinés en dernier (par-dessus), pour rester visibles.
            MapData.ASSECS -> ui.onde.sortedBy { it.status?.severity ?: -1 }
                .map { MapPoint(it.code, it.longitude!!, it.latitude!!, true, OndeColors.of(it.status)) }
            MapData.TEMPERATURE -> ui.temps.map { MapPoint(it.code, it.longitude!!, it.latitude!!, true) }
            MapData.QUALITE -> buildList {
                if (QualityLayer.PHYSICO in qualityLayers) ui.qualities.forEach { add(MapPoint("pc:" + it.code, it.longitude!!, it.latitude!!, true, QUALITY_COLOR)) }
                if (QualityLayer.MACROINV in qualityLayers) ui.bioSites.forEach { add(MapPoint("bio:" + it.code, it.longitude!!, it.latitude!!, true, BIO_COLOR)) }
                if (QualityLayer.POISSONS in qualityLayers) ui.fishSites.forEach { add(MapPoint("fish:" + it.code, it.longitude!!, it.latitude!!, true, FISH_COLOR)) }
            }
        }
    }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var showVigilance by rememberSaveable { mutableStateOf(false) }
    var showRivers by rememberSaveable { mutableStateOf(false) }
    var sectionCode by rememberSaveable { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(showVigilance) { if (showVigilance) vm.loadVigilance() }
    // Tronçon demandé depuis l'accueil : calque vigilance affiché, tronçon souligné et cadré.
    val focusRequest by MapFocus.section.collectAsStateWithLifecycle()
    var pendingFocus by rememberSaveable { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(focusRequest) {
        val code = focusRequest ?: return@LaunchedEffect
        MapFocus.section.value = null
        showVigilance = true
        selectedId = null
        pendingFocus = code
    }
    androidx.compose.runtime.LaunchedEffect(pendingFocus, ui.vigilance, mapState.size) {
        val code = pendingFocus ?: return@LaunchedEffect
        val shape = ui.vigilance.firstOrNull { it.sectionCode == code } ?: return@LaunchedEffect
        if (mapState.size.width == 0) return@LaunchedEffect
        sectionCode = code
        mapState.fit(shape.west, shape.south, shape.east, shape.north, padPx = 48f)
        pendingFocus = null
    }
    val selectedSection = if (showVigilance) ui.vigilance.firstOrNull { it.sectionCode == sectionCode } else null
    val selected = if (data == MapData.RIVIERES) ui.pins.firstOrNull { it.id.toString() == selectedId } else null
    val selectedPiezo = if (data == MapData.NAPPES) ui.piezos.firstOrNull { it.bssId == selectedId } else null
    val selectedOnde = if (data == MapData.ASSECS) ui.onde.firstOrNull { it.code == selectedId } else null
    val selectedTemp = if (data == MapData.TEMPERATURE) ui.temps.firstOrNull { it.code == selectedId } else null
    val selectedQualityKey = if (data == MapData.QUALITE) selectedId else null
    val selectedQuality = selectedQualityKey?.takeIf { it.startsWith("pc:") }?.let { k -> ui.qualities.firstOrNull { "pc:" + it.code == k } }
    val selectedBio = selectedQualityKey?.takeIf { it.startsWith("bio:") }?.let { k -> ui.bioSites.firstOrNull { "bio:" + it.code == k } }
    val selectedFish = selectedQualityKey?.takeIf { it.startsWith("fish:") }?.let { k -> ui.fishSites.firstOrNull { "fish:" + it.code == k } }
    val accent = when (data) {
        MapData.NAPPES -> NAPPE_COLOR
        MapData.TEMPERATURE -> TEMP_COLOR
        MapData.ASSECS -> Color(0xFF2E86C1)
        MapData.QUALITE -> QUALITY_COLOR
        MapData.RIVIERES -> Palette.Canard
    }
    val clusterColor = when (data) {
        MapData.NAPPES -> NAPPE_COLOR
        MapData.TEMPERATURE -> TEMP_COLOR
        MapData.QUALITE -> QUALITY_COLOR
        else -> Palette.Marine
    }
    val ignLabel = if (layer == BaseLayer.PHOTO) tr("Photographies aériennes", "Aerial photographs") else tr("Plan IGN", "IGN map")
    val layerLoading = when (data) {
        MapData.RIVIERES -> ui.loading
        MapData.NAPPES -> ui.piezoLoading
        MapData.ASSECS -> ui.ondeLoading
        MapData.TEMPERATURE -> ui.tempLoading
        MapData.QUALITE -> ui.qualityLoading || ui.bioLoading || ui.fishLoading
    }
    val layerError = when (data) {
        MapData.RIVIERES -> ui.error
        MapData.NAPPES -> ui.piezoError
        MapData.ASSECS -> ui.ondeError
        MapData.TEMPERATURE -> ui.tempError
        MapData.QUALITE -> listOfNotNull(
            ui.qualityError.takeIf { QualityLayer.PHYSICO in qualityLayers },
            ui.bioError.takeIf { QualityLayer.MACROINV in qualityLayers },
            ui.fishError.takeIf { QualityLayer.POISSONS in qualityLayers },
        ).joinToString("\n").ifBlank { null }
    }
    val density = LocalDensity.current
    val cellPx = with(density) { 54.dp.toPx() }
    val measurer = rememberTextMeasurer()
    val stable = remember { StableClusters() }
    val countStyle = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    val pinRadius = with(density) { 5.5.dp.toPx() }
    val stroke = with(density) { 1.5.dp.toPx() }
    val selectedColor = Palette.Marine

    Box(Modifier.fillMaxSize()) {
        TileMap(
            state = mapState,
            base = layer,
            modifier = Modifier.fillMaxSize(),
            tileOverlay = if (showRivers) HYDROGRAPHY else null,
            attribution = (if (showVigilance) tr("Vigilance : Vigicrues · ", "Warning: Vigicrues · ") else "") + when (data) {
                MapData.NAPPES -> tr("© IGN – {0} · Piézomètres : ADES / Hub'Eau", "© IGN – {0} · Piezometers: ADES / Hub'Eau", ignLabel)
                MapData.ASSECS -> tr("© IGN – {0} · Observations : OFB ONDE / Hub'Eau", "© IGN – {0} · Observations: OFB ONDE / Hub'Eau", ignLabel)
                MapData.TEMPERATURE -> tr("© IGN – {0} · Température : Hub'Eau", "© IGN – {0} · Temperature: Hub'Eau", ignLabel)
                MapData.QUALITE -> tr("© IGN – {0} · Qualité : Naïades, OFB / Hub'Eau", "© IGN – {0} · Quality: Naïades, OFB / Hub'Eau", ignLabel)
                MapData.RIVIERES -> tr("© IGN – {0} · Stations : Hub'Eau", "© IGN – {0} · Stations: Hub'Eau", ignLabel)
            },
            onTap = { lon, lat ->
                val p = mapState.projector()
                val tap = p.toScreen(lon, lat)
                val cl = clusters(points, p, cellPx, mapState.zoom, stable)
                val hit = cl.minByOrNull { (it.x - tap.x).pow(2) + (it.y - tap.y).pow(2) }
                val dist2 = hit?.let { (it.x - tap.x).pow(2) + (it.y - tap.y).pow(2) } ?: Float.MAX_VALUE
                val tol = with(density) { 26.dp.toPx() }
                if (hit == null || dist2 > tol * tol) {
                    selectedId = null
                    // Pas de station touchée : tronçon de vigilance le plus proche, s'il est affiché.
                    sectionCode = if (showVigilance) nearestSection(ui.vigilance, p, tap, with(density) { 14.dp.toPx() })?.sectionCode else null
                } else if (hit.pins.size == 1) {
                    selectedId = hit.pins.first().key
                    sectionCode = null
                } else {
                    // Zoom sur le groupe touché.
                    val (cLon, cLat) = p.toLonLat(Offset(hit.x, hit.y))
                    mapState.zoom = (mapState.zoom + 2).coerceAtMost(layer.maxZoom.toDouble())
                    mapState.lon = cLon
                    mapState.lat = cLat
                }
            },
            overlay = { p ->
                if (showVigilance) drawVigilance(ui.vigilance, p, sectionCode, density)
                val cl = clusters(points, p, cellPx, mapState.zoom, stable)
                for (c in cl) {
                    val o = Offset(c.x, c.y)
                    if (c.pins.size == 1) {
                        val pin = c.pins.first()
                        val isSel = pin.key == selectedId
                        val fill = when {
                            isSel -> selectedColor
                            pin.active == false -> Color(0xFF8A9198)
                            else -> pin.color ?: accent
                        }
                        val r = if (isSel) pinRadius * 1.6f else pinRadius
                        drawCircle(Color.White, r + stroke, o)
                        drawCircle(fill, r, o)
                    } else {
                        val n = c.pins.size
                        val r = with(density) { (9.dp + (ln(n.toDouble()) * 1.6).dp).toPx() }
                        drawCircle(accent.copy(alpha = 0.25f), r + stroke * 3, o)
                        if (data == MapData.ASSECS || (data == MapData.QUALITE && qualityLayers.size > 1)) {
                            // Groupe ONDE : camembert de la part de chaque modalité (aucune n'est mise en avant).
                            val counts = c.pins.groupingBy { it.color ?: clusterColor }.eachCount()
                            var start = -90f
                            for ((col, k) in counts) {
                                val sweep = 360f * k / n
                                drawArc(col, start, sweep, useCenter = true, topLeft = Offset(o.x - r, o.y - r), size = Size(2 * r, 2 * r))
                                start += sweep
                            }
                            drawCircle(Color.Black.copy(alpha = 0.28f), r * 0.62f, o)
                        } else {
                            drawCircle(clusterColor, r, o)
                        }
                        drawCircle(Color.White, r, o, style = Stroke(stroke))
                        val t = measurer.measure(if (n >= 1000) tr("{0},{1} k", "{0}.{1} k", (n / 1000), ((n % 1000) / 100)) else "$n", countStyle)
                        drawText(t, topLeft = Offset(o.x - t.size.width / 2f, o.y - t.size.height / 2f))
                    }
                }
            },
        )

        // Barre du haut : recherche + fonds de carte.
        Column(Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth()) {
            Surface(
                onClick = { if (data == MapData.RIVIERES || data == MapData.NAPPES) onSearch(data == MapData.NAPPES) },
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        when {
                            data == MapData.NAPPES && ui.piezoLoading -> ui.piezoProgress ?: tr("Chargement des piézomètres…", "Loading piezometers…")
                            data == MapData.NAPPES && ui.piezos.isEmpty() -> tr("Piézomètres indisponibles · rechercher", "Piezometers unavailable · search")
                            data == MapData.NAPPES -> tr("{0} piézomètres actifs · rechercher", "{0} active piezometers · search", (FrenchFormat.number(ui.piezos.size.toDouble(), 0)))
                            data == MapData.ASSECS && ui.ondeLoading -> tr("Chargement des observations ONDE…", "Loading ONDE observations…")
                            data == MapData.ASSECS && ui.onde.isEmpty() -> tr("Observations ONDE indisponibles", "ONDE observations unavailable")
                            data == MapData.ASSECS -> tr("{0} sites ONDE · dernière observation", "{0} ONDE sites · latest observation", (FrenchFormat.number(ui.onde.size.toDouble(), 0)))
                            data == MapData.TEMPERATURE && ui.tempLoading -> ui.tempProgress ?: tr("Chargement des stations de température…", "Loading temperature stations…")
                            data == MapData.TEMPERATURE && ui.temps.isEmpty() -> tr("Stations de température indisponibles", "Temperature stations unavailable")
                            data == MapData.TEMPERATURE && ui.tempLast != null -> tr("{0} stations de température en service", "{0} active temperature stations", (FrenchFormat.number(ui.temps.size.toDouble(), 0)))
                            data == MapData.TEMPERATURE -> tr("{0} stations de température de l'eau", "{0} water temperature stations", (FrenchFormat.number(ui.temps.size.toDouble(), 0)))
                            data == MapData.QUALITE && (ui.qualityLoading || ui.bioLoading || ui.fishLoading) -> tr("Chargement des stations de qualité de l'eau…", "Loading water quality stations…")
                            data == MapData.QUALITE && qualityLayers.isEmpty() -> tr("Choisissez au moins une couche ci-dessous", "Choose at least one layer below")
                            data == MapData.QUALITE && points.isEmpty() -> tr("Stations de qualité de l'eau indisponibles", "Water quality stations unavailable")
                            data == MapData.QUALITE -> tr("{0} stations · ", "{0} stations · ", (FrenchFormat.number(points.size.toDouble(), 0))) + qualityLayers.sortedBy { it.ordinal }.joinToString(", ") { it.label.lowercase() }
                            ui.loading -> tr("Chargement des stations…", "Loading stations…")
                            else -> tr("Rechercher parmi {0} stations", "Search among {0} stations", (FrenchFormat.number(ui.pins.size.toDouble(), 0)))
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MapData.entries.forEach { d ->
                    FilterChip(
                        selected = d == data,
                        onClick = { dataName = d.name; selectedId = null },
                        label = { Text(d.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    )
                }
            }
            if (data == MapData.QUALITE) {
                Row(
                    Modifier.padding(top = 2.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QualityLayer.entries.forEach { q ->
                        val on = q in qualityLayers
                        FilterChip(
                            selected = on,
                            onClick = {
                                val next = if (on) qualityLayers - q else qualityLayers + q
                                qualityLayersText = next.sortedBy { it.ordinal }.joinToString(",") { it.name }
                                selectedId = null
                            },
                            label = { Text(q.label) },
                            leadingIcon = {
                                Box(
                                    Modifier.size(10.dp).background(
                                        when (q) { QualityLayer.PHYSICO -> QUALITY_COLOR; QualityLayer.MACROINV -> BIO_COLOR; QualityLayer.POISSONS -> FISH_COLOR },
                                        androidx.compose.foundation.shape.CircleShape,
                                    ),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            }
            if (layerLoading || (showVigilance && ui.vigilanceLoading)) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
            if (showVigilance && ui.vigilance.isNotEmpty()) {
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), modifier = Modifier.padding(top = 6.dp)) {
                    VigilanceLegend(ui.vigilance, ui.vigilanceAt)
                }
            }
            if (showVigilance) ui.vigilanceError?.let {
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface, modifier = Modifier.padding(top = 6.dp)) {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp))
                }
            }
            if (data == MapData.ASSECS && ui.onde.isNotEmpty()) {
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), modifier = Modifier.padding(top = 6.dp)) {
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        OndeLegend()
                        Text(
                            tr("Dernière observation de chaque site (campagnes de mai à septembre surtout)", "Latest observation at each site (mainly May to September campaigns)"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            layerError?.let {
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface, modifier = Modifier.padding(top = 6.dp)) {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp))
                }
            }
        }

        if (layersSheet) {
            MapLayersSheet(
                base = layer,
                onBase = { b -> layerName = b.name; container.look.setBaseLayer(b.name) },
                vigilance = showVigilance,
                onVigilance = { showVigilance = it; sectionCode = null },
                rivers = showRivers,
                onRivers = { showRivers = it },
                onDismiss = { layersSheet = false },
            )
        }

        // Zoom.
        Column(
            Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            androidx.compose.material3.FloatingActionButton(
                onClick = { layersSheet = true },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(androidx.compose.material.icons.Icons.Outlined.Layers, contentDescription = tr("Fond de carte et calques", "Base map and layers"))
            }
            SmallFloatingActionButton(onClick = { mapState.zoom = (mapState.zoom + 1).coerceAtMost(layer.maxZoom.toDouble()) }) {
                Icon(Icons.Outlined.Add, contentDescription = tr("Zoomer", "Zoom in"))
            }
            SmallFloatingActionButton(onClick = { mapState.zoom = (mapState.zoom - 1).coerceAtLeast(MIN_ZOOM) }) {
                Icon(Icons.Outlined.Remove, contentDescription = tr("Dézoomer", "Zoom out"))
            }
            SmallFloatingActionButton(onClick = { mapState.fit(FRANCE[0], FRANCE[1], FRANCE[2], FRANCE[3]) }) {
                Icon(Icons.Outlined.ZoomOutMap, contentDescription = tr("Toute la France", "All of France"))
            }
        }

        if (selectedSection != null && selectedId == null) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            SelectionCard(
                title = tr("Tronçon : {0}", "Section: {0}", (selectedSection.sectionLabel.ifBlank { selectedSection.sectionCode })),
                lines = listOf(
                    tr("Vigilance {0} : {1}", "{2} warning: {1}", (selectedSection.level.label.lowercase()), selectedSection.level.meaning, selectedSection.level.label),
                    tr("Vigilance officielle Vigicrues · récupérée {0}", "Official Vigicrues warning · retrieved {0}", (ui.vigilanceAt?.let { FrenchDates.relative(it, java.time.Instant.now(), fr.hydroscope.core.common.Zones.PARIS) } ?: "")),
                ),
                dot = fr.hydroscope.core.designsystem.VigilanceColors.of(selectedSection.level).background,
                button = tr("Voir sur Vigicrues", "View on Vigicrues"),
                onClose = { sectionCode = null },
                onOpen = {
                    runCatching {
                        ctx.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.vigicrues.gouv.fr/"))
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (selectedOnde != null) {
            SelectionCard(
                title = selectedOnde.libelle ?: selectedOnde.code.trim(),
                lines = listOf(
                    tr("{0} · observé le {1}", "{2} · observed {1}", (selectedOnde.statusLabel ?: "Non renseigné"), (selectedOnde.day?.let { FrenchDates.day(it) } ?: selectedOnde.date), (selectedOnde.statusLabel ?: "Not provided")),
                    listOfNotNull(selectedOnde.commune?.let { FrenchFormat.placeName(it) }, selectedOnde.departement?.let { "($it)" }).joinToString(" "),
                ),
                dot = OndeColors.of(selectedOnde.status),
                button = tr("Ouvrir l'historique ONDE", "Open ONDE history"),
                onClose = { selectedId = null },
                onOpen = { onOpenOnde(selectedOnde.code) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (selectedQuality != null) {
            SelectionCard(
                title = selectedQuality.libelle?.let { FrenchFormat.placeName(it) } ?: selectedQuality.code,
                lines = listOf(
                    listOfNotNull(selectedQuality.coursEau, selectedQuality.commune?.let { FrenchFormat.placeName(it) }, selectedQuality.departement?.let { "($it)" }).joinToString(" · "),
                    tr("Qualité de l'eau · au moins un prélèvement depuis un an", "Water quality · at least one sample in the past year"),
                ),
                dot = QUALITY_COLOR,
                button = tr("Ouvrir les analyses", "Open analyses"),
                onClose = { selectedId = null },
                onOpen = { onOpenQuality(selectedQuality.code) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (selectedBio != null) {
            SelectionCard(
                title = selectedBio.libelle?.let { FrenchFormat.placeName(it) } ?: selectedBio.code,
                lines = listOf(
                    listOfNotNull(selectedBio.coursEau, selectedBio.commune?.let { FrenchFormat.placeName(it) }, selectedBio.departement?.let { "($it)" }).joinToString(" · "),
                    tr("Macroinvertébrés · I2M2 ", "Macroinvertebrates · I2M2 ") + (selectedBio.lastValue?.let { FrenchFormat.number(it, 3) } ?: "—") +
                        (selectedBio.lastDay?.let { d -> tr(" le ", " on ") + runCatching { FrenchDates.day(java.time.LocalDate.parse(d)) }.getOrDefault(d) } ?: ""),
                ),
                dot = BIO_COLOR,
                button = tr("Ouvrir la fiche", "Open the record"),
                onClose = { selectedId = null },
                onOpen = { onOpenQuality(selectedBio.code) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (selectedFish != null) {
            val cls = selectedFish.lastClass?.let { fr.hydroscope.core.hydrology.QualityClass.entries.getOrNull(it - 1) }
            SelectionCard(
                title = selectedFish.libelle?.let { FrenchFormat.placeName(it) } ?: selectedFish.code,
                lines = listOf(
                    listOfNotNull(selectedFish.coursEau, selectedFish.commune?.let { FrenchFormat.placeName(it) }, selectedFish.departement?.let { "($it)" }).joinToString(" · "),
                    tr("Poissons · IPR ", "Fish · IPR ") + (selectedFish.lastValue?.let { FrenchFormat.number(it, 1) } ?: "—") + (cls?.let { " (${it.label.lowercase()})" } ?: "") +
                        (selectedFish.lastDay?.let { d -> tr(" le ", " on ") + runCatching { FrenchDates.day(java.time.LocalDate.parse(d)) }.getOrDefault(d) } ?: ""),
                ),
                dot = FISH_COLOR,
                button = tr("Ouvrir la fiche", "Open the record"),
                onClose = { selectedId = null },
                onOpen = { onOpenQuality(selectedFish.code) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (selectedTemp != null) {
            SelectionCard(
                title = selectedTemp.libelle?.let { FrenchFormat.placeName(it) } ?: selectedTemp.code,
                lines = listOf(
                    listOfNotNull(selectedTemp.coursEau, selectedTemp.commune?.let { FrenchFormat.placeName(it) }, selectedTemp.departement?.let { "($it)" }).joinToString(" · "),
                    ui.tempLast?.get(selectedTemp.code)?.let { d ->
                        tr("Mesures publiées au moins jusqu'au {0}", "Measurements published at least until {0}", (runCatching { FrenchDates.day(java.time.LocalDate.parse(d)) }.getOrDefault(d)))
                    } ?: tr("Température de l'eau · station {0}", "Water temperature · station {0}", selectedTemp.code),
                ),
                dot = TEMP_COLOR,
                button = tr("Ouvrir la fiche température", "Open the temperature record"),
                onClose = { selectedId = null },
                onOpen = { onOpenTemperature(selectedTemp.code) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // Piézomètre sélectionné.
        if (selectedPiezo != null) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                tr("Nappe · {0}", "Groundwater · {0}", selectedPiezo.name) + (selectedPiezo.departement?.let { " ($it)" } ?: ""),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            selectedPiezo.nappeShort?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                            Text(
                                listOfNotNull(selectedPiezo.codeBss, selectedPiezo.lastDate?.let { tr("dernière mesure {0}", "latest measurement {0}", it) }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { selectedId = null }) { Icon(Icons.Outlined.Close, contentDescription = tr("Fermer", "Close")) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { onOpenPiezo(selectedPiezo.bssId) }, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Ouvrir la fiche du piézomètre", "Open the piezometer record"))
                    }
                }
            }
        }

        // Station sélectionnée.
        if (selected != null) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                selected.riverLabel?.let { FrenchFormat.placeName(it) } ?: selected.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(selected.label, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val place = listOfNotNull(
                                selected.communeLabel?.let { FrenchFormat.placeName(it) },
                                selected.departmentCode?.let { "($it)" },
                            ).joinToString(" ")
                            Text(
                                listOf(place, selected.id.code).filter { it.isNotBlank() }.joinToString(" · ") +
                                    if (selected.active == false) tr(" · station fermée", " · station closed") else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { selectedId = null }) { Icon(Icons.Outlined.Close, contentDescription = tr("Fermer", "Close")) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { onOpenStation(selected.id.toString()) }, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Ouvrir la fiche de la station", "Open the station record"))
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionCard(
    title: String,
    lines: List<String>,
    dot: Color,
    button: String,
    onClose: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = modifier.padding(12.dp).fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 6.dp).size(12.dp).background(dot, CircleShape))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    lines.filter { it.isNotBlank() }.forEachIndexed { i, l ->
                        Text(
                            l,
                            style = if (i == 0) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                            color = if (i == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = tr("Fermer", "Close")) }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { Text(button) }
        }
    }
}
