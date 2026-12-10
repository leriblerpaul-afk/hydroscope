package fr.hydroscope.app.feature.radar

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.BuildConfig
import fr.hydroscope.app.feature.map.BaseLayer
import fr.hydroscope.app.feature.map.IgnTiles
import fr.hydroscope.app.feature.map.MapState
import fr.hydroscope.app.feature.map.TileMap
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.ui.ScreenScaffold
import fr.hydroscope.app.util.shortCause
import fr.hydroscope.core.network.JsonHttp
import fr.hydroscope.data.hubeau.RadarIndex
import fr.hydroscope.data.hubeau.RadarRelayApi
import fr.hydroscope.data.hubeau.latestAgeMinutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

// ---------------------------------------------------------------------------------------------
// Radar de pluie : images « lame d'eau » de Météo-France publiées par le relais HydroScope
// (tools/radar-relay). Aucune clé dans l'application ; uniquement des observations datées.
// ---------------------------------------------------------------------------------------------

/** Adresse du relais (fichier config/radar-relay-url.txt) ; vide tant qu'il n'est pas en service. */
val RADAR_RELAY_URL: String get() = BuildConfig.RADAR_RELAY_URL.trim()

/** Image affichée : toujours accompagnée de l'index de l'image qu'elle représente vraiment. */
data class RadarShown(val frameIndex: Int, val image: ImageBitmap)

data class RadarUiState(
    val loading: Boolean = true,
    val index: RadarIndex? = null,
    val error: String? = null,
    /** Image demandée (curseur). */
    val selected: Int = 0,
    val shown: RadarShown? = null,
    val playing: Boolean = false,
    val opacity: Float = 0.75f,
    val frameError: String? = null,
)

class RadarViewModel(c: AppContainer, cacheDir: File, private val baseUrl: String) : ViewModel() {
    private val client: OkHttpClient = c.httpClient.newBuilder().cache(Cache(File(cacheDir, "radar"), 40L * 1024 * 1024)).build()
    private val api = RadarRelayApi(JsonHttp(client, maxConcurrentRequests = 2), baseUrl)
    private val bytes = ConcurrentHashMap<String, ByteArray>()
    private val decoded = LruCache<String, ImageBitmap>(4)
    private val _state = MutableStateFlow(RadarUiState())
    val state: StateFlow<RadarUiState> = _state
    private var loadJob: Job? = null
    private var prefetchJob: Job? = null

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = it.index == null, error = null) }
            val r = runCatching { api.index() }
            val idx = r.getOrNull()
            _state.update { st ->
                if (idx == null) {
                    st.copy(loading = false, error = "Relais radar injoignable (${r.exceptionOrNull()?.shortCause() ?: "erreur"}).")
                } else {
                    val wasLatest = st.index == null || st.selected >= (st.index.frames.size - 1)
                    st.copy(
                        loading = false, index = idx, error = null,
                        selected = if (wasLatest) (idx.frames.size - 1).coerceAtLeast(0) else st.selected.coerceIn(0, (idx.frames.size - 1).coerceAtLeast(0)),
                    )
                }
            }
            idx?.let { i ->
                val keep = i.frames.map { it.url }.toSet()
                bytes.keys.retainAll(keep)
                show(_state.value.selected)
                prefetch(i)
            }
        }
    }

    private fun prefetch(i: RadarIndex) {
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            for (f in i.frames.asReversed()) {
                if (!isActive) break
                runCatching { download(f.url) }
            }
        }
    }

    private suspend fun download(url: String): ByteArray = bytes[url] ?: withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("HTTP ${r.code}")
            r.body?.bytes() ?: throw IllegalStateException("réponse vide")
        }
    }.also { bytes[url] = it }

    private suspend fun bitmap(url: String): ImageBitmap = decoded.get(url) ?: run {
        val b = download(url)
        withContext(Dispatchers.Default) {
            BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() ?: throw IllegalStateException("image illisible")
        }.also { decoded.put(url, it) }
    }

    fun select(i: Int) {
        val n = _state.value.index?.frames?.size ?: return
        if (n == 0) return
        val k = i.coerceIn(0, n - 1)
        _state.update { it.copy(selected = k) }
        show(k)
    }

    private fun show(k: Int) {
        val frame = _state.value.index?.frames?.getOrNull(k) ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val r = runCatching { bitmap(frame.url) }
            val img = r.getOrNull()
            _state.update {
                if (img != null && it.selected == k) it.copy(shown = RadarShown(k, img), frameError = null)
                else if (img == null) it.copy(frameError = "Image du ${radarTime(frame.time)} non chargée (${r.exceptionOrNull()?.shortCause() ?: "erreur"}).")
                else it
            }
        }
    }

    fun latest() { _state.update { it.copy(playing = false) }; select(Int.MAX_VALUE) }
    fun togglePlay() { _state.update { it.copy(playing = !it.playing) } }
    fun setOpacity(v: Float) { _state.update { it.copy(opacity = v) } }

    /** Un pas d'animation : image suivante, retour au début après la dernière. */
    fun step() {
        val st = _state.value
        val n = st.index?.frames?.size ?: return
        if (n == 0) return
        select(if (st.selected >= n - 1) 0 else st.selected + 1)
    }
}

