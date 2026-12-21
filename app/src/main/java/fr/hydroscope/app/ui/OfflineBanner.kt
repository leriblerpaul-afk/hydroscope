package fr.hydroscope.app.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.hydroscope.core.model.i18n.tr

/**
 * Bandeau « hors connexion » au-dessus de la barre d'onglets. Les écrans affichent alors les
 * dernières données enregistrées sur le téléphone, avec leur heure de mesure.
 */
@Composable
fun OfflineBanner() {
    if (android.os.Build.FINGERPRINT == "robolectric") return
    val context = LocalContext.current
    val cm = remember { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager } ?: return
    var online by remember { mutableStateOf(cm.isOnline()) }
    DisposableEffect(cm) {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = cm.isOnline() }
            override fun onLost(network: Network) { online = cm.isOnline() }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { online = cm.isOnline() }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }
        onDispose { runCatching { cm.unregisterNetworkCallback(cb) } }
    }
    AnimatedVisibility(visible = !online) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.inverseSurface).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                tr("Hors connexion : dernières données enregistrées affichées, avec leur heure de mesure.", "Offline: latest saved data shown, with their measurement time."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.inverseOnSurface,
            )
        }
    }
}

private fun ConnectivityManager.isOnline(): Boolean = runCatching {
    val caps = getNetworkCapabilities(activeNetwork) ?: return@runCatching false
    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}.getOrDefault(true)
