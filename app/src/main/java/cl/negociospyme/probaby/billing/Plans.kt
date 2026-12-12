package cl.negociospyme.probaby.billing

import android.app.Activity
import android.content.Context
import cl.negociospyme.probaby.ProBabyApp
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

enum class Access { TRIAL, SUBSCRIBED, LIFETIME, FAMILY, EXPIRED }

/** Una opción de compra tal como la entrega Google Play (precio ya formateado en pesos). */
data class Offer(
    val id: String,
    val title: String,
    val price: String,
    val period: String,
    val details: ProductDetails,
    val offerToken: String?,
)

data class PlanState(
    val access: Access = Access.TRIAL,
    val trialDaysLeft: Int = 7,
    val offers: List<Offer> = emptyList(),
    val billingReady: Boolean = false,
    val message: String? = null,
) {
    val entitled get() = access != Access.EXPIRED
}

/**
 * Planes de ProBaby:
 *  - 7 días de prueba gratis desde el primer uso del monitor (sin tarjeta).
 *  - Suscripción `probaby_premium` (los planes base —mensual, anual— se crean en Play Console).
 *  - Opcional: compra única `probaby_lifetime`.
 *  - Familia: si un padre está suscrito, la cámara comparte el acceso con los demás padres vinculados.
 * El teléfono de la cámara siempre es gratis.
 */
object Plans {
    const val SUB_ID = "probaby_premium"
    const val LIFETIME_ID = "probaby_lifetime"
    const val TRIAL_DAYS = 7
    private const val DAY = 86_400_000L
    /** Cuánto se confía en el último estado conocido si Google Play no responde (sin internet). */
    private const val CACHE_MS = 3 * DAY

    private val _state = MutableStateFlow(PlanState())
    val state: StateFlow<PlanState> = _state
    private var client: BillingClient? = null
    private val prefs get() = ProBabyApp.instance.prefs

    fun init(ctx: Context) {
        if (prefs.trialStart == 0L) prefs.trialStart = System.currentTimeMillis()
        recompute()
        if (client != null) return
        val c = BillingClient.newBuilder(ctx.applicationContext)
            .setListener { result, purchases -> if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases.orEmpty(), fromQuery = false) }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()
        client = c
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    _state.update { it.copy(billingReady = true, message = null) }
                    refresh()
                } else {
                    _state.update { it.copy(billingReady = false, message = "Google Play no está disponible. Instala ProBaby desde Google Play para suscribirte.") }
                }
            }
            override fun onBillingServiceDisconnected() { _state.update { it.copy(billingReady = false) } }
        })
    }

    /** Consulta compras vigentes y precios. Se llama al abrir la app y al tocar "Restaurar". */
    fun refresh() {
        val c = client ?: return
        if (!c.isReady) return
        c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()) { r, subs ->
            if (r.responseCode != BillingClient.BillingResponseCode.OK) return@queryPurchasesAsync
            c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { r2, inapp ->
                handle(subs + if (r2.responseCode == BillingClient.BillingResponseCode.OK) inapp else emptyList(), fromQuery = true)
            }
        }
        loadOffers(c)
    }

    private fun loadOffers(c: BillingClient) {
        val products = listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(SUB_ID).setProductType(BillingClient.ProductType.SUBS).build(),
        )
        c.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(products).build()) { r, res ->
            val subs = if (r.responseCode == BillingClient.BillingResponseCode.OK) res.productDetailsList else emptyList()
            val inapp = listOf(QueryProductDetailsParams.Product.newBuilder().setProductId(LIFETIME_ID).setProductType(BillingClient.ProductType.INAPP).build())
            c.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(inapp).build()) { r2, res2 ->
                val life = if (r2.responseCode == BillingClient.BillingResponseCode.OK) res2.productDetailsList else emptyList()
                val offers = ArrayList<Offer>()
                subs.forEach { pd ->
                    // Un plan por cada plan base (mensual, anual...). Se usa la oferta sin descuento.
                    pd.subscriptionOfferDetails.orEmpty()
                        .groupBy { it.basePlanId }
                        .forEach { (base, list) ->
                            val o = list.firstOrNull { it.offerId == null } ?: list.first()
                            val phase = o.pricingPhases.pricingPhaseList.last()
                            val yearly = phase.billingPeriod.contains("Y")
                            offers.add(Offer(base, if (yearly) "Anual" else "Mensual", phase.formattedPrice,
                                if (yearly) "al año" else "al mes", pd, o.offerToken))
                        }
                }
                life.forEach { pd ->
                    pd.oneTimePurchaseOfferDetails?.let { offers.add(Offer(LIFETIME_ID, "Para siempre", it.formattedPrice, "pago único", pd, null)) }
                }
                offers.sortBy { when { it.period == "al mes" -> 0; it.period == "al año" -> 1; else -> 2 } }
                _state.update { it.copy(offers = offers) }
            }
        }
    }

    private fun handle(purchases: List<Purchase>, fromQuery: Boolean) {
        var sub = false; var life = false
        purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }.forEach { p ->
            if (LIFETIME_ID in p.products) life = true
            if (SUB_ID in p.products) sub = true
            if (!p.isAcknowledged) {
                client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {}
            }
        }
        if (life) prefs.lifetime = true
        if (sub) prefs.subCacheUntil = System.currentTimeMillis() + CACHE_MS
        else if (fromQuery) prefs.subCacheUntil = 0L
        recompute()
    }

    /** El padre suscrito comparte su acceso con la familia a través de la cámara. */
    fun ownPremiumUntil(): Long = when {
        prefs.lifetime -> System.currentTimeMillis() + CACHE_MS
        prefs.subCacheUntil > System.currentTimeMillis() -> prefs.subCacheUntil
        else -> 0L
    }

    fun onFamilyPremium(until: Long) {
        if (until > prefs.familyUntil) { prefs.familyUntil = until; recompute() }
    }

    fun recompute() {
        val now = System.currentTimeMillis()
        val trialEnd = prefs.trialStart + TRIAL_DAYS * DAY
        val access = when {
            prefs.lifetime -> Access.LIFETIME
            prefs.subCacheUntil > now -> Access.SUBSCRIBED
            prefs.familyUntil > now -> Access.FAMILY
            now < trialEnd -> Access.TRIAL
            else -> Access.EXPIRED
        }
        val left = ((trialEnd - now + DAY - 1) / DAY).toInt().coerceIn(0, TRIAL_DAYS)
        _state.update { it.copy(access = access, trialDaysLeft = left) }
    }

    fun buy(activity: Activity, offer: Offer) {
        val c = client ?: return
        val pp = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(offer.details)
        offer.offerToken?.let { pp.setOfferToken(it) }
        val r = c.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(pp.build())).build())
        if (r.responseCode != BillingClient.BillingResponseCode.OK)
            _state.update { it.copy(message = "No se pudo abrir el pago (${r.debugMessage.ifBlank { "código " + r.responseCode }}).") }
    }

    const val MANAGE_URL = "https://play.google.com/store/account/subscriptions?sku=$SUB_ID&package=cl.negociospyme.probaby"
}