private val PARIS: ZoneId = ZoneId.of("Europe/Paris")
private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM, HH'h'mm", Locale.FRANCE)
private val HOUR_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH'h'mm", Locale.FRANCE)

fun radarTime(t: Instant): String = TIME_FMT.format(t.atZone(PARIS))
fun radarHour(t: Instant): String = HOUR_FMT.format(t.atZone(PARIS))

@Composable
fun RadarScreen(onOpenStation: (String) -> Unit) {
    val url = RADAR_RELAY_URL
    if (url.isEmpty()) {
        fr.hydroscope.app.feature.explore.ComingSoonScreen(
            title = "Radar de pluie",
            message = "Le radar de pluie (images Météo-France) passe par un petit serveur gratuit, le « relais », " +
                "qui garde la clé Météo-France hors de l'application. Il s'affichera ici dès que ce relais sera en service.",
        )
        return
    }
    val container = LocalAppContainer.current
    val context = LocalContext.current
    remember { IgnTiles.init(container.httpClient, context.cacheDir) }
    val vm: RadarViewModel = viewModel { RadarViewModel(container, context.cacheDir, url) }
    val st by vm.state.collectAsState()
    val favorites by remember { container.favorites.observe() }.collectAsState(initial = emptyList())
    val pins by androidx.compose.runtime.produceState(initialValue = emptyList<Pair<String, fr.hydroscope.core.model.GeoPoint>>(), favorites) {
        value = container.stations.getAll(favorites).mapNotNull { s -> s.location?.let { s.id.toString() to it } }
    }
    LaunchedEffect(st.playing) {
        while (st.playing) {
            val last = st.index?.frames?.size?.let { st.selected >= it - 1 } == true
            delay(if (last) 1600 else 700)
            vm.step()
        }
    }
    // Nouvelle image toutes les 5 minutes côté Météo-France : index relu régulièrement.
    LaunchedEffect(Unit) {
        while (true) {
            delay(5 * 60_000L)
            vm.refresh()
        }
    }
    RadarContent(
        st = st,
        pins = pins.map { it.second.longitude to it.second.latitude },
        onSelect = vm::select,
        onTogglePlay = vm::togglePlay,
        onLatest = vm::latest,
        onOpacity = vm::setOpacity,
        onRefresh = vm::refresh,
        onTapPin = { i -> pins.getOrNull(i)?.let { onOpenStation(it.first) } },
    )
}

/** Affichage seul (sans réseau), utilisé aussi par les tests avec des données fictives. */
@Composable
fun RadarContent(
    st: RadarUiState,
    pins: List<Pair<Double, Double>>,
    onSelect: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onLatest: () -> Unit,
    onOpacity: (Float) -> Unit,
    onRefresh: () -> Unit,
    onTapPin: (Int) -> Unit = {},
    now: Instant = Instant.now(),
) {
    val mapState = remember { MapState(2.4, 46.6, 5.5).also { it.requestFit(-5.2, 41.3, 9.6, 51.1) } }
    val idx = st.index
    ScreenScaffold(
        title = "Radar de pluie",
        subtitle = "Observations Météo-France, 2 dernières heures",
        actions = { IconButton(onClick = onRefresh) { Icon(Icons.Filled.Refresh, contentDescription = "Actualiser") } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                TileMap(
                    state = mapState,
                    base = BaseLayer.PLAN,
                    modifier = Modifier.fillMaxSize(),
                    attribution = "© IGN · Radar : Météo-France",
                    onTap = { lon, lat ->
                        val p = mapState.projector()
                        val tap = p.toScreen(lon, lat)
                        val hit = pins.indexOfFirst { (plon, plat) -> (p.toScreen(plon, plat) - tap).getDistance() < 40f }
                        if (hit >= 0) onTapPin(hit)
                    },
                    overlay = { p ->
                        val shown = st.shown
                        if (idx != null && shown != null) {
                            val tl = p.toScreen(idx.west, idx.north)
                            val br = p.toScreen(idx.east, idx.south)
                            drawImage(
                                shown.image,
                                dstOffset = IntOffset(tl.x.toInt(), tl.y.toInt()),
                                dstSize = IntSize((br.x - tl.x).toInt().coerceAtLeast(1), (br.y - tl.y).toInt().coerceAtLeast(1)),
                                alpha = st.opacity,
                                filterQuality = FilterQuality.None,
                            )
                        }
                        val r = 5.dp.toPx()
                        pins.forEach { (lon, lat) ->
                            val o: Offset = p.toScreen(lon, lat)
                            drawCircle(Color.White, r + 2.dp.toPx(), o)
                            drawCircle(Color(0xFF0B3C5D), r, o)
                            drawCircle(Color.White, r * 0.35f, o)
                        }
                    },
                ) {
                    if (st.loading) {
                        CircularProgressIndicator(Modifier.align(Alignment.Center))
                    }
                }
            }
            RadarPanel(st, onSelect, onTogglePlay, onLatest, onOpacity, now)
        }
    }
}

