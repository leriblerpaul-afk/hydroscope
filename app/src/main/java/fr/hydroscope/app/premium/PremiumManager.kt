package fr.hydroscope.app.premium

import fr.hydroscope.core.model.i18n.tr
import android.app.Activity
import android.content.Context
import fr.hydroscope.app.alerts.AlertRule
import fr.hydroscope.app.alerts.AlertStore
import fr.hydroscope.app.env.EnvFavorites
import fr.hydroscope.app.piezo.PiezoRepository
import fr.hydroscope.core.data.FavoritesRepository
import fr.hydroscope.core.model.premium.ActiveSelection
import fr.hydroscope.core.model.premium.Entitlement
import fr.hydroscope.core.model.premium.HistoryKind
import fr.hydroscope.core.model.premium.PremiumFeature
import fr.hydroscope.core.model.premium.PremiumOffer
import fr.hydroscope.core.model.premium.SubscriptionState
import fr.hydroscope.core.model.premium.VerifiedEntitlement
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.LocalDate

/** Mémoire locale des droits et des choix « favoris / alertes actifs ». Jamais une preuve d'achat à elle seule. */
@Serializable
private data class PremiumFile(
    /** Résultat de la dernière vérification réussie auprès de Google Play. */
    val premium: Boolean = false,
    val verifiedAtEpochSec: Long? = null,
    /** Formule connue pour un jeton d'achat (renseignée quand l'achat est fait depuis ce téléphone). */
    val planByToken: Map<String, String> = emptyMap(),
    val launchedPlan: String? = null,
    /** Favoris choisis comme actifs en version gratuite (clés « s: », « n: », « e: »). */
    val activeFavorites: List<String> = emptyList(),
    /** Alertes choisies comme actives en version gratuite. */
    val activeAlerts: List<String> = emptyList(),
)

/** Moments de proposition Premium (cahier des charges § 27), toujours fermables. */
enum class LimitPrompt(val title: String, val message: String) {
    FAVORITES(
        tr("Cinq favoris en version gratuite", "Five favourites in the free version"),
        tr("Vous suivez déjà cinq stations. Avec HydroScope Premium, suivez tous les cours d'eau, nappes et sites qui vous intéressent, sans limite commerciale. Aucun favori existant n'a été retiré.", "You already follow five stations. With HydroScope Premium, follow all the rivers, aquifers and sites you care about, with no commercial limit. No existing favourite has been removed."),
    ),
    ALERTS(
        tr("Deux alertes actives en version gratuite", "Two active alerts in the free version"),
        tr("Vous avez déjà deux alertes actives. Avec HydroScope Premium, configurez des alertes sur toutes les stations qui comptent pour vous. Vous pouvez aussi désactiver une alerte existante.", "You already have two active alerts. With HydroScope Premium, set up alerts on all the stations that matter to you. You can also turn off an existing alert."),
    ),
    HISTORY(
        tr("Historique complet avec Premium", "Full history with Premium"),
        tr("La version gratuite affiche une période récente, différente selon le type de données. HydroScope Premium donne accès à l'intégralité des chroniques disponibles.", "The free version shows a recent period, which differs by data type. HydroScope Premium gives access to all available records."),
    ),
    ADVANCED_STATS(
        tr("Statistiques avancées avec Premium", "Advanced statistics with Premium"),
        tr("Débits caractéristiques d'étiage (QMNA5, VCN), courbe des débits classés, périodes de retour et comparaisons interannuelles sont réservés à HydroScope Premium.", "Characteristic low flows (QMNA5, VCN), flow duration curve, return periods and year-on-year comparisons are reserved for HydroScope Premium."),
    ),
    CSV_EXPORT(
        tr("Export CSV avec Premium", "CSV export with Premium"),
        tr("L'export des chroniques au format CSV est réservé à HydroScope Premium. Le partage des graphiques reste gratuit.", "Exporting records in CSV format is reserved for HydroScope Premium. Sharing charts remains free."),
    ),
    ANALYSES(
        tr("Outils d'analyse avec Premium", "Analysis tools with Premium"),
        tr("Comparaison interannuelle, seuils et épisodes (connexion, crue, étiage), calendrier hydrologique et comparateur multistation sont réservés à HydroScope Premium.", "Year-on-year comparison, thresholds and episodes (connection, flood, low flow), hydrological calendar and multi-station comparator are reserved for HydroScope Premium."),
    ),
    WIDGET(
        tr("Widget à plusieurs stations avec Premium", "Multi-station widget with Premium"),
        tr("En version gratuite, le widget affiche une station : votre premier favori actif. Avec HydroScope Premium, il affiche plusieurs stations.", "In the free version, the widget shows one station: your first active favourite. With HydroScope Premium, it shows several stations."),
    ),
}

/**
 * Point d'entrée unique des droits Free / Premium (cahier des charges § 29 à § 31) : état de
 * l'abonnement, droits effectifs, limites des favoris et des alertes, sélection des éléments actifs
 * après un retour à la version gratuite. Tous les écrans, le widget et les alertes passent par ici.
 */
