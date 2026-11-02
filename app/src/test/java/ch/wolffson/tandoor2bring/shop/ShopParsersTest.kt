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
    fun lidlPackSizeFromKeyfactsAndNoFutureOffers() {
        // "Käseteller" gilt erst ab 12.11. (IN_STORE_FROM_DATE_FUTURE) und fällt weg
        val hits = LidlSource.parseSearch(fixture("lidl-search.json"))
        assertEquals(1, hits.size)
        assertEquals("MILBONA Gourmet-Weichkäse", hits[0].title)
        assertEquals("180 g/ 195 g", hits[0].sizeText)
        assertEquals(2.99, hits[0].price, 0.001)
        assertEquals(Quantity(180.0, BaseUnit.G), hits[0].size)
    }

    private fun lidlItem(title: String) =
        """{"gridbox":{"data":{"fullTitle":"$title","category":"Food","price":{"price":1.39,"oldPrice":1.69},
           "keyfacts":{"description":"<ul><li>Pro 200 g</li></ul>"},
           "stockAvailability":{"badgeInfo":{"badges":[{"type":"IN_STORE_PAST_DATE_RANGE"}]}}}}}"""

    @Test
    fun lidlSkipsRegionalOffersOutsideGermanSwitzerland() {
        val body = """{"items":[${lidlItem("KANIA Senf französischer Art (Aktion nur in der Westschweiz gültig)")},
            ${lidlItem("KANIA Senf mittelscharf (Aktion nur in der Deutschschweiz gültig)")}]}"""
        val hits = LidlSource.parseSearch(body, "Senf")
        assertEquals(1, hits.size)
        assertEquals("KANIA Senf mittelscharf", hits[0].title)
        assertTrue(hits[0].isPromo)
    }

    @Test
    fun offerFeedsAreFilteredByQuery() {
        assertEquals(1, CoopSource.parseAktionis(fixture("aktionis-coop.html"), "Kürbis").size)
        assertTrue(CoopSource.parseAktionis(fixture("aktionis-coop.html"), "Senf").isEmpty())
        assertTrue(QueryMatch.matches("Zwiebeln rot, Netz", "gelbe Zwiebel"))
        assertFalse(QueryMatch.matches("Maggi Airfryer Fajita", "Knoblauch"))
        assertTrue("Zu kurze Begriffe filtern nicht", QueryMatch.matches("Kinder Überraschung", "Ei"))
    }

    @Test
    fun lidlSortimentSitemapAndRanking() {
        val entries = LidlSortiment.parseSitemap(fixture("lidl-sitemap.xml"))
        assertEquals("Nur Produktseiten, keine Kategorien", 7, entries.size)
        assertTrue(entries.any { it.name == "HiPP Bio Spaghetti Bolognese" })

        val onions = LidlSortiment.rank(entries, "Zwiebeln", 3).map { it.name }
        // Ganzes Wort am Wortanfang vor Treffern mitten im Wort, "Zwieback" passt nicht ("zwiebe")
        assertEquals(listOf("Schweizer Zwiebeln gelb", "Lauchzwiebeln", "Chirat Silberzwiebeln"), onions)
        assertEquals(listOf("Spaghetti", "Barilla Spaghetti No. 5"), LidlSortiment.rank(entries, "Spaghetti", 2).map { it.name })
        assertTrue(LidlSortiment.rank(entries, "Basmati Reis", 5).isEmpty())
    }

    @Test
    fun lidlSortimentProductPage() {
        val c = LidlSortiment.parseProduct(fixture("lidl-sortiment-product.html"), "u")!!
        assertEquals("Spaghetti", c.title)
        assertEquals(0.89, c.price, 0.001)
        assertEquals("500g", c.sizeText)
        assertEquals(Quantity(500.0, BaseUnit.G), c.size)
        assertFalse(c.isPromo)
    }

    @Test
    fun dennerWeightPricesPromosAndDuplicates() {
        // 01.11.2026; die Fixture enthält eine Aktion ab 2030 und einen doppelten Artikel
        val hits = DennerSource.parseSearch(fixture("denner-search.json"), nowSeconds = 1793500000)
        assertEquals(
            listOf("IP-SUISSE Zwiebeln", "IP-SUISSE Zwiebeln", "Coca-Cola Classic", "Boucherie Rolli Rahmblutwurst", "EnerBiO Dinkel-Spaghetti"),
            hits.map { it.title }
        )
        val (perKg, bag, cola, sausage) = hits
        assertEquals(1.70, perKg.price, 0.001)
        assertTrue(perKg.looseWeight)
        assertEquals(Quantity(1000.0, BaseUnit.G), perKg.size)
        assertEquals("https://www.denner.ch/de/aktionen/ip-suisse-zwiebeln~p1006140", perKg.url)
        assertFalse(bag.looseWeight)
        assertEquals(Quantity(500.0, BaseUnit.G), bag.size)
        assertEquals(14.35, cola.regularPrice!!, 0.001)
        assertTrue(cola.isPromo)
        assertEquals("2026-11-03", cola.promoUntil)
        assertEquals(Quantity(9000.0, BaseUnit.ML), cola.size)
        assertTrue(sausage.looseWeight)
        assertEquals(Quantity(100.0, BaseUnit.G), sausage.size)
    }

    @Test
    fun ottosFoodOnlyWithoutHighlighting() {
        val hits = OttosSource.parseSearch(fixture("ottos-search.json"))
        assertEquals("Barilla Spaghetti 5 kg", hits[0].title)
        assertEquals(10.95, hits[0].price, 0.001)
        assertEquals(Quantity(5000.0, BaseUnit.G), hits[0].size)
        assertEquals("Barilla Spaghetti Nr.5 6 x 500 g", hits[1].title)
        assertEquals(Quantity(3000.0, BaseUnit.G), hits[1].size)
        assertTrue(hits.all { it.url!!.startsWith("https://www.ottos.ch/") })
    }

    @Test
    fun volgPricesInRappenAndSales() {
        val hits = VolgSource.parseSearch(fixture("volg-search.json"))
        assertEquals("Agri Natura Zwiebeln 500g", hits[0].title)
        assertEquals(1.05, hits[0].price, 0.001)
        assertEquals(Quantity(500.0, BaseUnit.G), hits[0].size)
        assertFalse(hits[0].isPromo)
        val sale = hits.last()
        assertEquals(0.95, sale.price, 0.001)
        assertEquals(1.05, sale.regularPrice ?: 0.0, 0.001)
        assertTrue(sale.isPromo)
    }

    @Test
    fun queryVariantsPutNounFirstThenDropAdjectives() {
        assertEquals(listOf("geriebener Sbrinz", "Sbrinz gerieben", "Sbrinz"), QueryMatch.variants("geriebener Sbrinz"))
        assertEquals(listOf("gelbe Zwiebeln", "Zwiebeln gelb", "Zwiebeln", "Zwiebel"), QueryMatch.variants("gelbe Zwiebeln"))
        assertEquals(listOf("Rote Linsen", "Linsen rot", "Linsen", "Linse"), QueryMatch.variants("Rote Linsen"))
        assertEquals(listOf("Tomate", "Tomaten"), QueryMatch.variants("Tomate"))
        assertEquals(listOf("Basmati Reis"), QueryMatch.variants("Basmati Reis"))
        assertEquals("gerieben", QueryMatch.baseForm("gerieben"))
        assertEquals("gehackt", QueryMatch.baseForm("gehackten"))
    }

    @Test
    fun containsAllNeedsTheForm() {
        assertTrue(QueryMatch.containsAll("M-Classic Sbrinz AOP gerieben 120g", "geriebener Sbrinz"))
        assertFalse(QueryMatch.containsAll("Sbrinz AOP am Stück", "geriebener Sbrinz"))
        assertTrue(QueryMatch.containsAll("Zwiebeln gelb 1 kg", "Gelbe Zwiebeln"))
        assertFalse(QueryMatch.containsAll("Zespri Kiwi gelb", "gelbe Zwiebeln"))
    }

    @Test
    fun simplifiedQueryDropsAdjectives() {
        assertEquals("Zwiebeln", QueryMatch.simplified("gelbe Zwiebeln"))
        assertEquals("Zwiebeln", QueryMatch.simplified("Gelbe Zwiebeln"))
        assertEquals("Tomaten", QueryMatch.simplified("Tomaten gehackt"))
        assertEquals("Linsen", QueryMatch.simplified("Rote Linsen"))
        assertNull("Nichts wegzulassen", QueryMatch.simplified("Basmati Reis"))
        assertNull(QueryMatch.simplified("Kokosmilch"))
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
