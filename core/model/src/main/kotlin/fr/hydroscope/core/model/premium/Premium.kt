package fr.hydroscope.core.model.premium

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period

/**
 * Gestion centralisée des droits Free / Premium (cahier des charges V1.0, § 29).
 * Toutes les limites commerciales sont ici : les modifier ne demande de toucher aucun écran.
 */
object FreeLimits {
    /** Favoris actifs, toutes catégories confondues (stations, nappes, températures, assecs, qualité). */
    const val FAVORITES = 5
    /** Règles d'alerte actives. */
    const val ALERTS = 2
    /** Stations affichées par le widget. */
    const val WIDGET_STATIONS = 1

    /** Fenêtre glissante gratuite par type de données (null = pas de limite commerciale). */
    fun window(kind: HistoryKind): Period? = when (kind) {
        HistoryKind.INSTANT -> null // limite technique de la source (30 jours), identique en Premium
        HistoryKind.HYDRO_DAILY -> Period.ofYears(1)
        HistoryKind.PIEZOMETRY -> Period.ofYears(1)
        HistoryKind.TEMPERATURE -> Period.ofYears(1)
        // Qualité de l'eau (physico-chimie, biologie, poissons) : 1 an gratuit (choix du 16/12/2026).
        HistoryKind.WATER_QUALITY -> Period.ofYears(1)
        HistoryKind.BIOLOGY -> Period.ofYears(1)
        HistoryKind.FISH -> Period.ofYears(1)
        HistoryKind.ONDE -> Period.ofYears(2)
    }

    /** Durée de la fenêtre gratuite en toutes lettres (« 1 an », « 2 ans »), pour les écrans. */
    fun windowLabel(kind: HistoryKind): String? = window(kind)?.years?.let { y -> if (y <= 1) "1 an" else "$y ans" }
}

/** Prix de référence (affichage de secours uniquement : les prix affichés viennent de Google Play). */
object PremiumOffer {
    const val PRODUCT_ID = "hydroscope_premium"
    const val PLAN_MONTHLY = "monthly"
    const val PLAN_YEARLY = "yearly"
    const val TRIAL_OFFER = "trial-7-days"
    /** Tolérance hors connexion après la dernière vérification réussie (pas une période de grâce Google). */
    val OFFLINE_TOLERANCE: Duration = Duration.ofDays(7)
}

enum class HistoryKind(val label: String) {
    INSTANT("mesures instantanées"),
    HYDRO_DAILY("débits et hauteurs journaliers"),
    PIEZOMETRY("niveaux de nappe"),
    TEMPERATURE("températures de l'eau"),
    WATER_QUALITY("analyses physico-chimiques"),
    BIOLOGY("indices biologiques"),
    FISH("pêches électriques"),
    ONDE("observations d'écoulement"),
}

/** Fonctionnalités réservées au Premium (§ 29). */
enum class PremiumFeature(val title: String) {
    UNLIMITED_FAVORITES("Favoris sans limite commerciale"),
    EXTENDED_ALERTS("Alertes sans limite commerciale"),
    LONG_HYDROLOGICAL_HISTORY("Historique hydrologique complet"),
    LONG_PIEZOMETRIC_HISTORY("Historique piézométrique complet"),
    LONG_TEMPERATURE_HISTORY("Historique de température complet"),
    LONG_WATER_QUALITY_HISTORY("Historique physico-chimique complet"),
    LONG_BIOLOGICAL_HISTORY("Historique hydrobiologique complet"),
    LONG_ONDE_HISTORY("Historique ONDE complet"),
    ADVANCED_HYDRO_STATS("Statistiques hydrologiques avancées"),
    ADVANCED_GROUNDWATER_STATS("Statistiques piézométriques avancées"),
    ADVANCED_TEMPERATURE_STATS("Statistiques thermiques avancées"),
    ADVANCED_INTERANNUAL_ANALYSIS("Comparaisons interannuelles avancées"),
    /** Onglet Analyses : comparaison interannuelle, seuils et épisodes, calendrier, comparateur multistation. */
    ANALYSIS_TOOLS("Outils d'analyse"),
    CSV_EXPORT("Export CSV"),
    MULTIPLE_WIDGET_STATIONS("Widget à plusieurs stations"),
    ;

    companion object {
        fun forHistory(kind: HistoryKind): PremiumFeature? = when (kind) {
            HistoryKind.INSTANT -> null
            HistoryKind.HYDRO_DAILY -> LONG_HYDROLOGICAL_HISTORY
            HistoryKind.PIEZOMETRY -> LONG_PIEZOMETRIC_HISTORY
            HistoryKind.TEMPERATURE -> LONG_TEMPERATURE_HISTORY
            HistoryKind.WATER_QUALITY -> LONG_WATER_QUALITY_HISTORY
            HistoryKind.BIOLOGY, HistoryKind.FISH -> LONG_BIOLOGICAL_HISTORY
            HistoryKind.ONDE -> LONG_ONDE_HISTORY
        }
    }
}

