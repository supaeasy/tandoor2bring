package ch.wolffson.tandoor2bring

import android.app.Activity
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Persönliche Variante: keine Begrenzung, kein In-App-Kauf. */
object FeatureGate {
    const val FREE_LIMIT = Int.MAX_VALUE
    const val enabled = false

    val unlimited: StateFlow<Boolean> = MutableStateFlow(true)
    val used: StateFlow<Int> = MutableStateFlow(0)
    val price: StateFlow<String?> = MutableStateFlow(null)

    fun init(context: Context, scope: CoroutineScope) {}
    fun launchPurchase(activity: Activity) {}
    suspend fun recordTransfer(context: Context, recipes: Int) {}
}
