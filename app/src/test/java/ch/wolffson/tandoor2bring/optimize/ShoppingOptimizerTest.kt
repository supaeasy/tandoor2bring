package ch.wolffson.tandoor2bring.optimize

import ch.wolffson.tandoor2bring.shop.Candidate
import ch.wolffson.tandoor2bring.shop.Shop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShoppingOptimizerTest {

    private val optimizer = ShoppingOptimizer(OptimizerConfig())

    /** Alle Läden 5 Min. von zu Hause und voneinander entfernt, Aligro 15 Min. */
    private val travel = TravelTimes { from, to ->
        when {
            from == to -> 0.0
            from == Shop.ALIGRO || to == Shop.ALIGRO -> 15.0
            else -> 5.0
        }
    }

    private fun candidate(shop: Shop, title: String, size: String, price: Double) =
        Candidate(shop, title, size, Quantities.parse(size), price)

    private fun item(name: String, spec: String, category: Category, vararg matches: Candidate, quality: Int = 3) =
        JudgedItem(name, SpecParser.parse(spec), category, matches.map { Match(it, quality) })

    @Test
    fun meatGoesToAligroDespiteSlightlyHigherPrice() {
        val meat = item(
            "Hackfleisch", "1 kg für Bolognese", Category.FLEISCH,
            candidate(Shop.ALIGRO, "Rinds-Hackfleisch", "1 kg", 16.40),
            candidate(Shop.MIGROS, "Rindshackfleisch", "500 g", 7.80)
        )
        val p = optimizer.purchase(meat, meat.matches[0])!!
        val m = optimizer.purchase(meat, meat.matches[1])!!
        assertTrue("Aligro-Bonus macht Fleisch dort attraktiver", p.score < m.score)
        assertEquals(2, m.packs)
    }

    @Test
    fun durableBulkPackWinsOnLowerKiloPrice() {
        val rice = item(
            "Basmati Reis", "1 kg für Curry", Category.HALTBAR,
            candidate(Shop.ALIGRO, "Tilda Basmati Reis", "5 kg", 29.60),
            candidate(Shop.MIGROS, "Tilda Basmati Reis", "1 kg", 7.50)
        )
        val bulk = optimizer.purchase(rice, rice.matches[0])!!
        val small = optimizer.purchase(rice, rice.matches[1])!!
        assertTrue("5 kg zu 5.92/kg schlägt 1 kg zu 7.50/kg", bulk.score < small.score)
        assertEquals(29.60, bulk.payNow, 0.001)
    }

    @Test
    fun freshItemTakesMatchingPackSize() {
        val cream = item(
            "Rahm", "2.5 dl für Sauce", Category.FRISCH,
            candidate(Shop.ALIGRO, "Vollrahm", "1 l", 6.90),
            candidate(Shop.MIGROS, "Vollrahm", "2.5 dl", 2.60)
        )
        val big = optimizer.purchase(cream, cream.matches[0])!!
        val fit = optimizer.purchase(cream, cream.matches[1])!!
        assertTrue("Reste von Frischware zählen voll", fit.score < big.score)
    }

    @Test
    fun smallSavingDoesNotJustifyExtraStop() {
        val items = listOf(
            item(
                "Milch", "1 l", Category.FRISCH,
                candidate(Shop.MIGROS, "Vollmilch", "1 l", 1.75),
                candidate(Shop.LIDL, "Vollmilch", "1 l", 1.25)
            ),
            item(
                "Brot", "1 Stk", Category.FRISCH,
                candidate(Shop.MIGROS, "Ruchbrot", "500 g", 2.90)
            )
        )
        val plan = optimizer.optimize(items, travel)
        assertEquals(listOf(Shop.MIGROS), plan.stops)
        assertFalse(plan.assignments.any { it.purchase?.candidate?.shop == Shop.LIDL })

        // Die App zeigt, wo es günstiger wäre und was die Varianten kosten würden
        assertEquals(Shop.LIDL, plan.assignments[0].cheaperElsewhere?.candidate?.shop)
        assertEquals(1.25, plan.assignments[0].cheaperElsewhere!!.payNow, 0.001)
        assertEquals(null, plan.assignments[1].cheaperElsewhere)
        assertEquals(plan.stops, plan.variants.first().stops)
        val lidlAndMigros = plan.variants.first { it.stops.toSet() == setOf(Shop.LIDL, Shop.MIGROS) }
        assertEquals(1.25 + 2.90, lidlAndMigros.payNow, 0.001)
        assertTrue(plan.variants.zipWithNext().all { (a, b) -> a.cost <= b.cost })

        // Vergleich pro Laden über dieselben Artikel, Läden ohne Treffer separat
        assertEquals(listOf(Shop.LIDL, Shop.MIGROS), plan.singleShops.map { it.shop })
        val lidl = plan.singleShops[0]
        assertEquals(1, lidl.items)
        assertEquals(1.25, lidl.payHere, 0.001)
        assertEquals(1.75, lidl.payInPlan, 0.001)
        assertEquals(0.50, lidl.saving, 0.001)
        assertEquals(0.0, plan.singleShops[1].saving, 0.001)
        assertEquals(2, plan.singleShops[1].items)
        assertEquals(2, plan.findable)
        assertEquals(listOf(Shop.ALIGRO, Shop.ALDI, Shop.DENNER, Shop.OTTOS, Shop.VOLG, Shop.COOP), plan.shopsWithoutHits)
    }

    @Test
    fun bigSavingAddsStopAndRouteIsShortest() {
        val items = listOf(
            item(
                "Hackfleisch", "3 kg", Category.FLEISCH,
                candidate(Shop.ALIGRO, "Rinds-Hackfleisch", "1 kg", 16.40),
                candidate(Shop.MIGROS, "Rindshackfleisch", "300 g", 6.65)
            ),
            item(
                "Brot", "1 Stk", Category.FRISCH,
                candidate(Shop.MIGROS, "Ruchbrot", "500 g", 2.90)
            )
        )
        val plan = optimizer.optimize(items, travel)
        assertEquals(setOf(Shop.ALIGRO, Shop.MIGROS), plan.stops.toSet())
        assertEquals(Shop.ALIGRO, plan.assignments[0].purchase!!.candidate.shop)
        assertEquals(49.20 + 2.90, plan.payNow, 0.001)
    }

    @Test
    fun tinyNeedStillGetsSmallestPack() {
        val spice = item(
            "Kreuzkümmel", "5 g", Category.HALTBAR,
            candidate(Shop.MIGROS, "Kreuzkümmel gemahlen", "40 g", 2.40)
        )
        val plan = optimizer.optimize(listOf(spice), travel)
        assertEquals(Shop.MIGROS, plan.assignments[0].purchase?.candidate?.shop)
    }

    @Test
    fun looseWeightBuysExactAmount() {
        val c = Candidate(Shop.MIGROS, "Hackfleisch", "100 g", Quantities.parse("100 g"), 1.50, looseWeight = true)
        val meat = item("Hackfleisch", "400 g", Category.FLEISCH, c)
        val p = optimizer.purchase(meat, meat.matches[0])!!
        assertEquals(6.00, p.payNow, 0.001)
        assertEquals(0, p.packs)
    }

    @Test
    fun noteKeepsOriginalSpec() {
        val c = candidate(Shop.ALIGRO, "Rinds-Hackfleisch 1 Kg 8 mm", "1 kg", 16.40)
        val meat = item("Hackfleisch", "500 g für Bolognese", Category.FLEISCH, c)
        val note = BringNote.format(1, optimizer.purchase(meat, meat.matches[0])!!, meat.spec.original)
        assertEquals("① Aligro: Rinds-Hackfleisch 1 Kg 8 mm, 1 kg, 16.40 | 500 g für Bolognese", note)
        assertEquals("500 g für Bolognese", SpecParser.original(note))
    }
}
