package ch.wolffson.tandoor2bring

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BringClientTest {

    private fun parse(json: String) = BringClient.parseItems(Json.parseToJsonElement(json).jsonObject)

    @Test
    fun readsCurrentNestedFormat() {
        val items = parse(
            """{"uuid":"l","status":"SHARED","items":{
                "purchase":[{"uuid":"a","itemId":"Hackfleisch","specification":"500 g für Bolognese","attributes":[]},
                            {"uuid":"b","itemId":"Milch","specification":"","attributes":[]}],
                "recently":[{"uuid":"c","itemId":"Brot","specification":"","attributes":[]}]}}"""
        )
        assertEquals(listOf(BringItem("Hackfleisch", "500 g für Bolognese"), BringItem("Milch", "")), items)
    }

    @Test
    fun readsOlderFlatFormat() {
        val items = parse("""{"uuid":"l","purchase":[{"name":"Reis","specification":"1 kg"}],"recently":[]}""")
        assertEquals(listOf(BringItem("Reis", "1 kg")), items)
    }

    @Test
    fun emptyListIsEmpty() {
        assertTrue(parse("""{"uuid":"l","items":{"purchase":[],"recently":[]}}""").isEmpty())
    }
}
