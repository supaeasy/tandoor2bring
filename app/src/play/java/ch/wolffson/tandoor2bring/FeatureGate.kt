package ch.wolffson.tandoor2bring

import android.app.Activity
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Play-Store-Variante: die ersten [FREE_LIMIT] Rezeptübertragungen sind
 * gratis, danach schaltet der einmalige In-App-Kauf [PRODUCT_ID]
 * unbegrenzte Übertragungen frei.
 */
object FeatureGate : PurchasesUpdatedListener {
    const val FREE_LIMIT = 30
    const val PRODUCT_ID = "unlimited_transfers"
    const val enabled = true

    private val TRANSFER_COUNT = intPreferencesKey("transfer_count")

    private val _unlimited = MutableStateFlow(false)
    val unlimited: StateFlow<Boolean> = _unlimited
    private val _used = MutableStateFlow(0)
    val used: StateFlow<Int> = _used
    private val _price = MutableStateFlow<String?>(null)
    val price: StateFlow<String?> = _price

    private var billingClient: BillingClient? = null
    private var productDetails: ProductDetails? = null

    fun init(context: Context, scope: CoroutineScope) {
        scope.launch {
            context.dataStore.data
                .map { it[TRANSFER_COUNT] ?: 0 }
                .collect { _used.value = it }
        }
        val client = BillingClient.newBuilder(context)
            .setListener(this)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
            )
            .build()
        billingClient = client
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    refreshPurchases()
                    loadProduct()
                }
            }

            override fun onBillingServiceDisconnected() {
                // Verbindung wird beim nächsten App-Start neu aufgebaut
            }
        })
    }

    /** Stellt einen früheren Kauf wieder her (z. B. nach Neuinstallation). */
    private fun refreshPurchases() {
        billingClient?.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        ) { _, purchases -> purchases.forEach { handlePurchase(it) } }
    }

    private fun loadProduct() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            )
            .build()
        billingClient?.queryProductDetailsAsync(params) { result, details ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                productDetails = details.firstOrNull()
                _price.value = productDetails?.oneTimePurchaseOfferDetails?.formattedPrice
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        if (result.responseCode == BillingClient.BillingResponseCode.OK) {
            purchases?.forEach { handlePurchase(it) }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
            purchase.products.contains(PRODUCT_ID)
        ) {
            _unlimited.value = true
            if (!purchase.isAcknowledged) {
                billingClient?.acknowledgePurchase(
                    AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(purchase.purchaseToken)
                        .build()
                ) { }
            }
        }
    }

    fun launchPurchase(activity: Activity) {
        val details = productDetails ?: return
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .build()
                )
            )
            .build()
        billingClient?.launchBillingFlow(activity, flowParams)
    }

    suspend fun recordTransfer(context: Context, recipes: Int) {
        context.dataStore.edit { p ->
            p[TRANSFER_COUNT] = (p[TRANSFER_COUNT] ?: 0) + recipes
        }
    }
}
