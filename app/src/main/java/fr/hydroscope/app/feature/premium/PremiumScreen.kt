package fr.hydroscope.app.feature.premium

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.app.R
import fr.hydroscope.app.premium.CatalogState
import fr.hydroscope.app.premium.PlanOption
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.core.designsystem.HydroCard
import fr.hydroscope.core.designsystem.Palette
import fr.hydroscope.core.designsystem.Spacing
import fr.hydroscope.core.designsystem.WaveHeader
import fr.hydroscope.core.model.premium.PremiumOffer
import fr.hydroscope.core.model.premium.SubscriptionState
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Écran « HydroScope Premium » (cahier des charges § 26) : bénéfices réellement disponibles, formules
 * et offres renvoyées par Google Play (prix jamais codés en dur), essai seulement si Google Play le
 * propose à cet utilisateur, « Continuer gratuitement » toujours visible.
 */
@Composable
fun PremiumScreen(onBack: () -> Unit, onOpenLegal: (String) -> Unit) {
    val c = LocalAppContainer.current
    val premium = c.premium
    val entitlement by premium.entitlement.collectAsStateWithLifecycle()
    val catalog by premium.catalog.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        premium.refresh(force = true)
        premium.messages.collect { message = it }
    }
    val bg = MaterialTheme.colorScheme.background
    Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState())) {
        WaveHeader(background = bg) {
            Column(Modifier.statusBarsPadding().padding(start = 8.dp, end = 24.dp, top = 4.dp, bottom = 48.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White) }
                Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Logo()
                    Spacer(Modifier.width(Spacing.md))
                    Column {
                        Text("HydroScope Premium", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Text("Comprenez l'eau. Au-delà de l'instant présent.", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            message?.let { m ->
                HydroCard {
                    Text(m, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { message = null }) { Text("OK") }
                }
            }
            SubscriptionStatusCard()
            Benefit(Icons.Outlined.History, "Remontez plus loin dans le temps", "Consultez plusieurs décennies de données historiques selon les chroniques disponibles.")
            Benefit(Icons.Outlined.Insights, "Approfondissez vos analyses", "Accédez aux statistiques avancées et aux outils d'analyse : comparaison interannuelle, seuils et épisodes, calendrier hydrologique, comparateur multistation.")
            Benefit(Icons.Outlined.TravelExplore, "Suivez tous vos territoires", "Enregistrez davantage de stations et configurez vos alertes personnalisées.")
            Benefit(Icons.Outlined.CloudDownload, "Exploitez vos données", "Exportez les chroniques et résultats disponibles directement depuis HydroScope.")
            Benefit(Icons.Outlined.FavoriteBorder, "Soutenez un projet indépendant", "Contribuez au développement d'une application spécialisée, accessible et sans publicité.")

            val currentPlan = (entitlement.state as? SubscriptionState.Active)?.plan
            val isActive = entitlement.state is SubscriptionState.Active
            when (val cat = catalog) {
                CatalogState.Loading -> HydroCard {
                    Text("Récupération des offres auprès de Google Play…", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.sm))
                }
                is CatalogState.Unavailable -> HydroCard {
                    Text("Offres indisponibles", style = MaterialTheme.typography.titleMedium)
                    Text(cat.reason, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Les prix s'affichent ici dès que Google Play les communique. Aucun achat n'est possible en dehors de Google Play.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = { premium.refresh(force = true) }) { Text("Réessayer") }
                }
                is CatalogState.Ready -> {
                    val monthly = cat.options.firstOrNull { it.plan == PremiumOffer.PLAN_MONTHLY }
                    cat.options.forEach { o ->
                        PlanCard(
                            option = o,
                            monthly = monthly,
                            current = isActive && currentPlan == o.plan,
                            switching = isActive && currentPlan != o.plan,
                        ) {
                            val act = activity ?: return@PlanCard
                            scope.launch { premium.purchase(act, o)?.let { message = it } }
                        }
                    }
                    if (isActive) {
                        Text(
                            "Changement de formule : Google Play affiche, avant toute validation, le prix de la nouvelle formule, " +
                                "sa date de prise d'effet et le traitement de la période déjà payée. Un seul abonnement reste actif.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(
                "Abonnement à renouvellement automatique, payé via votre compte Google Play. Résiliable à tout moment " +
                    "depuis Google Play : l'accès Premium reste ouvert jusqu'à la fin de la période déjà payée. " +
                    "HydroScope reste utilisable gratuitement, sans publicité.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(if (entitlement.premium) "Retour" else "Continuer gratuitement") }
            OutlinedButton(
                onClick = {
                    premium.refresh(force = true)
                    message = "Recherche de vos achats sur le compte Google Play de ce téléphone…"
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Restaurer mes achats") }
            OutlinedButton(
                onClick = { runCatching { uri.openUri(premium.manageUrl(context.packageName)) } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Gérer mon abonnement sur Google Play") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { onOpenLegal("conditions") }) { Text("Conditions d'utilisation") }
                TextButton(onClick = { onOpenLegal("confidentialite") }) { Text("Confidentialité") }
            }
            Spacer(Modifier.height(Spacing.lg))
        }
    }
}

@Composable
private fun Logo() {
    Box(Modifier.size(56.dp).clip(CircleShape)) {
        Image(painterResource(R.drawable.ic_launcher_background), contentDescription = null, modifier = Modifier.fillMaxSize())
        Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = "Logo HydroScope", modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun Benefit(icon: ImageVector, title: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.width(Spacing.md))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Montant formaté à partir des micro-unités renvoyées par Google Play. */
internal fun formatMicros(micros: Long, currency: String): String =
    NumberFormat.getCurrencyInstance(Locale.FRANCE).apply {
        runCatching { this.currency = Currency.getInstance(currency) }
        maximumFractionDigits = 2
        minimumFractionDigits = 2
    }.format(micros / 1_000_000.0)

/** Économie de l'offre annuelle par rapport à douze mensualités, d'après les prix Google Play (null si non calculable). */
internal fun yearlySavingPercent(yearly: PlanOption, monthly: PlanOption?): Int? {
    if (monthly == null || monthly.currency != yearly.currency || monthly.recurringPriceMicros <= 0) return null
    if (yearly.billingPeriod != "P1Y" || monthly.billingPeriod != "P1M") return null
    val saving = 1.0 - yearly.recurringPriceMicros.toDouble() / (12.0 * monthly.recurringPriceMicros)
    return Math.round(saving * 100).toInt().takeIf { it >= 1 }
}

internal fun periodLabel(iso: String): String = when (iso) {
    "P1Y" -> "an"
    "P1M" -> "mois"
    "P1W" -> "semaine"
    "P3M" -> "trimestre"
    "P6M" -> "semestre"
    else -> iso
}

internal fun trialLabel(iso: String): String = when {
    iso.matches(Regex("P\\d+D")) -> "${iso.drop(1).dropLast(1)} jours"
    iso.matches(Regex("P\\d+W")) -> "${iso.drop(1).dropLast(1).toInt() * 7} jours"
    iso.matches(Regex("P\\d+M")) -> "${iso.drop(1).dropLast(1)} mois"
    else -> iso
}

@Composable
private fun PlanCard(option: PlanOption, monthly: PlanOption?, current: Boolean, switching: Boolean, onBuy: () -> Unit) {
    val yearly = option.plan == PremiumOffer.PLAN_YEARLY
    val title = if (yearly) "Offre annuelle" else if (option.plan == PremiumOffer.PLAN_MONTHLY) "Offre mensuelle" else "Offre ${option.plan}"
    val per = periodLabel(option.billingPeriod)
    Card(
        shape = RoundedCornerShape(16.dp),
        border = if (yearly) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (yearly) {
                    Text(
                        "Recommandée",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Palette.Marine).padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
            // Le montant réellement facturé reste l'information la plus visible.
            Text("${option.recurringPrice}/$per", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            if (yearly) {
                yearlySavingPercent(option, monthly)?.let { pct ->
                    Text("Près de $pct % d'économie par rapport aux mensualités.", style = MaterialTheme.typography.bodyMedium)
                }
                if (option.billingPeriod == "P1Y") {
                    Text(
                        "Équivalent à environ ${formatMicros(option.recurringPriceMicros / 12, option.currency)}/mois.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("Facturation annuelle. Renouvellement automatique.", style = MaterialTheme.typography.bodySmall)
            } else {
                Text("Facturation mensuelle. Renouvellement automatique.", style = MaterialTheme.typography.bodySmall)
            }
            val trial = option.freeTrialPeriod?.takeIf { !current && !switching }
            if (trial != null) {
                Text(
                    "Essai gratuit de ${trialLabel(trial)} proposé par Google Play à votre compte, puis ${option.recurringPrice}/$per " +
                        "renouvelé automatiquement. Résiliez dans Google Play avant la fin de l'essai pour ne rien payer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(Spacing.xs))
            when {
                current -> OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text("Votre formule actuelle") }
                switching -> OutlinedButton(onClick = onBuy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (yearly) "Passer à l'offre annuelle" else "Passer à l'offre mensuelle")
                }
                trial != null -> Button(onClick = onBuy, modifier = Modifier.fillMaxWidth()) { Text("Essayer gratuitement ${trialLabel(trial)}") }
                else -> Button(onClick = onBuy, modifier = Modifier.fillMaxWidth()) { Text("S'abonner — ${option.recurringPrice}/$per") }
            }
        }
    }
}
