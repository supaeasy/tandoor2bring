package ch.wolffson.tandoor2bring.optimize

import ch.wolffson.tandoor2bring.shop.Candidate
import ch.wolffson.tandoor2bring.shop.Shop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JudgeProtocolTest {

    private val session = OptimizeSession(
        listUuid = "list",
        createdAt = "2026-11-01T15:00",
        items = listOf(
            SessionItem(
                1, "Basmati Reis", "1 kg für Biryani",
                mapOf(
                    "1A1" to Candidate(Shop.ALIGRO, "Tilda Basmati Reis 5 kg", "5 kg", Quantities.parse("5 kg"), 29.60),
                    "1M1" to Candidate(Shop.MIGROS, "Anna's Best · Chicken Tikka Masala · mit Basmati Reis", "400g", Quantities.parse("400g"), 7.50)
                )
            ),
            SessionItem(2, "Koriander", "für Biryani", emptyMap())
        )
    )

    @Test
    fun requestLeavesOutDishes() {
        val request = JudgeProtocol.buildRequest(session)
        assertTrue(request.contains("\"1A1\""))
        assertTrue(request.contains("\"menge\": \"1 kg\""))
        assertFalse("Gerichte sollen die Beurteilung nicht beeinflussen", request.contains("Biryani"))
    }

    @Test
    fun parsesReplyWrappedInCodeFence() {
        val text = """
            Hier das Ergebnis:
            ```json
            { "artikel": [
              { "nr": 1, "kategorie": "haltbar", "passend": [ { "id": "1A1", "qualitaet": 4, "notiz": "Markenreis" } ] },
              { "nr": 2, "kategorie": "frisch", "passend": [] }
            ] }
            ```
        """.trimIndent()
        val judged = JudgeProtocol.judge(session, JudgeProtocol.parseReply(text))
        assertEquals(Category.HALTBAR, judged[0].category)
        assertEquals(1, judged[0].matches.size)
        assertEquals(Shop.ALIGRO, judged[0].matches[0].candidate.shop)
        assertEquals(4, judged[0].matches[0].quality)
        assertEquals(listOf("Biryani"), judged[0].spec.dishes)
        assertTrue(judged[1].matches.isEmpty())
    }

    @Test
    fun substitutesOnlyWhenNothingExact() {
        fun reply(vararg m: JudgeProtocol.ReplyMatch) = JudgeProtocol.Reply(listOf(JudgeProtocol.ReplyItem(1, "haltbar", m.toList())))
        val exact = JudgeProtocol.ReplyMatch("1A1", 3)
        val substitute = JudgeProtocol.ReplyMatch("1M1", 3, ersatz = true)
        val both = JudgeProtocol.judge(session, reply(exact, substitute))[0].matches
        assertEquals(listOf(Shop.ALIGRO), both.map { it.candidate.shop })
        val onlySubstitute = JudgeProtocol.judge(session, reply(substitute))[0].matches
        assertEquals(listOf(Shop.MIGROS), onlySubstitute.map { it.candidate.shop })
        // Antworten ohne das Feld (ältere Cowork-Projekte) gelten als genau
        val parsed = JudgeProtocol.parseReply("""{"artikel":[{"nr":1,"passend":[{"id":"1M1"}]}]}""")
        assertEquals(1, JudgeProtocol.judge(session, parsed)[0].matches.size)
    }

    @Test
    fun analysisContainsCandidatesAndVerdict() {
        val reply = JudgeProtocol.Reply(listOf(JudgeProtocol.ReplyItem(1, "haltbar", listOf(JudgeProtocol.ReplyMatch("1A1", 4)))))
        val analysis = JudgeProtocol.buildAnalysis(session, reply)
        assertTrue(analysis.contains("\"anfrage\""))
        assertTrue(analysis.contains("Chicken Tikka Masala"))
        assertTrue(analysis.contains("\"antwort\""))
        assertTrue(analysis.contains("\"qualitaet\": 4"))
    }

    @Test
    fun sessionSurvivesRoundTrip() {
        assertEquals(session, OptimizeSession.decode(session.encode()))
        val withFailures = session.copy(items = session.items.map { it.copy(failedShops = listOf(Shop.ALIGRO, Shop.COOP)) })
        assertEquals(withFailures, OptimizeSession.decode(withFailures.encode()))
    }

    @Test
    fun requestFlagsUnreachableShops() {
        val s = session.copy(items = listOf(session.items[0], session.items[1].copy(failedShops = listOf(Shop.MIGROS, Shop.ALDI))))
        val request = JudgeProtocol.buildRequest(s)
        assertTrue(request.contains("\"nicht_erreichbar\""))
        assertTrue(request.contains("\"Migros\""))
        assertEquals("nur beim betroffenen Artikel", 1, Regex("nicht_erreichbar").findAll(request).count())
    }
}
