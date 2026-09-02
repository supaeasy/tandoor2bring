package ch.wolffson.tandoor2bring

import android.content.Context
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
    val bringListName: String = ""
) {
    val tandoorConfigured: Boolean get() = tandoorUrl.isNotBlank() && tandoorToken.isNotBlank()
    val bringConfigured: Boolean get() = bringEmail.isNotBlank() && bringPassword.isNotBlank()
}

class SettingsRepo(private val context: Context) {

    private object Keys {
        val TANDOOR_URL = stringPreferencesKey("tandoor_url")
        val TANDOOR_TOKEN = stringPreferencesKey("tandoor_token")
        val BRING_EMAIL = stringPreferencesKey("bring_email")
        val BRING_PASSWORD = stringPreferencesKey("bring_password")
        val BRING_LIST_UUID = stringPreferencesKey("bring_list_uuid")
        val BRING_LIST_NAME = stringPreferencesKey("bring_list_name")
    }

    // Token und Passwort werden verschlüsselt abgelegt (siehe CryptoBox) - alles
    // andere hier ist keine echte Zugangsdaten-Information (URL/E-Mail/Listenname).
    val flow: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            tandoorUrl = p[Keys.TANDOOR_URL] ?: "",
            tandoorToken = CryptoBox.decrypt(p[Keys.TANDOOR_TOKEN] ?: ""),
            bringEmail = p[Keys.BRING_EMAIL] ?: "",
            bringPassword = CryptoBox.decrypt(p[Keys.BRING_PASSWORD] ?: ""),
            bringListUuid = p[Keys.BRING_LIST_UUID] ?: "",
            bringListName = p[Keys.BRING_LIST_NAME] ?: ""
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
        }
    }
}