class PremiumManager(
    context: Context,
    private val gateway: BillingGateway,
    private val favorites: FavoritesRepository,
    private val piezo: PiezoRepository,
    private val envFavorites: EnvFavorites,
    private val alerts: AlertStore,
    private val clock: () -> Instant = Instant::now,
    /** true uniquement dans la version personnelle « perso » (jamais publiée) : tout est débloqué. */
    val ownerUnlock: Boolean = false,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val file = File(context.applicationContext.filesDir, "premium/etat.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val lock = Mutex()
    private val stored = MutableStateFlow<PremiumFile?>(null)

    val catalog: StateFlow<CatalogState> get() = gateway.catalog
    val messages: SharedFlow<String> get() = gateway.messages
    val snapshot: StateFlow<PlaySnapshot> get() = gateway.snapshot

    /** Droits effectifs, recalculés à chaque réponse de Google Play. */
    val entitlement: StateFlow<Entitlement> = if (ownerUnlock) MutableStateFlow(Entitlement.OWNER_UNLOCKED) else
        combine(gateway.snapshot, stored.filterNotNull()) { snap, f ->
            val e = Entitlement.resolve(snap.state, f.cache(), clock())
            val plan = snap.owned?.purchaseToken?.let { f.planByToken[it] }
            val st = e.state
            if (st is SubscriptionState.Active && plan != null) e.copy(state = st.copy(plan = plan)) else e
        }.stateIn(scope, SharingStarted.Eagerly, Entitlement(false, SubscriptionState.Unknown))

    init {
        scope.launch { load() }
        // Mémorise chaque vérification réussie (base du cache hors connexion de 7 jours).
        scope.launch {
            gateway.snapshot.collect { snap ->
                val verified = when (snap.state) {
                    is SubscriptionState.Active -> true
                    SubscriptionState.Free, SubscriptionState.Pending, SubscriptionState.Suspended -> false
                    else -> null
                } ?: return@collect
                val at = snap.checkedAt ?: clock()
                edit { f ->
                    val token = snap.owned?.purchaseToken
                    val planMap = if (verified && token != null && token !in f.planByToken && f.launchedPlan != null) {
                        f.planByToken + (token to f.launchedPlan)
                    } else f.planByToken
                    f.copy(
                        premium = verified,
                        verifiedAtEpochSec = at.epochSecond,
                        planByToken = planMap,
                        launchedPlan = if (planMap != f.planByToken) null else f.launchedPlan,
                    )
                }
            }
        }
    }

    private fun PremiumFile.cache(): VerifiedEntitlement? =
        verifiedAtEpochSec?.let { VerifiedEntitlement(premium, Instant.ofEpochSecond(it)) }

    private suspend fun load(): PremiumFile {
        stored.value?.let { return it }
        val f = withContext(Dispatchers.IO) {
            runCatching { if (file.exists()) json.decodeFromString(PremiumFile.serializer(), file.readText()) else PremiumFile() }
                .getOrDefault(PremiumFile())
        }
        stored.compareAndSet(null, f)
        return stored.value ?: f
    }

    private suspend fun edit(transform: (PremiumFile) -> PremiumFile) = lock.withLock {
        val next = transform(load())
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(PremiumFile.serializer(), next))
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
        stored.value = next
    }

    /** Droits à cet instant, y compris hors de l'interface (alertes en arrière-plan, widget). */
    suspend fun entitlementNow(): Entitlement {
        if (ownerUnlock) return Entitlement.OWNER_UNLOCKED
        val f = load()
        return Entitlement.resolve(gateway.snapshot.value.state, f.cache(), clock())
    }

    suspend fun allows(feature: PremiumFeature): Boolean = entitlementNow().allows(feature)

    fun historyStart(kind: HistoryKind, today: LocalDate = LocalDate.now()): LocalDate? = entitlement.value.historyStart(kind, today)

    private var lastRefresh: Instant? = null

    /** Restauration et actualisation des droits (démarrage, retour au premier plan, bouton « Restaurer »). */
    fun refresh(force: Boolean = false) {
        if (ownerUnlock) return
        val now = clock()
        val last = lastRefresh
        if (!force && last != null && now.epochSecond - last.epochSecond < 60) return
        lastRefresh = now
        scope.launch { runCatching { gateway.refresh() } }
    }

    suspend fun purchase(activity: Activity, option: PlanOption): String? {
        edit { it.copy(launchedPlan = option.plan) }
        return gateway.purchase(activity, option, (entitlement.value.state as? SubscriptionState.Active)?.plan)
    }

    /** Page Google Play de gestion de l'abonnement (résiliation, moyen de paiement). */
    fun manageUrl(packageName: String) =
        "https://play.google.com/store/account/subscriptions?sku=${PremiumOffer.PRODUCT_ID}&package=$packageName"

    // ------------------------------------------------------------------ favoris (§ 9 et § 10)

    /** Tous les favoris, toutes catégories : stations, nappes, puis températures, assecs et qualité. */
    val favoriteKeys: Flow<List<String>> = combine(favorites.observe(), piezo.observeFollowed(), envFavorites.observe()) { s, n, e ->
        s.map { "s:$it" } + n.map { "n:$it" } + e.map { "e:${it.key}" }
    }

    /** Favoris actifs ; null = tous (Premium, ou pas plus que la limite gratuite). */
    val activeFavorites: Flow<Set<String>?> = combine(favoriteKeys, entitlement, stored.filterNotNull()) { keys, e, f ->
        val limit = e.favoritesLimit
        if (limit == null || keys.size <= limit) null else ActiveSelection.active(keys, f.activeFavorites.toSet(), limit).toSet()
    }

    suspend fun activeFavoritesNow(): Set<String>? {
        val keys = favoriteKeys.first()
        val limit = entitlementNow().favoritesLimit
        if (limit == null || keys.size <= limit) return null
        return ActiveSelection.active(keys, load().activeFavorites.toSet(), limit).toSet()
    }

    /** Ajout autorisé ? (jamais de suppression d'un favori existant pour faire de la place). */
    suspend fun canAddFavorite(): Boolean {
        val limit = entitlementNow().favoritesLimit ?: return true
        return favoriteKeys.first().size < limit
    }

    suspend fun chooseActiveFavorites(keys: List<String>) = edit { it.copy(activeFavorites = keys) }

    /** Retrait d'un favori à la demande de l'utilisateur (jamais automatiquement). */
    suspend fun removeFavorite(key: String) {
        val body = key.substringAfter(':')
        when (key.substringBefore(':')) {
            "s" -> fr.hydroscope.core.model.StationId.parse(body)?.let { favorites.remove(it) }
            "n" -> piezo.setFollowed(body, false)
            "e" -> fr.hydroscope.app.env.EnvFavorite.parse(body)?.let { envFavorites.set(it, false) }
        }
    }

    // ------------------------------------------------------------------ alertes (§ 22)

    /** Alertes réellement contrôlées : activées par l'utilisateur et dans la limite de sa formule. */
    fun activeAlertIds(rules: List<AlertRule>, e: Entitlement, chosen: List<String>): Set<String> {
        val enabled = rules.filter { it.enabled }.map { it.id }
        return ActiveSelection.active(enabled, chosen.toSet(), e.alertsLimit).toSet()
    }

    val activeAlerts: Flow<Set<String>> = combine(alerts.observe(), entitlement, stored.filterNotNull()) { rules, e, f ->
        activeAlertIds(rules, e, f.activeAlerts)
    }

    suspend fun activeAlertsNow(): Set<String> = activeAlertIds(alerts.all(), entitlementNow(), load().activeAlerts)

    /** Activation (ou création) d'une alerte autorisée ? */
    suspend fun canEnableAlert(): Boolean {
        val limit = entitlementNow().alertsLimit ?: return true
        return alerts.all().count { it.enabled } < limit
    }

    suspend fun chooseActiveAlerts(ids: List<String>) = edit { it.copy(activeAlerts = ids) }

    /** Nombre de favoris et d'alertes au-delà de la limite gratuite (pour informer l'utilisateur). */
    val overLimit: Flow<Pair<Int, Int>> = combine(favoriteKeys, alerts.observe(), entitlement) { keys, rules, e ->
        val fav = e.favoritesLimit?.let { (keys.size - it).coerceAtLeast(0) } ?: 0
        val al = e.alertsLimit?.let { (rules.count { r -> r.enabled } - it).coerceAtLeast(0) } ?: 0
        fav to al
    }

    fun premiumFlow(): Flow<Boolean> = entitlement.map { it.premium }

    // ------------------------------------------------------------------ propositions Premium

    private val _prompts = kotlinx.coroutines.flow.MutableSharedFlow<LimitPrompt>(extraBufferCapacity = 1)
    /** Propositions à afficher (une boîte de dialogue fermable, gérée à la racine de l'interface). */
    val prompts: SharedFlow<LimitPrompt> = _prompts

    fun prompt(p: LimitPrompt) { _prompts.tryEmit(p) }

    /** Contrôle métier avant l'ajout d'un favori : false (et proposition) si la limite est atteinte. */
    suspend fun guardFavoriteAdd(): Boolean = canAddFavorite().also { if (!it) prompt(LimitPrompt.FAVORITES) }

    /** Contrôle métier avant la création ou l'activation d'une alerte. */
    suspend fun guardAlertEnable(): Boolean = canEnableAlert().also { if (!it) prompt(LimitPrompt.ALERTS) }

    /** Contrôle d'une fonction réservée (export, statistiques avancées…). */
    suspend fun guard(feature: PremiumFeature, p: LimitPrompt): Boolean = allows(feature).also { if (!it) prompt(p) }
}
