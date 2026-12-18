package fr.hydroscope.app.feature.alerts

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

private val HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern(if (fr.hydroscope.core.model.i18n.Lang.isEnglish) "EEE HH:mm" else "EEE HH'h'mm", fr.hydroscope.core.model.i18n.Lang.locale)

/**
 * « Contrôle appli fermée » : état réel des réglages Android qui bloquent souvent les contrôles en
 * arrière-plan, et liste des derniers contrôles effectués (appli ouverte ou fermée).
 */
@Composable
fun BackgroundCard() {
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
    var showHelp by remember { mutableStateOf(false) }
    val ok = exempt && !restricted
    val err = MaterialTheme.colorScheme.error

    SectionCard("Alertes appli fermée", subtitle = "Le téléphone vérifie vos seuils environ toutes les 15 min") {
        if (restricted) {
            Text("Android a restreint HydroScope en arrière-plan : les alertes ne peuvent pas arriver appli fermée.", color = err, style = MaterialTheme.typography.bodyMedium)
        } else if (!exempt) {
            Text(
                "L'économie de batterie d'Android peut retarder les contrôles de plusieurs heures, ou les bloquer jusqu'à la prochaine ouverture de l'appli.",
                color = err, style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Text("HydroScope n'est pas limité par l'optimisation de batterie.", style = MaterialTheme.typography.bodyMedium)
        }
        bucket?.let { Text("Mise en veille Android : appli $it.", style = MaterialTheme.typography.bodySmall) }

        if (!ok) {
            Button(onClick = { runCatching { ctx.startActivity(BackgroundCheck.appSettings(ctx)) } }, modifier = Modifier.padding(top = 8.dp)) {
                Text("Ouvrir les réglages de HydroScope")
            }
            Text(
                "Puis « Batterie » → « Sans restriction » (ou « Non optimisée »). Le nom exact dépend de la marque du téléphone.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = { runCatching { ctx.startActivity(BackgroundCheck.batteryOptimizationSettings()) } }, modifier = Modifier.padding(top = 4.dp)) {
                Text("Liste « Optimisation de la batterie »")
            }
        }

        Text("Derniers contrôles", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
        if (runs.isEmpty()) {
            Text("Aucun contrôle enregistré depuis cette version.", style = MaterialTheme.typography.bodySmall)
        } else {
            runs.take(6).forEach { r ->
                Text(
                    "• " + HOUR.format(Instant.ofEpochSecond(r.epochSec).atZone(ZoneId.of("Europe/Paris"))) +
                        if (r.appVisible) " · appli ouverte" else " · appli fermée",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (runs.size >= 3 && closedRuns == 0) {
                Text(
                    "Aucun contrôle n'a eu lieu appli fermée : le téléphone les bloque. Voir les réglages ci-dessus.",
                    color = err, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        TextButton(onClick = { showHelp = !showHelp }) { Text(if (showHelp) "Masquer l'aide par marque" else "Aide par marque de téléphone") }
        if (showHelp) {
            Column(Modifier.fillMaxWidth()) {
                listOf(
                    "Samsung : Paramètres → Applications → HydroScope → Batterie → « Non restreinte ». Retirez aussi HydroScope des « Applications en veille ».",
                    "Xiaomi, Redmi, Poco : Paramètres → Applications → HydroScope → Économiseur de batterie → « Aucune restriction », et activez « Démarrage automatique ».",
                    "Huawei, Honor : Paramètres → Batterie → Lancement d'applications → HydroScope → gestion manuelle, tout activer.",
                    "Oppo, Realme, OnePlus : Paramètres → Batterie → HydroScope → « Autoriser l'activité en arrière-plan ».",
                    "Google Pixel et autres : Paramètres → Applications → HydroScope → Utilisation de la batterie → « Sans restriction ».",
                    "Sur plusieurs marques, fermer l'appli en la balayant dans les applis récentes arrête aussi ses contrôles : laissez-la dans la liste.",
                ).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 4.dp)) }
                if (Build.MANUFACTURER.isNotBlank()) {
                    Text("Votre téléphone : ${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
