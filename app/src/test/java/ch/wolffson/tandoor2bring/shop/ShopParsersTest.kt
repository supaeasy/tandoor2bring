package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.BaseUnit
import ch.wolffson.tandoor2bring.optimize.Quantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gekürzte echte Antworten der Läden (Stand 01.11.2026) unter src/test/resources/fixtures. */
class ShopParsersTest {

    private fun fixture(name: String): String =
        javaClass.getResource("/fixtures/$name")!!.readText(Charsets.UTF_8)

    @Test
    fun aligroHiddenRegularPrice() {
        val c = AligroSource.parseProduct(fixture("aligro-product.html"), "u", AligroSource.MARKET_BRUETTISELLEN)!!
        assertEquals("Tilda Pure Original Basmati Reis 5 kg", c.title)
        assertEquals(29.60, c.price, 0.001)
        assertFalse(c.isPromo)
        assertEquals(Quantity(5000.0, BaseUnit.G), c.size)
    }

    @Test
    fun aligroPromoPriceForPrivateCustomers() {
        val c = AligroSource.parseProduct(fixture("aligro-product-promo.html"), "u", AligroSource.MARKET_BRUETTISELLEN)!!
        assertEquals(16.40, c.price, 0.001)
        assertEquals(21.80, c.regularPrice!!, 0.001)
        assertTrue(c.isPromo)
        assertTrue(c.title.startsWith("Rinds-Hackfleisch 1 Kg 8 mm"))
        assertEquals(Quantity(1000.0, BaseUnit.G), c.size)
    }

    @Test
    fun aligroSearchListsProductPages() {
        val urls = AligroSource.parseSearch(fixture("aligro-search.html"))
        assertEquals(3, urls.size)
        assertTrue(urls.all { it.startsWith("https://www.aligro.ch/de/produkte/") })
    }

    @Test
    fun migrosRegularAndPromo() {
        assertEquals(2, MigrosSource.parseSearchIds(fixture("migros-search.json")).size)
        val cards = MigrosSource.parseCards(fixture("migros-cards.json"))
        assertEquals(2, cards.size)
        val std = cards[0]
        assertEquals(12.80, std.price, 0.001)
        assertFalse(std.isPromo)
        val promo = cards[1]
        assertEquals(25.45, promo.price, 0.001)
        assertEquals(38.0, promo.regularPrice!!, 0.001)
        assertEquals("2026-11-04", promo.promoUntil)
        assertEquals(Quantity(2000.0, BaseUnit.G), promo.size)
    }

    @Test
    fun aldiPricesInRappen() {
        val hits = AldiSource.parseSearch(fixture("aldi-search.json"))
        assertEquals(2, hits.size)
        assertEquals(2.99, hits[0].price, 0.001)
        assertNull(hits[0].size)
        assertEquals(1.99, hits[1].price, 0.001)
        assertEquals(Quantity(500.0, BaseUnit.G), hits[1].size)
    }

    @Test
    fun lidlPackSizeFromKeyfacts() {
        val hits = LidlSource.parseSearch(fixture("lidl-search.json"))
        assertEquals(2, hits.size)
        assertEquals("370 g", hits[0].sizeText)
        assertEquals(12.99, hits[0].price, 0.001)
        assertEquals(Quantity(180.0, BaseUnit.G), hits[1].size)
    }

    @Test
    fun coopOffersFromAktionis() {
        val hits = CoopSource.parseAktionis(fixture("aktionis-coop.html"))
        assertEquals(3, hits.size)
        val first = hits[0]
        assertEquals("Kürbis Hallloween gross 1 Stück", first.title)
        assertEquals(4.95, first.price, 0.001)
        assertEquals(9.95, first.regularPrice!!, 0.001)
        assertEquals("04.11.2026", first.promoUntil)
        assertTrue(first.url!!.startsWith("https://www.aktionis.ch/deals/"))
    }
}
