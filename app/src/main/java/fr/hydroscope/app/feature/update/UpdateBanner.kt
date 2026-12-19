package fr.hydroscope.app.feature.update

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import fr.hydroscope.core.model.i18n.tr

/**
 * Bandeau d'accueil « mise à jour disponible » : Google Play indique s'il existe une version plus
 * récente que celle installée (appli installée depuis Google Play uniquement ; rien pour un APK perso).
 */
@Composable
fun UpdateBanner() {
    if (android.os.Build.FINGERPRINT == "robolectric") return
    val context = LocalContext.current
    val manager: AppUpdateManager? = remember { runCatching { AppUpdateManagerFactory.create(context) }.getOrNull() }
    var info by remember { mutableStateOf<AppUpdateInfo?>(null) }
    LaunchedEffect(manager) {
        runCatching {
            manager?.appUpdateInfo?.addOnSuccessListener { i ->
                info = i.takeIf {
                    it.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE ||
                        it.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                }
            }
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }
    val current = info ?: return

    fun openStore() {
        val id = context.packageName
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("Une nouvelle version de HydroScope est disponible.", "A new version of HydroScope is available."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Button(onClick = {
                val started = manager != null && current.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) && runCatching {
                    manager.startUpdateFlowForResult(current, launcher, AppUpdateOptions.defaultOptions(AppUpdateType.IMMEDIATE))
                }.getOrDefault(false)
                if (!started) openStore()
            }) { Text(tr("Mettre à jour", "Update")) }
        }
    }
}
