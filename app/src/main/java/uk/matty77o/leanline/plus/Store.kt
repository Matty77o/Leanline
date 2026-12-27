package uk.matty77o.leanline.plus

import android.app.Activity
import android.os.Bundle
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import uk.matty77o.leanline.BuildConfig

/**
 * Leanline Plus purchases (Google Play Billing) and AdMob banners (with consent, never personalised), in both the
 * Google Play and the GitHub versions. Purchases in the GitHub version work when it's signed with the same key
 * as the Play version and the phone has Google Play.
 */
object Store {
    /** The Google Play version (no self-updating). Plus and adverts work the same in both. */
    val isPlay = BuildConfig.FLAVOR == "play"

    private val _offers = MutableStateFlow<List<PlusOffer>>(emptyList())
    val offers: StateFlow<List<PlusOffer>> = _offers
    private val _status = MutableStateFlow<String?>("Connecting to Google Play…")
    val status: StateFlow<String?> = _status
    private val _adsReady = MutableStateFlow(false)
    val adsReady: StateFlow<Boolean> = _adsReady

    private var client: BillingClient? = null
    private val details = mutableMapOf<String, ProductDetails>()

    fun init(activity: Activity) {
        val app = activity.applicationContext
        if (client == null) {
            client = BillingClient.newBuilder(app)
                .setListener { r, purchases -> if (r.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases.orEmpty())
                    else if (r.responseCode != BillingClient.BillingResponseCode.USER_CANCELED) _status.value = "The purchase didn't go through (${r.debugMessage.ifBlank { "code ${r.responseCode}" }})." }
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .build()
        }
        connect()
        consentThenAds(activity)
    }

    private fun connect() {
        val c = client ?: return
        if (c.isReady) { load(); return }
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) {
                if (r.responseCode == BillingClient.BillingResponseCode.OK) load()
                else _status.value = "Google Play billing isn't available on this phone right now."
            }
            override fun onBillingServiceDisconnected() { _status.value = "Lost connection to Google Play. Open this page again to retry." }
        })
    }

    private fun load() {
        restore()
        val c = client ?: return
        val q = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(Plus.SUBSCRIPTION).setProductType(BillingClient.ProductType.SUBS).build())).build()
        c.queryProductDetailsAsync(q) { _, res ->
            res.productDetailsList.forEach { details[it.productId] = it }
            val q2 = QueryProductDetailsParams.newBuilder().setProductList(listOf(
                QueryProductDetailsParams.Product.newBuilder().setProductId(Plus.LIFETIME).setProductType(BillingClient.ProductType.INAPP).build())).build()
            c.queryProductDetailsAsync(q2) { _, res2 ->
                res2.productDetailsList.forEach { details[it.productId] = it }
                publishOffers()
            }
        }
    }

    private fun publishOffers() {
        val out = mutableListOf<PlusOffer>()
        details[Plus.SUBSCRIPTION]?.subscriptionOfferDetails.orEmpty()
            .sortedBy { if (it.basePlanId == "monthly") 0 else 1 }
            .forEach { o ->
                val phases = o.pricingPhases.pricingPhaseList
                val full = phases.last()
                val trial = phases.firstOrNull { it.priceAmountMicros == 0L }
                val yearly = o.basePlanId == "yearly"
                out += PlusOffer("${Plus.SUBSCRIPTION}:${o.basePlanId}:${o.offerId ?: ""}", if (yearly) "Yearly" else "Monthly",
                    full.formattedPrice + if (yearly) " a year" else " a month",
                    (if (trial != null) "Free trial first. " else "") + "Cancel any time in Google Play.", o.offerToken)
            }
        details[Plus.LIFETIME]?.oneTimePurchaseOfferDetails?.let {
            out += PlusOffer(Plus.LIFETIME, "Forever", it.formattedPrice, "Pay once, yours for good.")
        }
        // One offer per base plan (the best: Play lists special offers first)
        _offers.value = out.distinctBy { it.title }
        _status.value = if (out.isEmpty()) "Plus isn't on sale yet. Prices appear here once it's set up in Google Play." else null
    }

    fun buy(activity: Activity, offer: PlusOffer) {
        val c = client ?: return
        val pid = offer.id.substringBefore(':')
        val d = details[pid] ?: run { _status.value = "That option isn't available right now."; return }
        val p = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).apply { offer.token?.let { setOfferToken(it) } }.build()
        val r = c.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(p)).build())
        if (r.responseCode != BillingClient.BillingResponseCode.OK) _status.value = "Couldn't open Google Play (${r.debugMessage})."
    }

    /** Checks what this Google account owns (also run at every start). */
    fun restore() {
        val c = client ?: return
        if (!c.isReady) { connect(); return }
        val owned = mutableListOf<Purchase>()
        c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()) { _, subs ->
            owned += subs
            c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { _, one ->
                owned += one
                handle(owned, replace = true)
            }
        }
    }

    private fun handle(purchases: List<Purchase>, replace: Boolean = false) {
        val good = purchases.filter { p -> p.purchaseState == Purchase.PurchaseState.PURCHASED && p.products.any { it == Plus.SUBSCRIPTION || it == Plus.LIFETIME } }
        good.filter { !it.isAcknowledged }.forEach { p ->
            client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { }
        }
        if (good.isNotEmpty()) { Plus.setPurchased(true); _status.value = null }
        else if (replace) Plus.setPurchased(false)
        if (purchases.any { it.purchaseState == Purchase.PurchaseState.PENDING }) _status.value = "Your payment is pending. Plus switches on when it clears."
    }

    // ---------- adverts ----------
    /** UK consent form first (only shown where the law needs it); adverts load only once consent allows. */
    private fun consentThenAds(activity: Activity) {
        if (Plus.active.value) return
        val info = UserMessagingPlatform.getConsentInformation(activity)
        info.requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { if (info.canRequestAds()) startAds(activity) }
        }, { if (info.canRequestAds()) startAds(activity) })
        if (info.canRequestAds()) startAds(activity)
    }

    private fun startAds(activity: Activity) {
        if (_adsReady.value) return
        MobileAds.setRequestConfiguration(RequestConfiguration.Builder()
            .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_PG).build())
        MobileAds.initialize(activity.applicationContext) { _adsReady.value = true }
    }

    /** Can the privacy options (change ad consent) be opened? Required where consent was asked. */
    fun privacyOptionsNeeded(activity: Activity) = UserMessagingPlatform.getConsentInformation(activity).privacyOptionsRequirementStatus ==
        com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    fun openPrivacyOptions(activity: Activity) = UserMessagingPlatform.showPrivacyOptionsForm(activity) { }
}

/** A small banner. Draws nothing with Plus, before consent, or for anyone adverts wouldn't suit. */
@Composable
fun AdBanner(placement: String, modifier: Modifier = Modifier) {
    val plus by Plus.active.collectAsState()
    val ready by Store.adsReady.collectAsState()
    if (plus || !ready || !Plus.adsOn() || BuildConfig.ADMOB_BANNER.isBlank()) return
    AndroidView(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp), factory = { ctx ->
        AdView(ctx).apply {
            adUnitId = BuildConfig.ADMOB_BANNER
            setAdSize(AdSize.BANNER)
            contentDescription = "Advert"
            // Never personalised: Leanline doesn't let ad networks use what you log.
            loadAd(AdRequest.Builder().addNetworkExtrasBundle(com.google.ads.mediation.admob.AdMobAdapter::class.java,
                Bundle().apply { putString("npa", "1") }).build())
        }
    })
}
