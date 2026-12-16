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
        assertEquals(LocalDate.of(2025, 12, 11), e.historyStart(HistoryKind.WATER_QUALITY, today))
        assertEquals(LocalDate.of(2025, 12, 11), e.historyStart(HistoryKind.BIOLOGY, today))
        assertEquals(LocalDate.of(2025, 12, 11), e.historyStart(HistoryKind.FISH, today))
        assertEquals("1 an", FreeLimits.windowLabel(HistoryKind.WATER_QUALITY))
        assertEquals("2 ans", FreeLimits.windowLabel(HistoryKind.ONDE))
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
        // Choix explicite : seuls les éléments choisis sont actifs (l'utilisateur peut en libérer un pour en choisir un autre).
        assertEquals(listOf("f", "g"), ActiveSelection.active(all, setOf("f", "g", "z"), 5))
        assertEquals(listOf("a", "b", "c", "d", "e"), ActiveSelection.active(all, setOf("a", "b", "c", "d", "e", "f"), 5))
        assertEquals(listOf("a", "b"), ActiveSelection.active(listOf("a", "b"), setOf("z"), 5))
    }
}

class PurchaseSignatureTest {
    @Test fun verifiesRealSignatureAndRejectsTampering() {
        val kp = java.security.KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val pub = java.util.Base64.getEncoder().encodeToString(kp.public.encoded)
        val data = """{"productId":"hydroscope_premium","purchaseState":0}"""
        val sig = java.security.Signature.getInstance("SHA1withRSA").run {
            initSign(kp.private); update(data.toByteArray()); java.util.Base64.getEncoder().encodeToString(sign())
        }
        assertTrue(PurchaseSignature.verify(pub, data, sig))
        assertFalse(PurchaseSignature.verify(pub, data.replace("0", "1"), sig))
        assertFalse(PurchaseSignature.verify("pas une clé", data, sig))
    }

    @Test fun suspendedGivesNothing() {
        val cache = VerifiedEntitlement(true, Instant.parse("2026-12-11T11:00:00Z"))
        assertFalse(Entitlement.resolve(SubscriptionState.Suspended, cache, Instant.parse("2026-12-11T12:00:00Z")).premium)
    }
}

class HistoryWindowTest {
    private val d = LocalDate.of(2026, 12, 11)

    @Test fun keepsWindowAndAlwaysTheLatestObservation() {
        val items = listOf(d.minusYears(5), d.minusYears(2), d.minusMonths(3))
        assertEquals(listOf(d.minusMonths(3)), HistoryWindow.apply(items, d.minusYears(1)) { it })
        assertEquals(items, HistoryWindow.apply(items, null) { it })
        // Rien dans la fenêtre : la dernière observation reste affichée avec sa date.
        val old = listOf(d.minusYears(6), d.minusYears(4), d.minusYears(4))
        assertEquals(listOf(d.minusYears(4), d.minusYears(4)), HistoryWindow.apply(old, d.minusYears(3)) { it })
    }
}
