package ch.wolffson.tandoor2bring.optimize

import ch.wolffson.tandoor2bring.shop.Shop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TermCatalogTest {

    private val catalog = TermCatalog.parse(
        """
        { "version": "2026-11-03",
          "foods": {
            "Geriebener Sbrinz": { "MIGROS": ["Reibkäse Sbrinz"], "OTTOS": [], "UNBEKANNT": ["x"] }
          } }
        """.trimIndent()
    )

    @Test
    fun termsPerShopCaseInsensitive() {
        assertEquals(listOf("Reibkäse Sbrinz"), catalog.termsFor("geriebener sbrinz ", Shop.MIGROS))
        assertTrue("führt der Laden nicht", catalog.termsFor("Geriebener Sbrinz", Shop.OTTOS)!!.isEmpty())
        assertNull("unbekannt: normal suchen", catalog.termsFor("Geriebener Sbrinz", Shop.ALDI))
        assertNull(catalog.termsFor("Butter", Shop.MIGROS))
        assertEquals(1, catalog.size)
    }

    @Test
    fun brokenFileIsEmpty() {
        assertEquals(0, TermCatalog.parse("[]").size)
    }
}
