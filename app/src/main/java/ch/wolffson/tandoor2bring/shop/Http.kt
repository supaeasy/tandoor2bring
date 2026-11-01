package ch.wolffson.tandoor2bring.shop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Gemeinsamer HTTP-Zugang der Shop-Adapter. Die App gibt sich mit eigenem
 * User-Agent zu erkennen und ruft nur öffentlich erreichbare Seiten/Schnittstellen
 * auf - wer automatisierte Zugriffe sperrt (z. B. coop.ch), wird nicht angefragt.
 */
internal object Http {
    const val USER_AGENT = "tandoor2bring/1.4 (Android; personal)"

    val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    class Response(val body: String, val headers: Headers)

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): Response =
        execute(Request.Builder().url(url).get(), headers)

    suspend fun postJson(url: String, body: String, headers: Map<String, String> = emptyMap()): Response =
        execute(Request.Builder().url(url).post(body.toRequestBody("application/json".toMediaType())), headers)

    private suspend fun execute(builder: Request.Builder, headers: Map<String, String>): Response =
        withContext(Dispatchers.IO) {
            builder.header("User-Agent", USER_AGENT)
            headers.forEach { (k, v) -> builder.header(k, v) }
            val req = builder.build()
            try {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw ShopException("${req.url.host}: HTTP ${resp.code}")
                    }
                    Response(body, resp.headers)
                }
            } catch (e: IOException) {
                throw ShopException("${req.url.host} nicht erreichbar: ${e.message}")
            }
        }
}
