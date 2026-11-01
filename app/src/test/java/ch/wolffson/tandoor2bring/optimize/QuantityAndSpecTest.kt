package ch.wolffson.tandoor2bring.optimize

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuantityAndSpecTest {

    private fun q(amount: Double, unit: BaseUnit) = Quantity(amount, unit)

    @Test
    fun parsesPackSizes() {
        assertEquals(q(2000.0, BaseUnit.G), Quantities.parse("4 x 500g"))
        assertEquals(q(1000.0, BaseUnit.G), Quantities.parse("1kg"))
        assertEquals(q(750.0, BaseUnit.ML), Quantities.parse("75 cl"))
        assertEquals(q(1500.0, BaseUnit.ML), Quantities.parse("1.5 l"))
        assertEquals(q(1500.0, BaseUnit.G), Quantities.parse("Rinds-Hackfleisch 3x500 g"))
        assertEquals(q(1000.0, BaseUnit.G), Quantities.parse("Rinds-Hackfleisch 1 Kg 8 mm"))
        assertEquals(q(500.0, BaseUnit.G), Quantities.parse("Ben's Original Basmati Reis 10 Min 500 g"))
        assertEquals(q(1500.0, BaseUnit.G), Quantities.parse("ca. 1.5 kg"))
    }

    @Test
    fun prefersWeightOverPieces() {
        assertEquals(q(840.0, BaseUnit.G), Quantities.parse("St. Galler Kalbsbratwurst 2 Stück 3x 280g"))
        assertEquals(q(6.0, BaseUnit.PIECE), Quantities.parse("Eier 6 Stk"))
        assertNull(Quantities.parse("Chicken Nuggets im Teig"))
    }

    @Test
    fun formatsQuantities() {
        assertEquals("1.5 kg", q(1500.0, BaseUnit.G).format())
        assertEquals("250 g", q(250.0, BaseUnit.G).format())
        assertEquals("1 l", q(1000.0, BaseUnit.ML).format())
    }

    @Test
    fun parsesTandoorSpec() {
        val p = SpecParser.parse("500 g für Spaghetti Bolognese")
        assertEquals("500 g", p.quantityText)
        assertEquals(q(500.0, BaseUnit.G), p.need)
        assertEquals(listOf("Spaghetti Bolognese"), p.dishes)
    }

    @Test
    fun sumsSeveralDishes() {
        val p = SpecParser.parse("500 g für Bolognese, 0.2 kg für Lasagne, Pasta & Co")
        assertEquals(q(700.0, BaseUnit.G), p.need)
        assertEquals(listOf("Bolognese", "Lasagne, Pasta & Co"), p.dishes)
    }

    @Test
    fun handlesPiecesAndUnknownUnits() {
        assertEquals(q(2.0, BaseUnit.PIECE), SpecParser.parse("2 für Salat").need)
        val spoon = SpecParser.parse("2 EL für Salat")
        assertNull(spoon.need)
        assertEquals("2 EL", spoon.quantityText)
        val dishOnly = SpecParser.parse("für Curry")
        assertNull(dishOnly.quantityText)
        assertEquals(listOf("Curry"), dishOnly.dishes)
    }

    @Test
    fun stripsEarlierOptimizerNote() {
        val note = "① Aligro: Rinds-Hackfleisch 1 Kg 8 mm, 1 kg, 16.40 | 500 g für Bolognese"
        assertEquals("500 g für Bolognese", SpecParser.original(note))
        assertEquals(q(500.0, BaseUnit.G), SpecParser.parse(note).need)
        assertEquals("", SpecParser.original("② Migros: Basmati, 1kg, 3.00"))
        assertEquals("500 g", SpecParser.original("500 g"))
    }
}
