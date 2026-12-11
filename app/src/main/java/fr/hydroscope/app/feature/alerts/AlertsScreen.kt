package fr.hydroscope.app.feature.alerts

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.app.alerts.AlertRule
import fr.hydroscope.app.alerts.Notifier
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.designsystem.EtatColors
import fr.hydroscope.core.designsystem.readable
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.WaveHeader
import fr.hydroscope.core.designsystem.WaveLine
import kotlinx.coroutines.launch
import java.time.Instant

/** Onglet « Alertes » : toutes les alertes personnelles, état des notifications. */
@Composable
fun AlertsScreen(onOpenStation: (String) -> Unit, onSearch: () -> Unit, onManageActive: () -> Unit = {}) {
    val container = LocalAppContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val rules by remember { container.alerts.observe() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeIds by remember { container.premium.activeAlerts }.collectAsStateWithLifecycle(initialValue = null)
    var notifAllowed by remember { mutableStateOf(Notifier.allowed(ctx)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifAllowed = Notifier.allowed(ctx) }
    // Retour des réglages Android : l'autorisation a pu changer.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) notifAllowed = Notifier.allowed(ctx) }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val bg = MaterialTheme.colorScheme.background
    val now = Instant.now()

    LazyColumn(Modifier.fillMaxSize().background(bg)) {
        item(key = "header") {
            WaveHeader(background = bg) {
                Column(Modifier.statusBarsPadding().padding(start = 24.dp, end = 4.dp, top = 4.dp, bottom = 44.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, contentDescription = "Rechercher une station", tint = Color.White) }
                    }
                    Text("Alertes", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    Text(
                        when (val n = activeIds?.size ?: rules.count { it.enabled }) {
                            0 -> "Aucune alerte active"
                            1 -> "1 alerte active"
                            else -> "$n alertes actives"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                    )
                }
            }
        }
        if (rules.isNotEmpty() && !notifAllowed) {
            item(key = "perm") {
                SectionCard("Notifications désactivées") {
                    Text(
                        "HydroScope ne peut pas vous prévenir tant que les notifications ne sont pas autorisées.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= 33) {
                                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                ctx.startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text("Autoriser les notifications") }
                }
            }
        }
        val suspended = activeIds?.let { ids -> rules.count { it.enabled && it.id !in ids } } ?: 0
        if (suspended > 0) {
            item(key = "gratuit") {
                SectionCard("Alertes suspendues (version gratuite)") {
                    Text(
                        "$suspended alerte(s) conservée(s) mais non contrôlée(s) : la version gratuite contrôle deux alertes. " +
                            "Choisissez lesquelles, ou retrouvez-les toutes avec HydroScope Premium.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = onManageActive, modifier = Modifier.padding(top = 8.dp)) { Text("Choisir mes alertes actives") }
                }
            }
        }
        if (rules.any { it.enabled }) {
            item(key = "arriere-plan") { BackgroundCard() }
        }
        item(key = "title") {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp)) {
                Text("Mes alertes", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                WaveLine(MaterialTheme.colorScheme.secondary, Modifier.padding(top = 2.dp, bottom = 4.dp))
            }
        }
        if (rules.isEmpty()) {
            item(key = "empty") {
                SectionCard(null) {
                    Text("Aucune alerte pour l'instant.", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Ouvrez la fiche d'une station, puis « Ajouter une alerte » : vous choisissez un seuil de débit ou de hauteur, " +
                            "au-dessus (crue) ou au-dessous (étiage). HydroScope vérifie les mesures environ toutes les 15 minutes " +
                            "et vous prévient au franchissement, puis au retour.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    OutlinedButton(onClick = onSearch, modifier = Modifier.padding(top = 8.dp)) { Text("Chercher une station") }
                }
            }
        }
        items(rules.sortedBy { it.stationName }, key = { it.id }) { r ->
            AlertRow(
                r = r,
                now = now,
                suspendedByPlan = r.enabled && activeIds?.let { r.id !in it } == true,
                onOpen = { onOpenStation(r.stationId) },
                onToggle = { on -> scope.launch { if (!on || container.premium.guardAlertEnable()) container.alerts.setEnabled(r.id, on) } },
                onDelete = { scope.launch { container.alerts.remove(r.id) } },
            )
        }
        item(key = "about") {
            SectionCard("Comment ça marche") {
                Text(
                    "Le contrôle se fait sur votre téléphone, sans compte ni serveur, à partir des mesures temps réel brutes de Hub'Eau. " +
                        "Android peut le retarder (économie d'énergie, absence de réseau). Pour un seuil de crue, si Vigicrues publie " +
                        "une prévision pour la station, HydroScope signale aussi un dépassement prévu.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "HydroScope n'est pas un service officiel d'alerte. En cas de crue, suivez les consignes des autorités et consultez Vigicrues.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AlertRow(r: AlertRule, now: Instant, suspendedByPlan: Boolean = false, onOpen: () -> Unit, onToggle: (Boolean) -> Unit, onDelete: () -> Unit) {
    val alarm = r.active && r.enabled
    SectionCard(null, modifier = Modifier.clickable(onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (r.enabled) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsNone,
                contentDescription = null,
                tint = if (alarm) EtatColors.Critique else MaterialTheme.colorScheme.secondary,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(r.stationName, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    r.summary() + (r.label.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (alarm) EtatColors.Critique.readable() else MaterialTheme.colorScheme.onSurface,
                )
                val lastValue = r.lastValue
                val lastAt = r.lastValueAtEpochSec
                Text(
                    when {
                        !r.enabled -> "En pause"
                        suspendedByPlan -> "Suspendue (version gratuite) : conservée, non contrôlée"
                        lastValue != null && lastAt != null ->
                            (if (alarm) "Condition remplie · " else "") + "dernière mesure ${FrenchFormat.valueWithUnit(r.quantityEnum, lastValue)} " +
                                FrenchDates.relative(Instant.ofEpochSecond(lastAt), now, Zones.PARIS)
                        r.lastCheckEpochSec != null -> "Pas de mesure récente lors du dernier contrôle"
                        else -> "En attente du premier contrôle"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = r.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = "Supprimer l'alerte ${r.summary()}") }
        }
    }
}
