package fr.hydroscope.app.premium

import fr.hydroscope.app.HydroScopeApplication
import fr.hydroscope.app.alerts.AlertRule
import fr.hydroscope.app.env.EnvFavorite
import fr.hydroscope.app.env.EnvKind
import fr.hydroscope.core.model.StationId
import fr.hydroscope.core.model.premium.SubscriptionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * Recette Free / Premium / retour en Free (cahier des charges § 62, § 63, § 65), avec le faux
 * Google Play des tests. Stations fictives : identifiants de test, aucune requête réseau.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = FakeBillingApplication::class)
class PremiumLimitsTest {
    private val c get() = (RuntimeEnvironment.getApplication() as HydroScopeApplication).container
    private fun gw() = FakeBillingGateway.current!!

    private fun setActive(on: Boolean) {
        gw().snapshot.value = if (on) {
            PlaySnapshot(SubscriptionState.Active("yearly", true, Instant.now()), null, Instant.now())
        } else {
            PlaySnapshot(SubscriptionState.Free, null, Instant.now())
        }
    }

    private suspend fun settle() = delay(300)

    @Test fun freePremiumAndBackToFree() = runBlocking {
        val p = c.premium
        // Free : 5 favoris toutes catégories confondues.
        repeat(3) { c.favorites.add(StationId.parse("hubeau-hydrometrie:TEST00${it}01")!!) }
        c.piezo.setFollowed("BSS_TEST_1", true)
        c.envFavorites.set(EnvFavorite(EnvKind.TEMPERATURE, "TEST_T1"), true)
        settle()
        assertFalse("6e favori refusé en version gratuite", p.canAddFavorite())
        assertFalse(p.guardFavoriteAdd())

        // Alertes : 2 actives maximum.
        c.alerts.add(AlertRule(stationId = "hubeau-hydrometrie:TEST00001", stationName = "Test 1", quantity = "DISCHARGE", threshold = 1.0))
        c.alerts.add(AlertRule(stationId = "hubeau-hydrometrie:TEST00101", stationName = "Test 2", quantity = "DISCHARGE", threshold = 2.0))
        assertFalse("3e alerte refusée en version gratuite", p.canEnableAlert())

        // Premium : plus de limite commerciale.
        setActive(true); settle()
        assertTrue(p.entitlementNow().premium)
        assertTrue(p.canAddFavorite())
        c.favorites.add(StationId.parse("hubeau-hydrometrie:TEST00401")!!)
        c.favorites.add(StationId.parse("hubeau-hydrometrie:TEST00501")!!)
        assertTrue(p.canEnableAlert())
        c.alerts.add(AlertRule(stationId = "hubeau-hydrometrie:TEST00201", stationName = "Test 3", quantity = "DISCHARGE", threshold = 3.0))
        assertNull("tous les favoris actifs en Premium", p.activeFavoritesNow())
        assertEquals(3, p.activeAlertsNow().size)

        // Retour en Free : rien n'est supprimé, 5 favoris et 2 alertes actifs, au choix.
        setActive(false); settle()
        assertFalse(p.entitlementNow().premium)
        assertEquals(7, c.favorites.all().size + 2)
        assertEquals(5, p.activeFavoritesNow()!!.size)
        assertEquals(3, c.alerts.all().size)
        assertEquals(2, p.activeAlertsNow().size)
        val keys = p.favoriteKeys.first()
        p.chooseActiveFavorites(keys.takeLast(2))
        assertEquals(keys.takeLast(2).toSet(), p.activeFavoritesNow())

        // Nouvel abonnement : tout est réactivé automatiquement.
        setActive(true); settle()
        assertNull(p.activeFavoritesNow())
        assertEquals(3, p.activeAlertsNow().size)
    }

    @Test fun pendingPaymentGivesNoPremium() = runBlocking {
        gw().snapshot.value = PlaySnapshot(SubscriptionState.Pending, null, Instant.now())
        settle()
        assertFalse(c.premium.entitlementNow().premium)
    }
}
