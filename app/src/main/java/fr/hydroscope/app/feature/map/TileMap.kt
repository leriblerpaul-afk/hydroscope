package fr.hydroscope.app.feature.map

import fr.hydroscope.core.model.i18n.tr
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

const val MIN_ZOOM = 4.0

/** Projection Web Mercator (pixels « monde » de 256 px au niveau 0). */
object WebMercator {
    fun worldX(lon: Double, zoom: Double) = (lon + 180.0) / 360.0 * 256.0 * 2.0.pow(zoom)
    fun worldY(lat: Double, zoom: Double): Double {
        val r = Math.toRadians(lat)
        return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * 256.0 * 2.0.pow(zoom)
    }
    fun lon(wx: Double, zoom: Double) = wx / (256.0 * 2.0.pow(zoom)) * 360.0 - 180.0
    fun lat(wy: Double, zoom: Double): Double {
        val n = PI - 2.0 * PI * wy / (256.0 * 2.0.pow(zoom))
        return Math.toDegrees(atan(0.5 * (exp(n) - exp(-n))))
    }
}

/** Couche WMTS de la Géoplateforme IGN (identifiant, format, style, jeu de matrices, zooms servis). */
data class WmtsLayer(val id: String, val format: String, val style: String, val matrixSet: String, val minZoom: Int, val maxZoom: Int)

enum class BaseLayer(val label: String, val layer: String, val format: String, val maxZoom: Int) {
    GRIS(tr("Plan gris", "Grey map"), "GEOGRAPHICALGRIDSYSTEMS.PLANIGNV2", "image/png", 18),
    PLAN(tr("Plan IGN", "IGN map"), "GEOGRAPHICALGRIDSYSTEMS.PLANIGNV2", "image/png", 18),
    PHOTO(tr("Photo", "Photo"), "ORTHOIMAGERY.ORTHOPHOTOS", "image/jpeg", 18),
    ;

    val wmts: WmtsLayer get() = WmtsLayer(layer, format, "normal", "PM", 0, maxZoom)
}

/**
 * Cours d'eau de l'IGN (couche « Hydrographie », fond transparent). Constaté en CI le 10/12/2026 :
 * image/png, style « normal », jeu de matrices PM_6_18 (zooms 6 à 18).
 */
val HYDROGRAPHY = WmtsLayer("HYDROGRAPHY.HYDROGRAPHY", "image/png", "normal", "PM_6_18", 6, 18)

/** État de la carte : centre et niveau de zoom (décimal). */
@Stable
class MapState(lon: Double, lat: Double, zoom: Double) {
    var lon by mutableDoubleStateOf(lon)
    var lat by mutableDoubleStateOf(lat)
    var zoom by mutableDoubleStateOf(zoom)
    var size by androidx.compose.runtime.mutableStateOf(IntSize.Zero)

    fun projector() = Projector(lon, lat, zoom, size)

    private var pendingFit: DoubleArray? = null
    /** Marges (px) réservées en haut et en bas (boutons, panneau) lors du cadrage. */
    var fitTop = 0f
    var fitBottom = 0f

    /** Cadre l'emprise dès que la taille de la carte est connue. */
    fun requestFit(w: Double, s: Double, e: Double, n: Double) {
        pendingFit = doubleArrayOf(w, s, e, n)
        if (size.width > 0) applyPendingFit()
    }

    fun applyPendingFit() {
        val f = pendingFit ?: return
        if (size.width == 0) return
        pendingFit = null
        fit(f[0], f[1], f[2], f[3])
    }

