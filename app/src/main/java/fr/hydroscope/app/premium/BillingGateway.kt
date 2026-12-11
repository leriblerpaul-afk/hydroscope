package fr.hydroscope.app.premium

import android.app.Activity
import fr.hydroscope.core.model.premium.SubscriptionState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

/** Une formule achetable telle que Google Play la décrit (prix formatés par Google Play, jamais codés en dur). */
data class PlanOption(
    /** Plan de base : « monthly » ou « yearly ». */
    val plan: String,
    /** Offre retenue (ex. « trial-7-days ») ou null pour le plan de base seul. */
    val offerId: String?,
    val offerToken: String,
    /** Prix récurrent formaté par Google Play (ex. « 5,99 € »). */
    val recurringPrice: String,
    val recurringPriceMicros: Long,
    val currency: String,
    /** Période ISO 8601 (P1M, P1Y). */
    val billingPeriod: String,
    /** Durée de la phase gratuite proposée par Google Play à CET utilisateur (ex. P7D), null sinon. */
    val freeTrialPeriod: String?,
)

/** Abonnement détenu, tel que Google Play le renvoie au téléphone. */
data class OwnedSubscription(
    val purchaseToken: String,
    val pending: Boolean,
    val suspended: Boolean,
    val autoRenewing: Boolean,
    val acknowledged: Boolean,
    val purchaseTime: Instant,
)

sealed interface CatalogState {
    data object Loading : CatalogState
    data class Ready(val options: List<PlanOption>) : CatalogState
    data class Unavailable(val reason: String) : CatalogState
}

/** Ce que Google Play a répondu lors de la dernière interrogation. */
data class PlaySnapshot(
    val state: SubscriptionState = SubscriptionState.Unknown,
    val owned: OwnedSubscription? = null,
    val checkedAt: Instant? = null,
)

/** Accès à Google Play Billing (implémentation réelle : [PlayBillingGateway]). */
interface BillingGateway {
    val snapshot: StateFlow<PlaySnapshot>
    val catalog: StateFlow<CatalogState>
    /** Messages à afficher après un achat (annulation, erreur, succès). */
    val messages: SharedFlow<String>

    /** Interroge Google Play : achats en cours (restauration) puis formules. */
    suspend fun refresh()

    /**
     * Ouvre la fenêtre d'achat Google Play. [currentPlan] : formule actuelle connue, pour un changement
     * de formule. Renvoie un message d'erreur si la fenêtre n'a pas pu s'ouvrir, sinon null.
     */
    suspend fun purchase(activity: Activity, option: PlanOption, currentPlan: String?): String?
}
