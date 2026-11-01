package ch.wolffson.tandoor2bring.shop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

    /**
     * Netzwerkfehler, 5xx und 429 gelten als vorübergehend und werden mit
     * wachsender Pause wiederholt (z. B. kurzer Netzwechsel unterwegs). Alles
     * andere (403 = gesperrt, 404) ist sofort endgültig.
     */
    private suspend fun execute(builder: Request.Builder, headers: Map<String, String>): Response =
        withContext(Dispatchers.IO) {
            builder.header("User-Agent", USER_AGENT)
            headers.forEach { (k, v) -> builder.header(k, v) }
            val req = builder.build()
            var attempt = 1
            while (true) {
                val error = try {
                    client.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (resp.isSuccessful) return@withContext Response(body, resp.headers)
                        val transient = resp.code in 500..599 || resp.code == 429
                        val e = ShopException("${req.url.host}: HTTP ${resp.code}")
                        if (!transient) throw e
                        e
                    }
                } catch (e: IOException) {
                    ShopException("${req.url.host} nicht erreichbar: ${e.message}")
                }
                if (attempt >= MAX_ATTEMPTS) throw error
                delay(RETRY_DELAY_MS * attempt)
                attempt++
            }
            @Suppress("UNREACHABLE_CODE")
            throw IllegalStateException()
        }

    private const val MAX_ATTEMPTS = 3
    private const val RETRY_DELAY_MS = 1500L
}
