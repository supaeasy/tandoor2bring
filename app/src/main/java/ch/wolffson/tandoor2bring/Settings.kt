package ch.wolffson.tandoor2bring

import android.content.Context
import ch.wolffson.tandoor2bring.optimize.OptimizerConfig
import ch.wolffson.tandoor2bring.optimize.Place
import ch.wolffson.tandoor2bring.shop.Shop
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal val Context.dataStore by preferencesDataStore(name = "settings")

data class AppSettings(
    val tandoorUrl: String = "",
    val tandoorToken: String = "",
    val bringEmail: String = "",
    val bringPassword: String = "",
    val bringListUuid: String = "",
    val bringListName: String = "",
    // Einkaufs-Optimierer
    val home: Place = Place.DEFAULT_HOME,
    val shopPlaces: Map<Shop, Place> = Place.DEFAULT_SHOPS,
    val chfPerHour: Double = 30.0,
    val aligroMeatBonusPercent: Double = 15.0,
    val stopMinutes: Double = 12.0,
    val aligroStopMinutes: Double = 20.0,
    // LLM, das die Treffer beurteilt: eigener Server (OpenAI-kompatibel) oder manuell über Claude Cowork
    val llmUseApi: Boolean = true,
    val llmBaseUrl: String = "",
    val llmApiKey: String = "",
    val llmModel: String = ""
) {
    val tandoorConfigured: Boolean get() = tandoorUrl.isNotBlank() && tandoorToken.isNotBlank()
    val bringConfigured: Boolean get() = bringEmail.isNotBlank() && bringPassword.isNotBlank()
    val llmApiConfigured: Boolean get() = llmUseApi && llmBaseUrl.isNotBlank() && llmModel.isNotBlank()

    fun optimizerConfig() = OptimizerConfig(
        chfPerHour = chfPerHour,
        stopMinutes = Shop.entries.associateWith { if (it == Shop.ALIGRO) aligroStopMinutes else stopMinutes },
        aligroMeatFactor = 1 - aligroMeatBonusPercent / 100
    )
}

class SettingsRepo(private val context: Context) {

    private object Keys {
        val TANDOOR_URL = stringPreferencesKey("tandoor_url")
        val TANDOOR_TOKEN = stringPreferencesKey("tandoor_token")
        val BRING_EMAIL = stringPreferencesKey("bring_email")
        val BRING_PASSWORD = stringPreferencesKey("bring_password")
        val BRING_LIST_UUID = stringPreferencesKey("bring_list_uuid")
        val BRING_LIST_NAME = stringPreferencesKey("bring_list_name")
        val HOME = stringPreferencesKey("opt_home")
        val CHF_PER_HOUR = stringPreferencesKey("opt_chf_per_hour")
        val ALIGRO_MEAT_BONUS = stringPreferencesKey("opt_aligro_meat_bonus")
        val STOP_MINUTES = stringPreferencesKey("opt_stop_minutes")
        val ALIGRO_STOP_MINUTES = stringPreferencesKey("opt_aligro_stop_minutes")
        fun shopPlace(shop: Shop) = stringPreferencesKey("opt_place_${shop.name.lowercase()}")
        val LLM_USE_API = stringPreferencesKey("llm_use_api")
        val LLM_BASE_URL = stringPreferencesKey("llm_base_url")
        val LLM_API_KEY = stringPreferencesKey("llm_api_key")
        val LLM_MODEL = stringPreferencesKey("llm_model")
    }

    // Token, Passwort und LLM-API-Key werden verschlüsselt abgelegt (siehe CryptoBox) - alles
    // andere hier ist keine echte Zugangsdaten-Information (URL/E-Mail/Listenname).
    val flow: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            tandoorUrl = p[Keys.TANDOOR_URL] ?: "",
            tandoorToken = CryptoBox.decrypt(p[Keys.TANDOOR_TOKEN] ?: ""),
            bringEmail = p[Keys.BRING_EMAIL] ?: "",
            bringPassword = CryptoBox.decrypt(p[Keys.BRING_PASSWORD] ?: ""),
            bringListUuid = p[Keys.BRING_LIST_UUID] ?: "",
            bringListName = p[Keys.BRING_LIST_NAME] ?: "",
            home = Place.decode(p[Keys.HOME]) ?: Place.DEFAULT_HOME,
            shopPlaces = Shop.entries.associateWith { shop ->
                Place.decode(p[Keys.shopPlace(shop)]) ?: Place.DEFAULT_SHOPS.getValue(shop)
            },
            chfPerHour = p[Keys.CHF_PER_HOUR]?.toDoubleOrNull() ?: 30.0,
            aligroMeatBonusPercent = p[Keys.ALIGRO_MEAT_BONUS]?.toDoubleOrNull() ?: 15.0,
            stopMinutes = p[Keys.STOP_MINUTES]?.toDoubleOrNull() ?: 12.0,
            aligroStopMinutes = p[Keys.ALIGRO_STOP_MINUTES]?.toDoubleOrNull() ?: 20.0,
            llmUseApi = p[Keys.LLM_USE_API] != "false",
            llmBaseUrl = p[Keys.LLM_BASE_URL] ?: "",
            llmApiKey = CryptoBox.decrypt(p[Keys.LLM_API_KEY] ?: ""),
            llmModel = p[Keys.LLM_MODEL] ?: ""
        )
    }

    suspend fun save(s: AppSettings) {
        context.dataStore.edit { p ->
            p[Keys.TANDOOR_URL] = s.tandoorUrl.trim().trimEnd('/')
            p[Keys.TANDOOR_TOKEN] = CryptoBox.encrypt(s.tandoorToken.trim())
            p[Keys.BRING_EMAIL] = s.bringEmail.trim()
            p[Keys.BRING_PASSWORD] = CryptoBox.encrypt(s.bringPassword)
            p[Keys.BRING_LIST_UUID] = s.bringListUuid
            p[Keys.BRING_LIST_NAME] = s.bringListName
            p[Keys.HOME] = s.home.encode()
            s.shopPlaces.forEach { (shop, place) -> p[Keys.shopPlace(shop)] = place.encode() }
            p[Keys.CHF_PER_HOUR] = s.chfPerHour.toString()
            p[Keys.ALIGRO_MEAT_BONUS] = s.aligroMeatBonusPercent.toString()
            p[Keys.STOP_MINUTES] = s.stopMinutes.toString()
            p[Keys.ALIGRO_STOP_MINUTES] = s.aligroStopMinutes.toString()
            p[Keys.LLM_USE_API] = s.llmUseApi.toString()
            p[Keys.LLM_BASE_URL] = s.llmBaseUrl.trim().trimEnd('/')
            p[Keys.LLM_API_KEY] = CryptoBox.encrypt(s.llmApiKey.trim())
            p[Keys.LLM_MODEL] = s.llmModel.trim()
        }
    }
}
