package fr.hydroscope.app.feature.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.data.StationPin
import fr.hydroscope.core.designsystem.HydroCard
import fr.hydroscope.core.designsystem.Spacing
import fr.hydroscope.core.hydrology.RiverNeighbors
import fr.hydroscope.core.model.GeoPoint
import fr.hydroscope.core.model.i18n.tr
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Station proche de la position du téléphone, avec sa distance à vol d'oiseau. */
internal data class NearbyStation(val pin: StationPin, val km: Double)

/** Les [n] stations en service les plus proches de [here] (calcul sur le téléphone, référentiel local). */
internal fun nearestStations(pins: List<StationPin>, here: GeoPoint, n: Int = 5): List<NearbyStation> =
    pins.asSequence()
        .filter { it.active != false }
        .mapNotNull { p -> RiverNeighbors.crowFliesKm(here, GeoPoint(p.latitude, p.longitude))?.let { NearbyStation(p, it) } }
        .sortedBy { it.km }
        .take(n)
        .toList()

/**
 * Bouton « Stations près de moi » de l'accueil vide. Position approximative demandée seulement à
 * l'appui ; elle sert au calcul sur le téléphone et n'est ni enregistrée ni envoyée.
 */
@Composable
internal fun NearbyStationsButton(onOpenStation: (String) -> Unit) {
    val context = LocalContext.current
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<NearbyStation>>(emptyList()) }

    fun search() {
        loading = true
        message = null
        scope.launch {
            val here = currentApproxLocation(context)
            if (here == null) {
                message = tr(
                    "Position indisponible : vérifiez que la localisation du téléphone est activée.",
                    "Location unavailable: check that the phone's location is turned on.",
                )
            } else {
                var pins = container.stations.pins()
                if (pins.isEmpty()) {
                    container.stations.syncReferential(force = false)
                    pins = container.stations.pins()
                }
                results = nearestStations(pins, GeoPoint(here.latitude, here.longitude))
                if (results.isEmpty()) message = tr("Liste des stations indisponible (connexion ?). Réessayez plus tard.", "Station list unavailable (connection?). Try again later.")
            }
            loading = false
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) search() else message = tr(
            "Sans accès à la position, utilisez la recherche ou la carte.",
            "Without location access, use search or the map.",
        )
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedButton(
            enabled = !loading,
            onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) search()
                else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            },
        ) { Text(tr("Stations près de moi", "Stations near me")) }
        if (loading) CircularProgressIndicator(Modifier.padding(top = Spacing.sm))
        message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.sm))
        }
    }
    if (results.isNotEmpty()) {
        HydroCard(Modifier.padding(top = Spacing.md)) {
            Text(tr("Stations les plus proches", "Nearest stations"), style = MaterialTheme.typography.titleMedium)
            results.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenStation(r.pin.id.toString()) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(r.pin.label, style = MaterialTheme.typography.bodyMedium)
                        r.pin.riverLabel?.takeIf { it.isNotBlank() }?.let {
                            Text(FrenchFormat.placeName(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(
                        tr("{0} km", "{0} km", if (r.km < 10) "%.1f".format(fr.hydroscope.core.model.i18n.Lang.locale, r.km) else "%.0f".format(r.km)),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                tr("Touchez une station, puis l'étoile pour la suivre. Distances à vol d'oiseau.", "Tap a station, then the star to follow it. Straight-line distances."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Position approximative : la plus récente connue, sinon une mesure fraîche (15 s maximum). */
@SuppressLint("MissingPermission")
private suspend fun currentApproxLocation(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
    val recent = providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
        .maxByOrNull { it.time }
    if (recent != null && System.currentTimeMillis() - recent.time < 30 * 60_000L) return recent
    val provider = providers.firstOrNull { p -> runCatching { lm.isProviderEnabled(p) }.getOrDefault(false) && p != LocationManager.PASSIVE_PROVIDER }
    val fresh = if (provider != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Location?> { cont ->
                val cancel = android.os.CancellationSignal()
                cont.invokeOnCancellation { cancel.cancel() }
                runCatching {
                    lm.getCurrentLocation(provider, cancel, ContextCompat.getMainExecutor(context)) { loc -> if (cont.isActive) cont.resume(loc) }
                }.onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
    } else null
    return fresh ?: recent
}
