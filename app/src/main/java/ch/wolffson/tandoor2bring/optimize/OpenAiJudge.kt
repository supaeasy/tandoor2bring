package ch.wolffson.tandoor2bring.optimize

import ch.wolffson.tandoor2bring.shop.arr
import ch.wolffson.tandoor2bring.shop.obj
import ch.wolffson.tandoor2bring.shop.str
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class JudgeException(message: String) : Exception(message)

/**
 * Lässt die Treffer von einem Modell hinter einer OpenAI-kompatiblen Schnittstelle
 * beurteilen (vLLM, Ollama, LM Studio …), z. B. Qwen 35B A3B auf dem eigenen Server.
 * Gleicher Prompt und gleiches Format wie die manuelle Übergabe an Claude Cowork.
 *
 * Die Liste wird in Paketen zu [chunkSize] Artikeln geschickt: Kleine Anfragen
 * beurteilt ein lokales Modell zuverlässiger, und ein Fehler betrifft nur ein Paket.
 */
class OpenAiJudge(
    baseUrl: String,
    private val apiKey: String,
    private val model: String,
    private val systemPrompt: String,
    private val chunkSize: Int = 5,
    private val parallel: Int = 2
) {
    private val base = baseUrl.trim().trimEnd('/')

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES) // grosse Modelle brauchen für ein Paket gut eine Minute
        .build()

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** Text der Antwort; Denk-Blöcke (`<think>…</think>`) mancher Qwen-Varianten werden entfernt. */
        fun completionText(body: String): String {
            val choice = json.parseToJsonElement(body).arr("choices")?.firstOrNull()
                ?: throw JudgeException("Antwort ohne choices")
            val content = choice.obj("message").str("content") ?: throw JudgeException("Antwort ohne Inhalt")
            return content.replace(Regex("""(?s)<think>.*?</think>"""), "").trim()
        }

        fun modelIds(body: String): List<String> =
            json.parseToJsonElement(body).arr("data")?.mapNotNull { it.str("id") }.orEmpty()
    }

    private fun request(path: String): Request.Builder =
        Request.Builder().url("$base$path").apply {
            if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey")
        }

    private suspend fun call(req: Request): String = withContext(Dispatchers.IO) {
        var attempt = 1
        while (true) {
            val error = try {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) return@withContext body
                    val e = JudgeException("LLM-Server: HTTP ${resp.code} ${body.take(200)}")
                    if (resp.code !in 500..599 && resp.code != 429) throw e
                    e
                }
            } catch (e: IOException) {
                if (e.message?.contains("CLEARTEXT", ignoreCase = true) == true) {
                    throw JudgeException("Android blockiert unverschlüsseltes http:// – den Server über https:// ansprechen.")
                }
                JudgeException("LLM-Server nicht erreichbar: ${e.message}")
            }
            if (attempt >= 2) throw error
            delay(3000)
            attempt++
        }
        @Suppress("UNREACHABLE_CODE")
        throw IllegalStateException()
    }

    /** Modelle, die der Server anbietet (`GET /models`) - dient auch als Verbindungstest. */
    suspend fun listModels(): List<String> = modelIds(call(request("/models").get().build()))

    private suspend fun judgeChunk(chunk: OptimizeSession): JudgeProtocol.Reply {
        val body = buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            put("max_tokens", 4096)
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", systemPrompt) }
                addJsonObject { put("role", "user"); put("content", JudgeProtocol.buildRequest(chunk)) }
            }
            // Qwen3-Modelle denken sonst erst lange nach; vLLM/SGLang lesen diesen
            // Schalter, andere Server ignorieren ihn
            putJsonObject("chat_template_kwargs") { put("enable_thinking", false) }
        }
        val req = request("/chat/completions")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        // Unbrauchbares JSON kommt bei kleinen Modellen gelegentlich vor - einmal neu fragen
        var lastError: Exception? = null
        repeat(2) {
            try {
                return JudgeProtocol.parseReply(completionText(call(req)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: JudgeException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw JudgeException("Antwort des Modells nicht lesbar: ${lastError?.message}")
    }

    /**
     * Beurteilt alle Artikel der Sitzung. [onProgress] meldet fertige und gesamte Pakete.
     */
    suspend fun judge(session: OptimizeSession, onProgress: (Int, Int) -> Unit = { _, _ -> }): JudgeProtocol.Reply {
        val chunks = session.items.chunked(chunkSize).map { session.copy(items = it) }
        val gate = Semaphore(parallel)
        var done = 0
        onProgress(0, chunks.size)
        val replies = coroutineScope {
            chunks.map { chunk ->
                async {
                    gate.withPermit { judgeChunk(chunk) }.also { onProgress(++done, chunks.size) }
                }
            }.awaitAll()
        }
        return JudgeProtocol.Reply(replies.flatMap { it.artikel })
    }
}
