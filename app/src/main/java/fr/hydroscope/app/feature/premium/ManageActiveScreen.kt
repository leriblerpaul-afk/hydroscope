package fr.hydroscope.app.feature.premium

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.env.EnvFavorite
import fr.hydroscope.app.env.EnvKind
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.ui.ScreenScaffold
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.designsystem.HydroCard
import fr.hydroscope.core.designsystem.Spacing
import fr.hydroscope.core.model.StationId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Libellé lisible d'un favori (clé « s: », « n: », « e: »), sans jamais inventer de nom. */
internal suspend fun favoriteLabel(c: AppContainer, key: String): Pair<String, String> {
    val body = key.substringAfter(':')
    return runCatching {
        when (key.substringBefore(':')) {
            "s" -> tr("Station", "Station") to (StationId.parse(body)?.let { c.stations.get(it)?.label } ?: body.substringAfter(':'))
            "n" -> tr("Nappe", "Groundwater") to (c.piezo.get(body)?.let { p -> p.commune?.let { FrenchFormat.placeName(it) } ?: p.libelle } ?: body)
            else -> {
                val f = EnvFavorite.parse(body)
                if (f == null) {
                    tr("Favori", "Favourite") to body
                } else {
                    when (f.kind) {
                        EnvKind.TEMPERATURE -> tr("Température", "Temperature") to (c.temperature.station(f.code)?.libelle?.let { FrenchFormat.placeName(it) } ?: f.code)
                        EnvKind.QUALITE -> tr("Qualité", "Quality") to (c.quality.station(f.code)?.libelle?.let { FrenchFormat.placeName(it) } ?: f.code)
                        EnvKind.ONDE -> tr("Écoulement", "Flow observation") to f.code.trim()
                    }
                }
            }
        }
    }.getOrElse { tr("Favori", "Favourite") to body }
}

/**
 * Retour à la version gratuite (cahier des charges § 10 et § 22) : rien n'est supprimé ; l'utilisateur
 * choisit ses cinq favoris et ses deux alertes actifs. Tout est réactivé avec un nouvel abonnement.
 */
@Composable
fun ManageActiveScreen(onBack: () -> Unit, onOpenPremium: () -> Unit) {
    val c = LocalAppContainer.current
    val keys by c.premium.favoriteKeys.collectAsStateWithLifecycle(initialValue = emptyList())
    val active by c.premium.activeFavorites.collectAsStateWithLifecycle(initialValue = null)
    val rules by c.alerts.observe().collectAsStateWithLifecycle(initialValue = emptyList())
    val activeAlerts by c.premium.activeAlerts.collectAsStateWithLifecycle(initialValue = emptySet())
    val e by c.premium.entitlement.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var labels by remember { mutableStateOf<Map<String, Pair<String, String>>>(emptyMap()) }
    LaunchedEffect(keys) { labels = keys.associateWith { favoriteLabel(c, it) } }
    val favLimit = e.favoritesLimit
    val alertLimit = e.alertsLimit

    ScreenScaffold(title = tr("Favoris et alertes actifs", "Active favourites and alerts"), onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (favLimit == null) {
                Text(tr("Avec Premium, tous vos favoris et toutes vos alertes sont actifs.", "With Premium, all your favourites and alerts are active."), style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(
                    tr("Version gratuite : $favLimit favoris et $alertLimit alertes actifs. Les autres sont conservés, ", "Free version: $favLimit favourites and $alertLimit alerts active. The others are kept, ") +
                        tr("restent consultables par la recherche et la carte, et seront réactivés automatiquement avec Premium.", "remain viewable through search and the map, and will be reactivated automatically with Premium."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            HydroCard {
                Text(tr("Favoris (${keys.size})", "Favourites (${keys.size})"), style = MaterialTheme.typography.titleMedium)
                val current = active ?: keys.toSet()
                keys.forEach { k ->
                    val on = k in current
                    val canCheck = favLimit == null || on || current.size < favLimit
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = favLimit != null && canCheck) {
                            scope.launch {
                                val next = if (on) current - k else current + k
                                c.premium.chooseActiveFavorites(keys.filter { it in next })
                            }
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = null, enabled = favLimit != null && canCheck)
                        val (cat, name) = labels[k] ?: ("…" to "")
                        Column(Modifier.padding(start = Spacing.sm).weight(1f)) {
                            Text(name, style = MaterialTheme.typography.bodyLarge)
                            Text(cat + if (on) "" else tr(" · inactif", " · inactive"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        androidx.compose.material3.IconButton(onClick = { scope.launch { c.premium.removeFavorite(k) } }) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Delete, contentDescription = tr("Retirer $name des favoris", "Remove $name from favourites"))
                        }
                    }
                }
                if (keys.isEmpty()) Text(tr("Aucun favori.", "No favourite."), style = MaterialTheme.typography.bodyMedium)
            }
            HydroCard {
                val enabled = rules.filter { it.enabled }
                Text(tr("Alertes activées (${enabled.size})", "Enabled alerts (${enabled.size})"), style = MaterialTheme.typography.titleMedium)
                enabled.forEach { r ->
                    val on = r.id in activeAlerts
                    val canCheck = alertLimit == null || on || activeAlerts.size < alertLimit
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = alertLimit != null && canCheck) {
                            scope.launch {
                                val next = if (on) activeAlerts - r.id else activeAlerts + r.id
                                c.premium.chooseActiveAlerts(enabled.map { it.id }.filter { it in next })
                            }
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = null, enabled = alertLimit != null && canCheck)
                        Column(Modifier.padding(start = Spacing.sm)) {
                            Text(r.label.ifBlank { r.stationName }, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                r.stationName + if (on) "" else tr(" · suspendue (version gratuite)", " · suspended (free version)"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (enabled.isEmpty()) Text(tr("Aucune alerte activée.", "No enabled alert."), style = MaterialTheme.typography.bodyMedium)
            }
            if (!e.premium) Button(onClick = onOpenPremium, modifier = Modifier.fillMaxWidth()) { Text(tr("Découvrir Premium", "Discover Premium")) }
        }
    }
}
