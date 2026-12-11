package fr.hydroscope.core.model.premium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class PremiumTest {
    private val now = Instant.parse("2026-12-11T12:00:00Z")
    private val today = LocalDate.of(2026, 12, 11)

    @Test fun freeLimits() {
        val e = Entitlement.FREE
        assertEquals(5, e.favoritesLimit)
        assertEquals(2, e.alertsLimit)
        assertEquals(1, e.widgetStations)
        assertFalse(e.allows(PremiumFeature.CSV_EXPORT))
        assertEquals(LocalDate.of(2025, 12, 11), e.historyStart(HistoryKind.HYDRO_DAILY, today))
        assertEquals(LocalDate.of(2023, 12, 11), e.historyStart(HistoryKind.WATER_QUALITY, today))
        assertEquals(LocalDate.of(2024, 12, 11), e.historyStart(HistoryKind.ONDE, today))
        // Mesures instantanées : limite de la source, pas commerciale.
        assertNull(e.historyStart(HistoryKind.INSTANT, today))
    }

    @Test fun premiumHasNoCommercialLimit() {
        val e = Entitlement.resolve(SubscriptionState.Active("yearly", true, null), null, now)
        assertTrue(e.premium)
        assertNull(e.favoritesLimit)
        assertNull(e.alertsLimit)
        assertNull(e.historyStart(HistoryKind.HYDRO_DAILY, today))
        assertTrue(e.allows(PremiumFeature.CSV_EXPORT))
    }

    @Test fun pendingPaymentGivesNothing() {
        val cache = VerifiedEntitlement(true, now.minus(Duration.ofDays(1)))
        assertFalse(Entitlement.resolve(SubscriptionState.Pending, cache, now).premium)
    }

    @Test fun offlineToleranceIsSevenDays() {
        val recent = VerifiedEntitlement(true, now.minus(Duration.ofDays(6)))
        val old = VerifiedEntitlement(true, now.minus(Duration.ofDays(8)))
        val err = SubscriptionState.Error("réseau")
        assertTrue(Entitlement.resolve(err, recent, now).premium)
        assertTrue(Entitlement.resolve(err, recent, now).fromCache)
        assertFalse(Entitlement.resolve(err, old, now).premium)
        assertFalse(Entitlement.resolve(SubscriptionState.Unknown, null, now).premium)
        // Une vérification réussie « sans abonnement » retire les droits immédiatement.
        assertFalse(Entitlement.resolve(SubscriptionState.Free, recent, now).premium)
    }

    @Test fun activeSelectionKeepsEverything() {
        val all = listOf("a", "b", "c", "d", "e", "f", "g")
        assertEquals(all, ActiveSelection.active(all, emptySet(), null))
        assertEquals(listOf("a", "b", "c", "d", "e"), ActiveSelection.active(all, emptySet(), 5))
        assertEquals(listOf("f", "g", "a", "b", "c"), ActiveSelection.active(all, setOf("f", "g"), 5))
        assertEquals(listOf("a", "b"), ActiveSelection.active(listOf("a", "b"), setOf("z"), 5))
    }
}
