package fr.hydroscope.app.premium

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import fr.hydroscope.core.model.premium.PremiumOffer
import fr.hydroscope.core.model.premium.PurchaseSignature
import fr.hydroscope.core.model.premium.SubscriptionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import kotlin.coroutines.resume

/**
 * Intégration directe de Google Play Billing (architecture A, docs/BILLING.md) :
 * reconnexion automatique, récupération des formules et des offres auxquelles l'utilisateur a droit,
 * achat, changement de formule, acquittement idempotent, restauration à chaque démarrage et retour
 * au premier plan. Aucune donnée d'achat n'est inventée : sans réponse de Google Play, l'état est
 * « Erreur » et les droits ne viennent que du cache de 7 jours ([fr.hydroscope.core.model.premium.Entitlement.resolve]).
 */
class PlayBillingGateway(
    context: Context,
    /** Clé publique de licence (BuildConfig.PLAY_LICENSE_KEY) ; vide = pas de contrôle de signature. */
    private val licenseKey: String,
) : BillingGateway {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _snapshot = MutableStateFlow(PlaySnapshot())
    private val _catalog = MutableStateFlow<CatalogState>(CatalogState.Loading)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    override val snapshot: StateFlow<PlaySnapshot> = _snapshot
    override val catalog: StateFlow<CatalogState> = _catalog
    override val messages: SharedFlow<String> = _messages

    private val refreshLock = Mutex()
    private var details: ProductDetails? = null

    private val listener = PurchasesUpdatedListener { result, purchases ->
        scope.launch {
            when (result.responseCode) {
                BillingResponseCode.OK -> {
                    if (purchases.orEmpty().any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
                        _messages.tryEmit("Paiement en attente : Premium sera activé dès que Google Play l'aura confirmé.")
                    }
                    refresh()
                    if (_snapshot.value.state is SubscriptionState.Active) _messages.tryEmit("Merci ! HydroScope Premium est activé.")
                }
                BillingResponseCode.USER_CANCELED -> _messages.tryEmit("Achat annulé. Rien n'a été facturé.")
                BillingResponseCode.ITEM_ALREADY_OWNED -> {
                    _messages.tryEmit("Cet abonnement est déjà actif sur votre compte Google Play : il a été restauré.")
                    refresh()
                }
                else -> _messages.tryEmit("Achat non abouti : ${describe(result)}")
            }
        }
    }

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(listener)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    private suspend fun connect(): BillingResult {
        if (client.isReady) return BillingResult.newBuilder().setResponseCode(BillingResponseCode.OK).build()
        return suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    if (cont.isActive) cont.resume(billingResult)
                }
                override fun onBillingServiceDisconnected() {
                    // Reconnexion automatique activée : rien à faire ici.
                }
            })
        }
    }

    override suspend fun refresh() = refreshLock.withLock {
        // Jamais d'attente infinie : sans réponse en 20 s, l'état devient « Erreur » (cache de 7 jours).
        val done = withTimeoutOrNull(20_000) { doRefresh(); true }
        if (done == null) {
            _snapshot.value = PlaySnapshot(SubscriptionState.Error("Google Play ne répond pas"), checkedAt = Instant.now())
            if (_catalog.value is CatalogState.Loading) _catalog.value = CatalogState.Unavailable("Google Play ne répond pas.")
        }
    }

    private suspend fun doRefresh() {
        val setup = runCatching { connect() }.getOrElse {
            _snapshot.value = PlaySnapshot(SubscriptionState.Error(it.message ?: "Google Play indisponible"), checkedAt = Instant.now())
            _catalog.value = CatalogState.Unavailable("Google Play indisponible sur cet appareil.")
            return
        }
        if (setup.responseCode != BillingResponseCode.OK) {
            _snapshot.value = PlaySnapshot(SubscriptionState.Error(describe(setup)), checkedAt = Instant.now())
            _catalog.value = CatalogState.Unavailable("Google Play ne répond pas (${describe(setup)}).")
            return
        }
        queryPurchases()
        queryCatalog()
    }

    private suspend fun queryPurchases() {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(ProductType.SUBS)
            .includeSuspendedSubscriptions(true)
            .build()
        val (result, purchases) = suspendCancellableCoroutine<Pair<BillingResult, List<Purchase>>> { cont ->
            client.queryPurchasesAsync(params) { r, list -> if (cont.isActive) cont.resume(r to list) }
        }
        if (result.responseCode != BillingResponseCode.OK) {
            _snapshot.value = PlaySnapshot(SubscriptionState.Error(describe(result)), checkedAt = Instant.now())
            return
        }
        val mine = purchases.filter { PremiumOffer.PRODUCT_ID in it.products && signatureOk(it) }
        // Priorité : abonnement en vigueur, puis en attente, puis suspendu.
        val active = mine.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isSuspended }
        val pending = mine.firstOrNull { it.purchaseState == Purchase.PurchaseState.PENDING }
        val suspended = mine.firstOrNull { it.isSuspended }
        val chosen = active ?: pending ?: suspended
        active?.let { acknowledge(it) }
        val state = when {
            active != null -> SubscriptionState.Active(plan = null, autoRenewing = active.isAutoRenewing, purchasedAt = Instant.ofEpochMilli(active.purchaseTime))
            pending != null -> SubscriptionState.Pending
            suspended != null -> SubscriptionState.Suspended
            else -> SubscriptionState.Free
        }
        _snapshot.value = PlaySnapshot(state, chosen?.toOwned(), Instant.now())
    }

    /** Acquittement idempotent : seulement un achat confirmé et pas encore acquitté (jamais un paiement en attente). */
    private suspend fun acknowledge(p: Purchase) {
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED || p.isAcknowledged) return
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()
        val r = suspendCancellableCoroutine<BillingResult> { cont ->
            client.acknowledgePurchase(params) { res -> if (cont.isActive) cont.resume(res) }
        }
        if (r.responseCode != BillingResponseCode.OK) {
            // Nouvel essai au prochain rafraîchissement (démarrage, retour au premier plan).
            Log.w(TAG, "Acquittement à réessayer : ${describe(r)}")
        }
    }

    private fun signatureOk(p: Purchase): Boolean {
        if (licenseKey.isBlank()) return true
        val ok = PurchaseSignature.verify(licenseKey, p.originalJson, p.signature)
        if (!ok) Log.w(TAG, "Signature d'achat invalide : achat ignoré")
        return ok
    }

    private suspend fun queryCatalog() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PremiumOffer.PRODUCT_ID)
                        .setProductType(ProductType.SUBS)
                        .build(),
                ),
            )
            .build()
        val (result, list) = suspendCancellableCoroutine<Pair<BillingResult, List<ProductDetails>>> { cont ->
            client.queryProductDetailsAsync(params) { r, res -> if (cont.isActive) cont.resume(r to res.productDetailsList) }
        }
        val product = list.firstOrNull { it.productId == PremiumOffer.PRODUCT_ID }
        if (result.responseCode != BillingResponseCode.OK || product == null) {
            details = null
            _catalog.value = CatalogState.Unavailable(
                if (result.responseCode != BillingResponseCode.OK) "Formules indisponibles (${describe(result)})."
                else "Les formules ne sont pas encore proposées sur Google Play.",
            )
            return
        }
        details = product
        _catalog.value = CatalogState.Ready(plansOf(product))
    }

    override suspend fun purchase(activity: Activity, option: PlanOption, currentPlan: String?): String? {
        val product = details ?: return "Formules non chargées : vérifiez la connexion puis réessayez."
        val owned = _snapshot.value.owned?.takeIf { !it.pending }
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(product)
            .setOfferToken(option.offerToken)
            .build()
        val builder = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(productParams))
        if (owned != null) {
            // Changement de formule : mécanisme officiel, l'ancien abonnement est remplacé (jamais deux
            // abonnements). Passage à l'annuel immédiat avec crédit du temps restant ; passage au
            // mensuel à l'échéance de la période annuelle payée. Google Play affiche les conditions exactes.
            val mode = if (option.plan == PremiumOffer.PLAN_MONTHLY && currentPlan == PremiumOffer.PLAN_YEARLY) {
                BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.DEFERRED
            } else {
                BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.WITH_TIME_PRORATION
            }
            @Suppress("DEPRECATION")
            builder.setSubscriptionUpdateParams(
                BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                    .setOldPurchaseToken(owned.purchaseToken)
                    .setSubscriptionReplacementMode(mode)
                    .build(),
            )
        }
        val r = withContext(Dispatchers.Main) { client.launchBillingFlow(activity, builder.build()) }
        return if (r.responseCode == BillingResponseCode.OK) null else "Impossible d'ouvrir Google Play : ${describe(r)}"
    }

    companion object {
        private const val TAG = "HydroScopeBilling"

        fun plansOf(product: ProductDetails): List<PlanOption> {
            val offers = product.subscriptionOfferDetails.orEmpty()
            return offers.groupBy { it.basePlanId }.mapNotNull { (plan, list) ->
                // Google Play ne renvoie que les offres auxquelles l'utilisateur a droit : l'essai n'est
                // proposé que s'il figure dans la réponse (jamais simulé localement).
                val chosen = list.firstOrNull { it.offerId == PremiumOffer.TRIAL_OFFER }
                    ?: list.firstOrNull { it.offerId == null }
                    ?: return@mapNotNull null
                val phases = chosen.pricingPhases.pricingPhaseList
                val recurring = phases.lastOrNull() ?: return@mapNotNull null
                val free = phases.firstOrNull { it.priceAmountMicros == 0L }
                PlanOption(
                    plan = plan,
                    offerId = chosen.offerId,
                    offerToken = chosen.offerToken,
                    recurringPrice = recurring.formattedPrice,
                    recurringPriceMicros = recurring.priceAmountMicros,
                    currency = recurring.priceCurrencyCode,
                    billingPeriod = recurring.billingPeriod,
                    freeTrialPeriod = free?.billingPeriod,
                )
            }.sortedBy { if (it.plan == PremiumOffer.PLAN_YEARLY) 0 else 1 }
        }

        fun describe(r: BillingResult): String = when (r.responseCode) {
            BillingResponseCode.BILLING_UNAVAILABLE -> "Google Play Billing indisponible sur cet appareil ou ce compte"
            BillingResponseCode.SERVICE_UNAVAILABLE, BillingResponseCode.NETWORK_ERROR -> "pas de connexion à Google Play"
            BillingResponseCode.SERVICE_DISCONNECTED -> "service Google Play déconnecté"
            BillingResponseCode.ITEM_UNAVAILABLE -> "formule indisponible"
            BillingResponseCode.DEVELOPER_ERROR -> "configuration de l'application à vérifier"
            BillingResponseCode.FEATURE_NOT_SUPPORTED -> "fonction non prise en charge par cette version de Google Play"
            BillingResponseCode.ITEM_ALREADY_OWNED -> "abonnement déjà actif"
            else -> "code ${r.responseCode}" + (r.debugMessage.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
        }
    }

    private fun Purchase.toOwned() = OwnedSubscription(
        purchaseToken = purchaseToken,
        pending = purchaseState == Purchase.PurchaseState.PENDING,
        suspended = isSuspended,
        autoRenewing = isAutoRenewing,
        acknowledged = isAcknowledged,
        purchaseTime = Instant.ofEpochMilli(purchaseTime),
    )
}
