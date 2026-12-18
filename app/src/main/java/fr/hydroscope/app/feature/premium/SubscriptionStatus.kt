package fr.hydroscope.app.feature.premium

import fr.hydroscope.core.model.i18n.tr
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
            Text(tr("Abonnement", "Subscription"), style = MaterialTheme.typography.titleMedium)
            if (c.premium.ownerUnlock) {
                Text(
                    tr("Version personnelle du développeur : tout est débloqué, sans abonnement. Cette version n'est pas publiée sur Google Play.", "Developer's personal version: everything is unlocked, no subscription. This version is not published on Google Play."),
                    style = MaterialTheme.typography.bodyMedium,
                )
                return@Column
            }
            val st = e.state
            Text(
                tr("Offre actuelle : ", "Current plan: ") + if (e.premium) "HydroScope Premium" else "HydroScope Free",
                style = MaterialTheme.typography.bodyLarge,
            )
            when (st) {
                is SubscriptionState.Active -> {
                    Text(
                        tr("Formule : ", "Billing: ") + when (st.plan) {
                            PremiumOffer.PLAN_YEARLY -> tr("annuelle", "yearly")
                            PremiumOffer.PLAN_MONTHLY -> tr("mensuelle", "monthly")
                            else -> tr("indiquée dans Google Play (achat effectué sur un autre appareil ou avant une réinstallation)", "shown in Google Play (purchase made on another device or before a reinstall)")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        if (st.autoRenewing) tr("Statut : actif, renouvellement automatique.", "Status: active, renews automatically.")
                        else tr("Statut : renouvellement arrêté. Premium reste actif jusqu'à la fin de la période payée.", "Status: renewal stopped. Premium stays active until the end of the paid period."),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        tr("La date exacte de renouvellement ou de fin d'accès figure dans Google Play (HydroScope ne l'estime pas).", "The exact renewal or end-of-access date is shown in Google Play (HydroScope does not estimate it)."),
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }
                SubscriptionState.Pending -> Text(
                    tr("Paiement en attente de confirmation par Google Play. Premium sera activé dès sa confirmation.", "Payment awaiting confirmation by Google Play. Premium will be activated once confirmed."),
                    style = MaterialTheme.typography.bodyMedium,
                )
                SubscriptionState.Suspended -> Text(
                    tr("Abonnement suspendu par Google Play (paiement refusé ou mise en pause). Régularisez-le dans Google Play pour retrouver Premium.", "Subscription suspended by Google Play (payment declined or paused). Fix it in Google Play to get Premium back."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                SubscriptionState.Unknown -> Text(tr("Vérification de l'abonnement auprès de Google Play…", "Checking the subscription with Google Play…"), style = MaterialTheme.typography.bodyMedium)
                is SubscriptionState.Error -> Text(
                    if (e.fromCache) {
                        tr("Google Play est momentanément injoignable. Vos droits Premium sont conservés jusqu'à 7 jours après la dernière vérification", "Google Play is temporarily unreachable. Your Premium rights are kept for up to 7 days after the last check") +
                            (e.lastVerifiedAt?.let { " (${FrenchDates.dateTime(it, Zones.PARIS)})" } ?: "") + "."
                    } else {
                        tr("Statut de l'abonnement temporairement inconnu (${st.message}). Les fonctions gratuites restent disponibles.", "Subscription status temporarily unknown (${st.message}). Free features remain available.")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                SubscriptionState.Free -> Unit
            }
            if (!e.premium) {
                Text(
                    tr("Favoris : ${favCount ?: "…"} sur ${FreeLimits.FAVORITES} · Alertes actives : ${alertCount ?: "…"} sur ${FreeLimits.ALERTS}", "Favourites: ${favCount ?: "…"} of ${FreeLimits.FAVORITES} · Active alerts: ${alertCount ?: "…"} of ${FreeLimits.ALERTS}"),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    tr("Version gratuite : historiques limités selon les données (1 ou 2 ans), widget à 1 station, statistiques avancées et export CSV réservés à Premium.", "Free version: histories limited depending on the data (1 or 2 years), widget with 1 station, advanced statistics and CSV export reserved for Premium."),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
            if (over.first > 0 || over.second > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = muted)
                    Text(
                        buildString {
                            append(tr("Conservés mais inactifs : ", "Kept but inactive: "))
                            val parts = mutableListOf<String>()
                            if (over.first > 0) parts += tr("${over.first} favori(s)", "${over.first} favourite(s)")
                            if (over.second > 0) parts += tr("${over.second} alerte(s)", "${over.second} alert(s)")
                            append(parts.joinToString(tr(" et ", " and ")))
                            append(tr(". Ils seront réactivés automatiquement avec Premium.", ". They will be reactivated automatically with Premium."))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                onManageActive?.let { TextButton(onClick = it) { Text(tr("Choisir mes favoris et alertes actifs", "Choose my active favourites and alerts")) } }
            }
            e.lastVerifiedAt?.let {
                Text(tr("Dernière vérification Google Play : ${FrenchDates.dateTime(it, Zones.PARIS)}", "Last Google Play check: ${FrenchDates.dateTime(it, Zones.PARIS)}"), style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (onOpenPremium != null && !e.premium) {
                    OutlinedButton(onClick = onOpenPremium) { Text(tr("Découvrir Premium", "Discover Premium")) }
                }
                if (e.premium || st is SubscriptionState.Suspended || st is SubscriptionState.Pending) {
                    OutlinedButton(onClick = { runCatching { uri.openUri(c.premium.manageUrl(context.packageName)) } }) { Text(tr("Gérer sur Google Play", "Manage on Google Play")) }
                }
            }
            TextButton(onClick = { c.premium.refresh(force = true) }) { Text(tr("Restaurer mes achats", "Restore my purchases")) }
        }
    }
}
