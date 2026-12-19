package fr.hydroscope.app.feature.alerts

import fr.hydroscope.core.model.i18n.tr
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.hydroscope.app.alerts.BackgroundCheck
import fr.hydroscope.core.designsystem.SectionCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern(if (!fr.hydroscope.core.model.i18n.Lang.isFrench) "EEE HH:mm" else "EEE HH'h'mm", fr.hydroscope.core.model.i18n.Lang.locale)

/**
 * « Contrôle appli fermée » : état réel des réglages Android qui bloquent souvent les contrôles en
 * arrière-plan, et liste des derniers contrôles effectués (appli ouverte ou fermée).
 */
@Composable
fun BackgroundCard(showHistory: Boolean = true) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    @Suppress("UNUSED_EXPRESSION") tick
    val exempt = BackgroundCheck.ignoringBatteryOptimizations(ctx)
    val restricted = BackgroundCheck.backgroundRestricted(ctx)
    val bucket = BackgroundCheck.standbyLabel(ctx)
    val runs = BackgroundCheck.history(ctx)
    val closedRuns = runs.count { !it.appVisible }
    val ok = exempt && !restricted
    // Marche à suivre dépliée d'office quand le téléphone limite l'appli.
    var showHelp by remember(ok) { mutableStateOf(!ok) }
    val err = MaterialTheme.colorScheme.error

    SectionCard(tr("Alertes appli fermée", "Alerts with the app closed"), subtitle = tr("Le téléphone vérifie vos seuils environ toutes les 15 min", "The phone checks your thresholds about every 15 min")) {
        if (restricted) {
            Text(tr("Android a restreint HydroScope en arrière-plan : les alertes ne peuvent pas arriver appli fermée.", "Android has restricted HydroScope in the background: alerts cannot arrive with the app closed."), color = err, style = MaterialTheme.typography.bodyMedium)
        } else if (!exempt) {
            Text(
                tr("L'économie de batterie d'Android peut retarder les contrôles de plusieurs heures, ou les bloquer jusqu'à la prochaine ouverture de l'appli.", "Android battery saving may delay checks by several hours, or block them until the app is next opened."),
                color = err, style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Text(tr("HydroScope n'est pas limité par l'optimisation de batterie.", "HydroScope is not limited by battery optimisation."), style = MaterialTheme.typography.bodyMedium)
        }
        bucket?.let { Text(tr("Mise en veille Android : appli {0}.", "Android standby: app {0}.", it), style = MaterialTheme.typography.bodySmall) }

        if (!ok) {
            Button(onClick = { runCatching { ctx.startActivity(BackgroundCheck.appSettings(ctx)) } }, modifier = Modifier.padding(top = 8.dp)) {
                Text(tr("Ouvrir les réglages de HydroScope", "Open HydroScope settings"))
            }
            Text(
                tr("Puis « Batterie » → « Sans restriction » (ou « Non optimisée »). Le nom exact dépend de la marque du téléphone.", "Then “Battery” → “Unrestricted” (or “Not optimised”). The exact name depends on the phone brand."),
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = { runCatching { ctx.startActivity(BackgroundCheck.batteryOptimizationSettings()) } }, modifier = Modifier.padding(top = 4.dp)) {
                Text(tr("Liste « Optimisation de la batterie »", "“Battery optimisation” list"))
            }
        }

        if (showHistory) {
            Text(tr("Derniers contrôles", "Latest checks"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
            if (runs.isEmpty()) {
                Text(tr("Aucun contrôle enregistré depuis cette version.", "No check recorded since this version."), style = MaterialTheme.typography.bodySmall)
            } else {
                runs.take(6).forEach { r ->
                    Text(
                        "• " + HOUR.format(Instant.ofEpochSecond(r.epochSec).atZone(ZoneId.of("Europe/Paris"))) +
                            if (r.appVisible) tr(" · appli ouverte", " · app open") else tr(" · appli fermée", " · app closed"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (runs.size >= 3 && closedRuns == 0) {
                    Text(
                        tr("Aucun contrôle n'a eu lieu appli fermée : le téléphone les bloque. Voir les réglages ci-dessus.", "No check took place with the app closed: the phone blocks them. See the settings above."),
                        color = err, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        TextButton(onClick = { showHelp = !showHelp }) { Text(if (showHelp) tr("Masquer l'aide par marque", "Hide help by brand") else tr("Aide par marque de téléphone", "Help by phone brand")) }
        if (showHelp) {
            Column(Modifier.fillMaxWidth()) {
                listOf(
                    tr("Samsung : Paramètres → Applications → HydroScope → Batterie → « Non restreinte ». Retirez aussi HydroScope des « Applications en veille ».", "Samsung: Settings → Apps → HydroScope → Battery → “Unrestricted”. Also remove HydroScope from “Sleeping apps”."),
                    tr("Xiaomi, Redmi, Poco : Paramètres → Applications → HydroScope → Économiseur de batterie → « Aucune restriction », et activez « Démarrage automatique ».", "Xiaomi, Redmi, Poco: Settings → Apps → HydroScope → Battery saver → “No restrictions”, and turn on “Autostart”."),
                    tr("Huawei, Honor : Paramètres → Batterie → Lancement d'applications → HydroScope → gestion manuelle, tout activer.", "Huawei, Honor: Settings → Battery → App launch → HydroScope → manage manually, turn everything on."),
                    tr("Oppo, Realme, OnePlus : Paramètres → Batterie → HydroScope → « Autoriser l'activité en arrière-plan ».", "Oppo, Realme, OnePlus: Settings → Battery → HydroScope → “Allow background activity”."),
                    tr("Google Pixel et autres : Paramètres → Applications → HydroScope → Utilisation de la batterie → « Sans restriction ».", "Google Pixel and others: Settings → Apps → HydroScope → Battery usage → “Unrestricted”."),
                    tr("Sur plusieurs marques, fermer l'appli en la balayant dans les applis récentes arrête aussi ses contrôles : laissez-la dans la liste.", "On several brands, closing the app by swiping it away in recent apps also stops its checks: leave it in the list."),
                ).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 4.dp)) }
                if (Build.MANUFACTURER.isNotBlank()) {
                    Text(tr("Votre téléphone : {0} {1}", "Your phone: {0} {1}", (Build.MANUFACTURER.replaceFirstChar { it.uppercase() }), Build.MODEL), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