    /** Ajuste la vue pour contenir l'emprise (ouest, sud, est, nord). */
    fun fit(w: Double, s: Double, e: Double, n: Double, padPx: Float = 24f) {
        if (size.width == 0) return
        val spanX = WebMercator.worldX(e, 0.0) - WebMercator.worldX(w, 0.0)
        val spanY = WebMercator.worldY(s, 0.0) - WebMercator.worldY(n, 0.0)
        val availH = (size.height - fitTop - fitBottom - 2 * padPx).coerceAtLeast(100f)
        val z = min(log2((size.width - 2 * padPx) / spanX), log2(availH / spanY)).coerceIn(MIN_ZOOM, 16.0)
        // centre décalé pour tenir compte des marges haut/bas
        val cyWorld = (WebMercator.worldY(n, z) + WebMercator.worldY(s, z)) / 2 + (fitBottom - fitTop) / 2
        zoom = z
        lon = (w + e) / 2
        lat = WebMercator.lat(cyWorld, z)
    }
}

/** Conversion géographique ↔ écran pour un état de carte figé. */
class Projector(val lon: Double, val lat: Double, val zoom: Double, val size: IntSize) {
    private val cx = WebMercator.worldX(lon, zoom)
    private val cy = WebMercator.worldY(lat, zoom)
    fun toScreen(lon: Double, lat: Double) = Offset(
        (WebMercator.worldX(lon, zoom) - cx + size.width / 2.0).toFloat(),
        (WebMercator.worldY(lat, zoom) - cy + size.height / 2.0).toFloat(),
    )
    fun toLonLat(p: Offset) = WebMercator.lon(cx + p.x - size.width / 2.0, zoom) to WebMercator.lat(cy + p.y - size.height / 2.0, zoom)
}

/**
 * Chargeur de tuiles IGN Géoplateforme (WMTS public, sans clé ; données sous Licence Ouverte
 * Etalab 2.0) : cache disque HTTP + cache mémoire, au plus 6 téléchargements simultanés.
 */
object IgnTiles {
    /**
     * Cache mémoire mesuré en octets (une tuile décodée ≈ 256 Ko). Ancienne limite de 160 tuiles :
     * sur un grand écran, fond + cours d'eau demandaient plus de 160 tuiles à la fois ; elles
     * s'évinçaient mutuellement et se rechargeaient sans fin (carte vide).
     */
    private val cache = object : LruCache<String, ImageBitmap>(cacheBytes()) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    @Volatile var loaded = 0
        private set
    @Volatile var failed = 0
        private set
    @Volatile var lastError: String? = null
        private set
    @Volatile private var lastFailureAt = 0L
    @Volatile private var lastSuccessAt = 0L
    private val pending = ConcurrentHashMap.newKeySet<String>()
    /** Dernier instant où chaque tuile a été demandée par l'écran (pour ignorer les demandes périmées). */
    private val wantedAt = ConcurrentHashMap<String, Long>()
    /** Tuiles en échec : pas de nouvel essai avant [RETRY_MS]. */
    private val failedAt = ConcurrentHashMap<String, Long>()
    private val sem = Semaphore(6)
    @Volatile private var client: OkHttpClient? = null

    private const val STALE_MS = 1_500L
    private const val RETRY_MS = 4_000L

    private fun cacheBytes(): Int =
        (Runtime.getRuntime().maxMemory() / 6).coerceIn(16L * 1024 * 1024, 96L * 1024 * 1024).toInt()

    fun init(base: OkHttpClient, cacheDir: File) {
        if (client != null) return
        client = base.newBuilder().cache(Cache(File(cacheDir, "tiles"), 80L * 1024 * 1024)).build()
    }

    fun url(layer: WmtsLayer, z: Int, x: Int, y: Int) =
        "https://data.geopf.fr/wmts?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0&LAYER=${layer.id}&STYLE=${layer.style}" +
            "&TILEMATRIXSET=${layer.matrixSet}&TILEMATRIX=$z&TILEROW=$y&TILECOL=$x&FORMAT=${layer.format}"

    fun get(key: String): ImageBitmap? = cache.get(key)

    /** Diagnostic (tests) : tuiles en mémoire et en cours pour une couche. */
    fun countFor(layerId: String): Pair<Int, Int> = cache.snapshot().keys.count { it.startsWith("$layerId/") } to pending.count { it.startsWith("$layerId/") }