/**
 * État de l'abonnement tel que l'application peut le connaître (§ 31). Sans serveur de validation
 * (architecture A, docs/BILLING.md), Google Play ne renvoie au téléphone que les abonnements en
 * vigueur (y compris en période de grâce), avec leur renouvellement automatique : les états
 * « suspendu », « expiré » et « remboursé » se traduisent tous par l'absence d'abonnement.
 */
sealed interface SubscriptionState {
    /** Vérification en cours (démarrage) : droits issus du cache tant qu'il est valable. */
    data object Unknown : SubscriptionState
    data object Free : SubscriptionState
    /** Paiement en attente : aucun droit Premium tant qu'il n'est pas confirmé. */
    data object Pending : SubscriptionState
    data class Active(val plan: String?, val autoRenewing: Boolean, val purchasedAt: Instant?) : SubscriptionState
    /** Abonnement suspendu (paiement refusé ou pause) : aucun droit tant qu'il n'est pas régularisé. */
    data object Suspended : SubscriptionState
    /** Google Play injoignable : droits du cache s'ils datent de moins de 7 jours. */
    data class Error(val message: String) : SubscriptionState
}

/** Dernière vérification réussie, conservée sur le téléphone. */
data class VerifiedEntitlement(val premium: Boolean, val verifiedAt: Instant)

/** Droits effectifs à un instant donné. */
data class Entitlement(
    val premium: Boolean,
    val state: SubscriptionState,
    /** Droits accordés grâce au cache (Google Play momentanément injoignable). */
    val fromCache: Boolean = false,
    val lastVerifiedAt: Instant? = null,
) {
    fun allows(f: PremiumFeature): Boolean = premium

    /** null = pas de limite commerciale. */
    val favoritesLimit: Int? get() = if (premium) null else FreeLimits.FAVORITES
    val alertsLimit: Int? get() = if (premium) null else FreeLimits.ALERTS
    val widgetStations: Int? get() = if (premium) null else FreeLimits.WIDGET_STATIONS

    /** Première date affichable pour ce type de données (null = tout l'historique disponible). */
    fun historyStart(kind: HistoryKind, today: LocalDate): LocalDate? {
        val f = PremiumFeature.forHistory(kind) ?: return null
        if (allows(f)) return null
        return FreeLimits.window(kind)?.let { today.minus(it) }
    }

    companion object {
        val FREE = Entitlement(false, SubscriptionState.Free)

        /**
         * Version personnelle du développeur (type de compilation « perso », jamais publiée sur
         * Google Play) : toutes les fonctions ouvertes, sans abonnement ni achat.
         */
        val OWNER_UNLOCKED = Entitlement(true, SubscriptionState.Free)

        /**
         * Règle unique de calcul des droits : un abonnement confirmé par Google Play donne Premium ;
         * un paiement en attente, non ; si Google Play est injoignable, la dernière vérification
         * réussie vaut pendant [PremiumOffer.OFFLINE_TOLERANCE] au plus.
         */
        fun resolve(state: SubscriptionState, cache: VerifiedEntitlement?, now: Instant): Entitlement = when (state) {
            is SubscriptionState.Active -> Entitlement(true, state, lastVerifiedAt = now)
            SubscriptionState.Free, SubscriptionState.Pending, SubscriptionState.Suspended ->
                Entitlement(false, state, lastVerifiedAt = now)
            SubscriptionState.Unknown, is SubscriptionState.Error -> {
                val valid = cache != null && cache.premium &&
                    !cache.verifiedAt.isAfter(now) &&
                    Duration.between(cache.verifiedAt, now) <= PremiumOffer.OFFLINE_TOLERANCE
                Entitlement(valid, state, fromCache = valid, lastVerifiedAt = cache?.verifiedAt)
            }
        }
    }
}

/**
 * Favoris ou alertes actifs quand le nombre dépasse la limite gratuite (§ 10 et § 22) : rien n'est
 * supprimé. Si l'utilisateur a fait un choix, seuls les éléments choisis (encore existants) sont
 * actifs, dans la limite ; sans choix, les plus anciens.
 */
object ActiveSelection {
    fun <K> active(allInOrder: List<K>, chosen: Set<K>, limit: Int?): List<K> {
        if (limit == null || allInOrder.size <= limit) return allInOrder
        val picked = allInOrder.filter { it in chosen }
        return if (picked.isEmpty()) allInOrder.take(limit) else picked.take(limit)
    }
}

/**
 * Fenêtre d'historique gratuite (§ 11) : seuls les éléments datés depuis [from] sont affichés,
 * mais la dernière observation disponible reste TOUJOURS visible avec sa date, même plus ancienne.
 */
object HistoryWindow {
    fun <T> apply(items: List<T>, from: LocalDate?, dateOf: (T) -> LocalDate): List<T> {
        if (from == null || items.isEmpty()) return items
        val kept = items.filter { !dateOf(it).isBefore(from) }
        if (kept.isNotEmpty()) return kept
        val last = items.maxOf(dateOf)
        return items.filter { dateOf(it) == last }
    }
}
