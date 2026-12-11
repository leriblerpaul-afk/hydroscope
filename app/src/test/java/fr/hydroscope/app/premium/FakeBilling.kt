package fr.hydroscope.app.premium

import android.app.Activity
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.HydroScopeApplication
import fr.hydroscope.core.model.premium.SubscriptionState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant

/**
 * Faux Google Play, UNIQUEMENT pour les tests automatisés (données fictives autorisées dans les
 * tests) : vérifie l'affichage des formules et des états sans Play Store dans Robolectric.
 */
class FakeBillingGateway : BillingGateway {
    override val snapshot = MutableStateFlow(PlaySnapshot(SubscriptionState.Free, checkedAt = Instant.now()))
    override val catalog = MutableStateFlow<CatalogState>(
        CatalogState.Ready(
            listOf(
                PlanOption("yearly", "trial-7-days", "jeton-test-annuel", "5,99 €", 5_990_000, "EUR", "P1Y", "P7D"),
                PlanOption("monthly", null, "jeton-test-mensuel", "0,99 €", 990_000, "EUR", "P1M", null),
            ),
        ),
    )
    override val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    var purchases = 0

    override suspend fun refresh() {
        snapshot.value = snapshot.value.copy(checkedAt = Instant.now())
    }

    override suspend fun purchase(activity: Activity, option: PlanOption, currentPlan: String?): String? {
        purchases++
        snapshot.value = PlaySnapshot(
            SubscriptionState.Active(null, autoRenewing = true, purchasedAt = Instant.now()),
            OwnedSubscription("achat-test-$purchases", pending = false, suspended = false, autoRenewing = true, acknowledged = true, purchaseTime = Instant.now()),
            Instant.now(),
        )
        messages.tryEmit("Merci ! HydroScope Premium est activé.")
        return null
    }

    companion object {
        var current: FakeBillingGateway? = null
    }
}

/** Application de test : installe le faux Google Play avant la création des dépendances. */
class FakeBillingApplication : HydroScopeApplication() {
    override fun onCreate() {
        AppContainer.billingGatewayFactory = { FakeBillingGateway().also { FakeBillingGateway.current = it } }
        super.onCreate()
    }
}
