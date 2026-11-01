package ch.wolffson.tandoor2bring.optimize

import ch.wolffson.tandoor2bring.shop.Candidate
import ch.wolffson.tandoor2bring.shop.Shop
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAiJudgeTest {

    private val server = MockWebServer()

    @After
    fun tearDown() = server.shutdown()

    private fun completion(content: String): String =
        """{"choices":[{"message":{"role":"assistant","content":${Json.encodeToString(String.serializer(), content)}}}]}"""

    private fun item(nr: Int) = SessionItem(
        nr, "Artikel $nr", "",
        mapOf("${nr}M1" to Candidate(Shop.MIGROS, "Produkt $nr", "1 kg", Quantities.parse("1 kg"), 2.0))
    )

    @Test
    fun stripsThinkBlocksAndCodeFences() {
        val text = OpenAiJudge.completionText(
            completion("<think>erst überlegen …</think>\n```json\n{\"artikel\":[]}\n```")
        )
        assertEquals("```json\n{\"artikel\":[]}\n```", text)
    }

    @Test
    fun readsModelList() {
        assertEquals(listOf("qwen3-35b-a3b", "other"), OpenAiJudge.modelIds("""{"data":[{"id":"qwen3-35b-a3b"},{"id":"other"}]}"""))
    }

    @Test
    fun judgesInChunksAndMergesReplies() = runBlocking {
        val prompts = mutableListOf<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
                assertEquals("Bearer geheim", request.getHeader("Authorization"))
                assertEquals("qwen", body["model"]!!.jsonPrimitive.content)
                val user = body["messages"].toString()
                synchronized(prompts) { prompts += user }
                // Antwort: jeder Artikel des Pakets mit seinem Migros-Treffer, Artikel 3 mit Suchbegriff
                val nrs = Regex("""\\"nr\\": (\d+)""").findAll(user).map { it.groupValues[1].toInt() }.toList()
                val artikel = nrs.joinToString(",") { nr ->
                    val extra = if (nr == 3) ""","suchbegriffe":["Besser 3"]""" else ""
                    """{"nr":$nr,"kategorie":"haltbar","passend":[{"id":"${nr}M1","qualitaet":3}]$extra}"""
                }
                return MockResponse().setBody(completion("""{"artikel":[$artikel]}"""))
            }
        }
        server.start()

        val session = OptimizeSession("l", "t", (1..7).map(::item))
        val progress = mutableListOf<Pair<Int, Int>>()
        val judge = OpenAiJudge(server.url("/v1").toString(), "geheim", "qwen", "PROMPT", chunkSize = 3)
        val reply = judge.judge(session) { d, t -> progress += d to t }

        assertEquals(3, server.requestCount) // 7 Artikel in Paketen zu 3
        assertEquals((1..7).toList(), reply.artikel.map { it.nr }.sorted())
        assertEquals(listOf("Besser 3"), reply.artikel.first { it.nr == 3 }.suchbegriffe)
        assertEquals(3 to 3, progress.last())
        assertTrue(prompts.all { it.contains("PROMPT") })
    }

    @Test
    fun retriesOnceOnUnreadableAnswer() = runBlocking {
        server.enqueue(MockResponse().setBody(completion("Ich kann leider kein JSON.")))
        server.enqueue(MockResponse().setBody(completion("""{"artikel":[{"nr":1,"kategorie":"frisch","passend":[]}]}""")))
        server.start()
        val reply = OpenAiJudge(server.url("/v1").toString(), "", "qwen", "P")
            .judge(OptimizeSession("l", "t", listOf(item(1))))
        assertEquals(1, reply.artikel.size)
        assertEquals(2, server.requestCount)
    }
}