    /** Erreur à signaler si les dernières tuiles ont échoué sans aucun succès depuis (10 s). */
    fun recentError(now: Long = System.currentTimeMillis()): String? =
        lastError.takeIf { now - lastFailureAt < 10_000 && lastFailureAt > lastSuccessAt }

    fun request(scope: CoroutineScope, layer: WmtsLayer, z: Int, x: Int, y: Int, onLoaded: () -> Unit) {
        val key = "${layer.id}/$z/$x/$y"
        val now = System.currentTimeMillis()
        wantedAt[key] = now
        val c = client ?: return
        if (cache.get(key) != null) return
        failedAt[key]?.let { if (now - it < RETRY_MS) return }
        if (!pending.add(key)) return
        val job = scope.launch {
            // Pendant un zoom rapide, des centaines de tuiles intermédiaires sont demandées : celles
            // qui ne sont plus à l'écran au moment de leur tour sont abandonnées, sinon elles
            // bloquent la file et plus rien ne s'affiche.
            sem.withPermit {
                if (System.currentTimeMillis() - (wantedAt[key] ?: 0L) > STALE_MS) return@withPermit
                try {
                    val bmp = withContext(Dispatchers.IO) {
                        c.newCall(Request.Builder().url(url(layer, z, x, y)).build()).execute().use { r ->
                            if (!r.isSuccessful) {
                                lastError = "HTTP ${r.code}"
                                null
                            } else {
                                r.body?.bytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) ?: run { lastError = tr("décodage", "decoding"); null } }
                            }
                        }
                    }
                    if (bmp != null) {
                        cache.put(key, bmp.asImageBitmap()); loaded++; failedAt.remove(key)
                        lastSuccessAt = System.currentTimeMillis()
                    } else {
                        fail(key)
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    lastError = if (e is java.net.UnknownHostException) {
                        tr("adresse data.geopf.fr introuvable depuis ce téléphone : connexion, « DNS privé » ou bloqueur de publicités", "data.geopf.fr address not found from this phone: connection, “Private DNS” or ad blocker")
                    } else {
                        e.javaClass.simpleName + (e.message?.let { ": $it" } ?: "")
                    }
                    fail(key)
                }
            }
        }
        // Libère la tuile même si la tâche est annulée avant d'avoir démarré (écran quitté).
        job.invokeOnCompletion { pending.remove(key); onLoaded() }
        // Après un échec, redessiner plus tard pour réessayer même si la carte ne bouge pas.
        job.invokeOnCompletion {
            if (failedAt.containsKey(key)) scope.launch { kotlinx.coroutines.delay(RETRY_MS + 100); onLoaded() }
        }
    }

    private fun fail(key: String) {
        failed++
        val now = System.currentTimeMillis()
        failedAt[key] = now
        lastFailureAt = now
    }
}

/** Tuiles (z, x, y) nécessaires pour couvrir l'écran. */
fun visibleTiles(lon: Double, lat: Double, zoom: Double, size: IntSize, maxZoom: Int, minZoom: Int = 0): List<Triple<Int, Int, Int>> {
    if (size.width == 0 || size.height == 0) return emptyList()
    val z = floor(zoom).toInt().coerceIn(minZoom, maxZoom)
    val scale = 2.0.pow(zoom - z)
    val tileSize = 256.0 * scale
    val left = WebMercator.worldX(lon, z.toDouble()) * scale - size.width / 2
    val top = WebMercator.worldY(lat, z.toDouble()) * scale - size.height / 2
    val n = 1 shl z
    val out = ArrayList<Triple<Int, Int, Int>>()
    for (ty in floor(top / tileSize).toInt()..floor((top + size.height) / tileSize).toInt()) {
        if (ty !in 0 until n) continue
        for (tx in floor(left / tileSize).toInt()..floor((left + size.width) / tileSize).toInt()) out += Triple(z, ((tx % n) + n) % n, ty)
    }
    return out
}