@Composable
private fun RadarPanel(
    st: RadarUiState,
    onSelect: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onLatest: () -> Unit,
    onOpacity: (Float) -> Unit,
    now: Instant,
) {
    val idx = st.index
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            if (st.error != null) {
                Text(st.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                if (idx != null) Text("Les images affichées sont celles déjà reçues, avec leur date.", style = MaterialTheme.typography.bodySmall)
            }
            if (idx != null && idx.frames.isEmpty()) {
                Text("Le relais ne publie aucune image pour le moment.", style = MaterialTheme.typography.bodyMedium)
            }
            if (idx != null && idx.frames.isNotEmpty()) {
                val frames = idx.frames
                val shownFrame = st.shown?.let { frames.getOrNull(it.frameIndex) }
                // Date de l'image réellement dessinée (jamais celle du curseur si l'image n'est pas encore là).
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            shownFrame?.let { "Observation radar : ${radarTime(it.time)}" } ?: "Chargement de l'image…",
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        )
                        val pending = st.shown?.frameIndex != st.selected
                        Text(
                            if (pending) "Chargement de l'image de ${radarHour(frames[st.selected].time)}…"
                            else "Image ${st.selected + 1} sur ${frames.size} · heure de Paris · pluie mesurée, pas une prévision",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalIconButton(onClick = onTogglePlay) {
                        Icon(if (st.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (st.playing) "Pause" else "Lecture")
                    }
                    IconButton(onClick = onLatest) { Icon(Icons.Filled.SkipNext, contentDescription = "Dernière image") }
                }
                val age = idx.latestAgeMinutes(now)
                if (age != null && age > 30) {
                    Text(
                        "Attention : l'image la plus récente date de ${radarTime(frames.last().time)} (il y a ${ageLabel(age)}). Le relais ne s'est pas mis à jour.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (frames.size > 1) {
                    Slider(
                        value = st.selected.toFloat(),
                        onValueChange = { onSelect(Math.round(it)) },
                        valueRange = 0f..(frames.size - 1).toFloat(),
                        steps = (frames.size - 2).coerceAtLeast(0),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(radarHour(frames.first().time), style = MaterialTheme.typography.labelSmall)
                        Text(radarHour(frames.last().time), style = MaterialTheme.typography.labelSmall)
                    }
                }
                st.frameError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Opacité", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(64.dp))
                    Slider(value = st.opacity, onValueChange = onOpacity, valueRange = 0.2f..1f, modifier = Modifier.weight(1f))
                }
                RadarLegend(idx)
                Text(
                    "Source : Météo-France, lame d'eau radar (Licence Ouverte), via le relais HydroScope. " +
                        "Estimation radar de la pluie tombée en 5 minutes, ramenée en mm/h ; elle peut différer des pluviomètres.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun ageLabel(min: Long): String = if (min < 120) "$min min" else "${min / 60} h"

@Composable
private fun RadarLegend(idx: RadarIndex) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(idx.unit ?: "mm/h", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 6.dp))
        idx.legend.forEach { c ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(width = 30.dp, height = 10.dp).background(Color(c.color)))
                Text(c.label, style = MaterialTheme.typography.labelSmall)
            }
        }
        idx.noDataColor?.let { nd ->
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(12.dp).background(Color(nd).copy(alpha = 0.45f)).border(1.dp, Color(nd)))
            Text(" " + (idx.noDataLabel ?: "Pas de donnée"), style = MaterialTheme.typography.labelSmall)
        }
    }
}
