package ch.wolffson.tandoor2bring.optimize

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SearchTermsTest {

    private val session = OptimizeSession(
        "list", "2026-11-01T15:00",
        listOf(
            SessionItem(1, "Gemischtes Hack", "500 g", emptyMap()),
            SessionItem(2, "Senf", "1 Teelöffel", emptyMap())
        )
    )

    private val reply = JudgeProtocol.parseReply(
        """{ "artikel": [
            { "nr": 1, "kategorie": "fleisch", "passend": [], "suchbegriffe": ["Hackfleisch gemischt", " ", "Hackfleisch gemischt"] },
            { "nr": 2, "kategorie": "haltbar", "passend": [] } ] }"""
    )

    @Test
    fun learnsAndPersistsSuggestions() {
        val file = File.createTempFile("terms", ".json").apply { delete() }
        try {
            val terms = SearchTerms(file)
            assertEquals(listOf("Senf"), terms.queriesFor("Senf"))
            assertEquals(listOf(1), terms.learn(session, reply))
            assertTrue(terms.learn(session, reply).isEmpty()) // nichts Neues beim zweiten Mal

            val reloaded = SearchTerms(file)
            assertEquals(listOf("Hackfleisch gemischt"), reloaded.queriesFor("gemischtes hack "))
            assertEquals(1, reloaded.size)

            reloaded.clear()
            assertFalse(file.exists())
            assertEquals(listOf("Gemischtes Hack"), reloaded.queriesFor("Gemischtes Hack"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun requestShowsLearnedQueriesOnly() {
        val s = session.copy(
            items = listOf(
                SessionItem(1, "Gemischtes Hack", "500 g", emptyMap(), listOf("Hackfleisch gemischt")),
                SessionItem(2, "Senf", "", emptyMap(), listOf("Senf"))
            )
        )
        val request = JudgeProtocol.buildRequest(s)
        assertTrue(request.contains("Hackfleisch gemischt"))
        assertEquals("Suche nur angeben, wenn sie vom Namen abweicht", 1, Regex("\"suche\"").findAll(request).count())
    }
}
