package fr.hydroscope.app.feature.premium

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.designsystem.HydroCard
import fr.hydroscope.core.designsystem.Spacing
import fr.hydroscope.core.model.premium.FreeLimits
import fr.hydroscope.core.model.premium.PremiumOffer
import fr.hydroscope.core.model.premium.SubscriptionState
import kotlinx.coroutines.flow.map

/** Statut de l'abonnement (cahier des charges § 28), sans jamais inventer de date d'échéance. */
@Composable
fun SubscriptionStatusCard(onOpenPremium: (() -> Unit)? = null, onManageActive: (() -> Unit)? = null) {
    val c = LocalAppContainer.current
    val e by c.premium.entitlement.collectAsStateWithLifecycle()
    val favCount by remember(c) { c.premium.favoriteKeys.map { it.size } }.collectAsStateWithLifecycle(initialValue = null)
    val alertCount by remember(c) { c.alerts.observe().map { l -> l.count { it.enabled } } }.collectAsStateWithLifecycle(initialValue = null)
    val over by c.premium.overLimit.collectAsStateWithLifecycle(initialValue = 0 to 0)
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    HydroCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Abonnement", style = MaterialTheme.typography.titleMedium)
            if (c.premium.ownerUnlock) {
                Text(
                    "Version personnelle du développeur : tout est débloqué, sans abonnement. Cette version n'est pas publiée sur Google Play.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                return@Column
            }
            val st = e.state
            Text(
                "Offre actuelle : " + if (e.premium) "HydroScope Premium" else "HydroScope Free",
                style = MaterialTheme.typography.bodyLarge,
            )
            when (st) {
                is SubscriptionState.Active -> {
                    Text(
                        "Formule : " + when (st.plan) {
                            PremiumOffer.PLAN_YEARLY -> "annuelle"
                            PremiumOffer.PLAN_MONTHLY -> "mensuelle"
                            else -> "indiquée dans Google Play (achat effectué sur un autre appareil ou avant une réinstallation)"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        if (st.autoRenewing) "Statut : actif, renouvellement automatique."
                        else "Statut : renouvellement arrêté. Premium reste actif jusqu'à la fin de la période payée.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "La date exacte de renouvellement ou de fin d'accès figure dans Google Play (HydroScope ne l'estime pas).",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }
                SubscriptionState.Pending -> Text(
                    "Paiement en attente de confirmation par Google Play. Premium sera activé dès sa confirmation.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                SubscriptionState.Suspended -> Text(
                    "Abonnement suspendu par Google Play (paiement refusé ou mise en pause). Régularisez-le dans Google Play pour retrouver Premium.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                SubscriptionState.Unknown -> Text("Vérification de l'abonnement auprès de Google Play…", style = MaterialTheme.typography.bodyMedium)
                is SubscriptionState.Error -> Text(
                    if (e.fromCache) {
                        "Google Play est momentanément injoignable. Vos droits Premium sont conservés jusqu'à 7 jours après la dernière vérification" +
                            (e.lastVerifiedAt?.let { " (${FrenchDates.dateTime(it, Zones.PARIS)})" } ?: "") + "."
                    } else {
                        "Statut de l'abonnement temporairement inconnu (${st.message}). Les fonctions gratuites restent disponibles."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                SubscriptionState.Free -> Unit
            }
            if (!e.premium) {
                Text(
                    "Favoris : ${favCount ?: "…"} sur ${FreeLimits.FAVORITES} · Alertes actives : ${alertCount ?: "…"} sur ${FreeLimits.ALERTS}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Version gratuite : historiques limités selon les données (1 ou 2 ans), widget à 1 station, statistiques avancées et export CSV réservés à Premium.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
            if (over.first > 0 || over.second > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = muted)
                    Text(
                        buildString {
                            append("Conservés mais inactifs : ")
                            val parts = mutableListOf<String>()
                            if (over.first > 0) parts += "${over.first} favori(s)"
                            if (over.second > 0) parts += "${over.second} alerte(s)"
                            append(parts.joinToString(" et "))
                            append(". Ils seront réactivés automatiquement avec Premium.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                onManageActive?.let { TextButton(onClick = it) { Text("Choisir mes favoris et alertes actifs") } }
            }
            e.lastVerifiedAt?.let {
                Text("Dernière vérification Google Play : ${FrenchDates.dateTime(it, Zones.PARIS)}", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (onOpenPremium != null && !e.premium) {
                    OutlinedButton(onClick = onOpenPremium) { Text("Découvrir Premium") }
                }
                if (e.premium || st is SubscriptionState.Suspended || st is SubscriptionState.Pending) {
                    OutlinedButton(onClick = { runCatching { uri.openUri(c.premium.manageUrl(context.packageName)) } }) { Text("Gérer sur Google Play") }
                }
            }
            TextButton(onClick = { c.premium.refresh(force = true) }) { Text("Restaurer mes achats") }
        }
    }
}
