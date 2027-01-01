package fr.hydroscope.app.premium

import com.android.billingclient.api.BillingFlowParams.SubscriptionUpdateParams.ReplacementMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Changement de formule : mode de remplacement demandé à Google Play. */
class PlanChangeTest {
    /**
     * Entre deux formules du même abonnement, Google Play n'accepte que ces deux modes ; tout autre
     * affiche « Une erreur s'est produite de notre côté » (constaté le 01/01/2027, mensuel → annuel).
     */
    private val accepted = setOf(ReplacementMode.CHARGE_FULL_PRICE, ReplacementMode.WITHOUT_PRORATION)

    @Test fun onlyModesAcceptedByGooglePlay() {
        for (target in listOf("monthly", "yearly")) for (suspended in listOf(true, false)) {
            val mode = PlayBillingGateway.replacementMode(target, suspended)
            assertTrue("$target, suspendu = $suspended : mode $mode", mode in accepted)
        }
    }

    @Test fun yearlyIsPaidNowAndMonthlyWaitsForTheEndOfThePaidPeriod() {
        assertEquals(ReplacementMode.CHARGE_FULL_PRICE, PlayBillingGateway.replacementMode("yearly", suspended = false))
        assertEquals(ReplacementMode.WITHOUT_PRORATION, PlayBillingGateway.replacementMode("monthly", suspended = false))
    }

    /** Abonnement suspendu (paiement refusé) : plus de période payée en cours, la formule choisie se paie maintenant. */
    @Test fun suspendedSubscriptionIsPaidNow() {
        assertEquals(ReplacementMode.CHARGE_FULL_PRICE, PlayBillingGateway.replacementMode("monthly", suspended = true))
    }
}
