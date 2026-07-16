package ch.wolffson.tandoor2bring

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

data class BringSession(val userUuid: String, val accessToken: String, val defaultListUuid: String)
data class BringShoppingList(val uuid: String, val name: String)
data class BringItem(val name: String, val spec: String)

class BringException(message: String) : Exception(message)

/**
 * Client für die inoffizielle Bring!-API (api.getbring.com), wie sie auch von
 * Home Assistant / python-bring-api verwendet wird.
 */
class BringClient {

    companion object {
        private const val BASE = "https://api.getbring.com/rest"
        // Öffentlich bekannter API-Key der Bring!-Web-App
        private const val API_KEY = "cof4Nc6D8saplXjE3h3HXqHH8m7VU2i1Gs0g85Sp"
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun Request.Builder.bringHeaders(accessToken: String? = null): Request.Builder {
        header("X-BRING-API-KEY", API_KEY)
        header("X-BRING-CLIENT", "android")
        header("X-BRING-CLIENT-SOURCE", "android")
        if (accessToken != null) header("Authorization", "Bearer $accessToken")
        return this
    }

    private suspend fun call(req: Request): JsonObject? = withContext(Dispatchers.IO) {
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val hint = if (resp.code == 401) " (E-Mail/Passwort prüfen)" else ""
                throw BringException("Bring! HTTP ${resp.code}$hint: ${body.take(200)}")
            }
            if (body.isBlank()) null else json.parseToJsonElement(body).jsonObject
        }
    }

    suspend fun login(email: String, password: String): BringSession {
        val form = FormBody.Builder()
            .add("email", email)
            .add("password", password)
            .build()
        val req = Request.Builder()
            .url("$BASE/v2/bringauth")
            .post(form)
            .bringHeaders()
            .build()
        val o = call(req) ?: throw BringException("Bring!-Login: leere Antwort")
        val uuid = o["uuid"]?.jsonPrimitive?.contentOrNull
            ?: throw BringException("Bring!-Login fehlgeschlagen")
        val token = o["access_token"]?.jsonPrimitive?.contentOrNull
            ?: throw BringException("Bring!-Login: kein Access-Token erhalten")
        val defaultList = o["bringListUUID"]?.jsonPrimitive?.contentOrNull ?: ""
        return BringSession(uuid, token, defaultList)
    }

    suspend fun getLists(session: BringSession): List<BringShoppingList> {
        val req = Request.Builder()
            .url("$BASE/bringusers/${session.userUuid}/lists")
            .get()
            .bringHeaders(session.accessToken)
            .build()
        val o = call(req) ?: return emptyList()
        val lists = o["lists"] as? JsonArray ?: return emptyList()
        return lists.mapNotNull { l ->
            val lo = l.jsonObject
            val uuid = lo["listUuid"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = lo["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            BringShoppingList(uuid, name)
        }
    }

    /** Fügt Artikel der Bring!-Liste hinzu; [BringItem.spec] erscheint als Notiz unter dem Artikel. */
    suspend fun saveItems(session: BringSession, listUuid: String, items: List<BringItem>) {
        for (chunk in items.chunked(25)) {
            val payload = buildJsonObject {
                put("changes", buildJsonArray {
                    for (item in chunk) {
                        add(buildJsonObject {
                            put("uuid", UUID.randomUUID().toString())
                            put("itemId", item.name)
                            put("spec", item.spec)
                            put("operation", "TO_PURCHASE")
                        })
                    }
                })
                put("sender", "")
            }
            val req = Request.Builder()
                .url("$BASE/v2/bringlists/$listUuid/items")
                .put(payload.toString().toRequestBody("application/json".toMediaType()))
                .bringHeaders(session.accessToken)
                .build()
            call(req)
        }
    }
}