private val GREY = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.1f) })
private val RIVER_TINT = ColorFilter.tint(Color(0xFF1C6FC4), androidx.compose.ui.graphics.BlendMode.SrcIn)

/**
 * Carte à tuiles IGN (Web Mercator) : déplacement et zoom à deux doigts, toucher → [onTap].
 * [overlay] dessine les couches par-dessus, avec le projecteur courant.
 */
@Composable
fun TileMap(
    state: MapState,
    base: BaseLayer,
    modifier: Modifier = Modifier,
    onTap: (Double, Double) -> Unit = { _, _ -> },
    onLongPress: ((Double, Double) -> Unit)? = null,
    overlay: DrawScope.(Projector) -> Unit = {},
    /** Couche de tuiles transparente dessinée sur le fond, sous [overlay] (ex. cours d'eau). */
    tileOverlay: WmtsLayer? = null,
    attribution: String = "© IGN",
    content: @Composable BoxScope.() -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    // Les gestes sont installés une fois (clé : l'état de la carte) : ils doivent appeler les
    // DERNIERS rappels reçus, sinon un toucher utilise les points de la couche affichée au départ.
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentMaxZoom by rememberUpdatedState(base.maxZoom)
    // Demande des tuiles visibles dès que la vue change (indépendamment du dessin).
    val needed by remember(base) {
        androidx.compose.runtime.derivedStateOf { visibleTiles(state.lon, state.lat, state.zoom, state.size, base.maxZoom) }
    }
    LaunchedEffect(needed, base) {
        needed.forEach { (z, x, y) -> IgnTiles.request(scope, base.wmts, z, x, y) { tick++ } }
    }
    // Même chose pour le calque de tuiles (cours d'eau) : demandé dès que la vue change.
    val neededOverlay by remember(tileOverlay) {
        androidx.compose.runtime.derivedStateOf {
            tileOverlay?.let { visibleTiles(state.lon, state.lat, state.zoom, state.size, it.maxZoom, it.minZoom) }.orEmpty()
        }
    }
    LaunchedEffect(neededOverlay, tileOverlay) {
        val l = tileOverlay ?: return@LaunchedEffect
        neededOverlay.forEach { (z, x, y) -> IgnTiles.request(scope, l, z, x, y) { tick++ } }
    }
    Box(
        modifier
            .clipToBounds() // les tuiles débordent de l'écran : ne jamais dessiner par-dessus les onglets
            .background(Color(0xFFE9E7E2))
            .semantics { contentDescription = tr("Carte des stations", "Station map") },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged { state.size = it; state.applyPendingFit() }
                .pointerInput(state) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val p = state.projector()
                        val (aLon, aLat) = p.toLonLat(centroid)
                        val newZoom = (state.zoom + log2(zoom.toDouble())).coerceIn(MIN_ZOOM, currentMaxZoom.toDouble())
                        // garder le point sous les doigts immobile pendant le zoom, puis appliquer le déplacement
                        val ax = WebMercator.worldX(aLon, newZoom); val ay = WebMercator.worldY(aLat, newZoom)
                        val cx = ax - (centroid.x - state.size.width / 2.0) - pan.x
                        val cy = ay - (centroid.y - state.size.height / 2.0) - pan.y
                        state.zoom = newZoom
                        state.lon = WebMercator.lon(cx, newZoom)
                        state.lat = WebMercator.lat(cy, newZoom).coerceIn(-85.0, 85.0)
                    }
                }
                .pointerInput(state, onLongPress != null) {
                    detectTapGestures(
                        onLongPress = if (onLongPress == null) null else { off: Offset ->
                            val (lo, la) = state.projector().toLonLat(off)
                            currentOnLongPress?.invoke(lo, la)
                        },
                    ) { off -> val (lo, la) = state.projector().toLonLat(off); currentOnTap(lo, la) }
                },
        ) {
            @Suppress("UNUSED_EXPRESSION") tick
            drawTiles(state, base.wmts, scope, { tick++ }, if (base == BaseLayer.GRIS) GREY else null, if (base == BaseLayer.GRIS) 0.85f else 1f)
            // Cours d'eau IGN (bleu clair d'origine) renforcés en bleu soutenu pour rester lisibles sur le plan gris.
            tileOverlay?.let { drawTiles(state, it, scope, { tick++ }, RIVER_TINT, 0.95f) }
            overlay(state.projector())
        }
        // Fond de carte en échec (réseau, serveur IGN) : le dire au lieu de laisser une carte vide.
        val tileError = tick.let { IgnTiles.recentError() }
        if (tileError != null) {
            Text(
                tr("Fond de carte IGN injoignable ({0}) · nouvel essai automatique", "IGN base map unreachable ({0}) · retrying automatically", tileError),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                    .background(Color(0xCC5A1A1A), MaterialTheme.shapes.small).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Text(
            attribution,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF333333),
            modifier = Modifier.align(Alignment.BottomEnd).background(Color.White.copy(alpha = 0.75f)).padding(horizontal = 4.dp, vertical = 1.dp),
        )
        content()
    }
}

/** Dessine les tuiles d'une couche WMTS (demande celles qui manquent). */
private fun DrawScope.drawTiles(
    state: MapState,
    layer: WmtsLayer,
    scope: CoroutineScope,
    onLoaded: () -> Unit,
    colorFilter: ColorFilter?,
    alpha: Float,
) {
    val z = floor(state.zoom).toInt().coerceIn(layer.minZoom, layer.maxZoom)
    val scale = 2.0.pow(state.zoom - z)
    val tileSize = 256.0 * scale
    val cx = WebMercator.worldX(state.lon, z.toDouble()) * scale
    val cy = WebMercator.worldY(state.lat, z.toDouble()) * scale
    val left = cx - size.width / 2; val top = cy - size.height / 2
    val x0 = floor(left / tileSize).toInt(); val y0 = floor(top / tileSize).toInt()
    val x1 = floor((left + size.width) / tileSize).toInt(); val y1 = floor((top + size.height) / tileSize).toInt()
    val n = 1 shl z
    for (ty in y0..y1) for (tx in x0..x1) {
        if (ty !in 0 until n) continue
        val wx = ((tx % n) + n) % n
        val img = IgnTiles.get("${layer.id}/$z/$wx/$ty")
        val dx = (tx * tileSize - left).toFloat(); val dy = (ty * tileSize - top).toFloat()
        val sz = (tileSize + 0.75).toInt()
        if (img != null) {
            drawImage(img, dstOffset = IntOffset(dx.toInt(), dy.toInt()), dstSize = IntSize(sz, sz), colorFilter = colorFilter, alpha = alpha)
        } else {
            // En attendant, agrandir une tuile d'un niveau moins détaillé déjà chargée (jamais de vide).
            drawParent(layer, z, wx, ty, IntOffset(dx.toInt(), dy.toInt()), sz, colorFilter, alpha)
            IgnTiles.request(scope, layer, z, wx, ty, onLoaded)
        }
    }
}

/** Dessine la portion d'une tuile parente (jusqu'à 4 niveaux au-dessus) qui couvre la tuile (z, x, y). */
private fun DrawScope.drawParent(layer: WmtsLayer, z: Int, x: Int, y: Int, dst: IntOffset, sz: Int, colorFilter: ColorFilter?, alpha: Float) {
    for (d in 1..4) {
        val pz = z - d
        if (pz < layer.minZoom) return
        val px = x shr d; val py = y shr d
        val img = IgnTiles.get("${layer.id}/$pz/$px/$py") ?: continue
        val part = 256 shr d
        if (part < 8) return
        val sx = (x - (px shl d)) * part; val sy = (y - (py shl d)) * part
        drawImage(
            img, srcOffset = IntOffset(sx, sy), srcSize = IntSize(part, part),
            dstOffset = dst, dstSize = IntSize(sz, sz), colorFilter = colorFilter, alpha = alpha,
        )
        return
    }
}
