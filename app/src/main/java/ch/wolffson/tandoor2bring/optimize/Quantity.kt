package ch.wolffson.tandoor2bring.optimize

import kotlinx.serialization.Serializable
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class BaseUnit { G, ML, PIECE }

/** Eine Menge in Basiseinheit (Gramm, Milliliter oder Stück). */
@Serializable
data class Quantity(val amount: Double, val unit: BaseUnit) {

    operator fun times(n: Int) = copy(amount = amount * n)

    fun format(): String {
        val f = DecimalFormat("0.##", DecimalFormatSymbols(Locale.ROOT))
        return when (unit) {
            BaseUnit.G -> if (amount >= 1000) "${f.format(amount / 1000)} kg" else "${f.format(amount)} g"
            BaseUnit.ML -> if (amount >= 1000) "${f.format(amount / 1000)} l" else "${f.format(amount)} ml"
            BaseUnit.PIECE -> "${f.format(amount)} Stk"
        }
    }
}

object Quantities {

    /** Faktor auf die Basiseinheit pro Einheitenwort (klein geschrieben, ohne Punkt). */
    private val UNITS = mapOf(
        "kg" to (1000.0 to BaseUnit.G),
        "g" to (1.0 to BaseUnit.G),
        "gr" to (1.0 to BaseUnit.G),
        "gramm" to (1.0 to BaseUnit.G),
        "l" to (1000.0 to BaseUnit.ML),
        "lt" to (1000.0 to BaseUnit.ML),
        "liter" to (1000.0 to BaseUnit.ML),
        "dl" to (100.0 to BaseUnit.ML),
        "cl" to (10.0 to BaseUnit.ML),
        "ml" to (1.0 to BaseUnit.ML),
        "stk" to (1.0 to BaseUnit.PIECE),
        "st" to (1.0 to BaseUnit.PIECE),
        "stück" to (1.0 to BaseUnit.PIECE),
        "stueck" to (1.0 to BaseUnit.PIECE),
        "pce" to (1.0 to BaseUnit.PIECE),
        "pcs" to (1.0 to BaseUnit.PIECE)
    )

    // Optionaler Multiplikator ("4 x 125g", "3x500 g"), Zahl, Einheit. Die Einheit darf
    // nicht von weiteren Buchstaben gefolgt sein, sonst würde "10 Min" oder "8 mm" passen.
    private val PATTERN = Regex(
        """(?:(\d+)\s*[x×]\s*)?(\d+(?:[.,]\d+)?)\s*(kg|gramm|gr|g|liter|lt|ml|cl|dl|l|stück|stueck|stk|st|pce|pcs)\.?(?![\p{L}])""",
        RegexOption.IGNORE_CASE
    )

    fun unitOf(word: String): Pair<Double, BaseUnit>? =
        UNITS[word.trim().trimEnd('.').lowercase(Locale.ROOT)]

    fun number(text: String): Double? = text.replace(',', '.').toDoubleOrNull()

    /**
     * Findet die Packungsgrösse in einem Freitext wie "Tilda Basmati Reis 5 kg" oder
     * "Pro 180 g/ 195 g". Gewichts- und Volumenangaben haben Vorrang vor Stückzahlen
     * ("2 Stück 3x 280g" ergibt 840 g).
     */
    fun parse(text: String?): Quantity? {
        if (text.isNullOrBlank()) return null
        val found = PATTERN.findAll(text).mapNotNull { m ->
            val multiplier = m.groupValues[1].toIntOrNull() ?: 1
            val value = number(m.groupValues[2]) ?: return@mapNotNull null
            val (factor, unit) = unitOf(m.groupValues[3]) ?: return@mapNotNull null
            Quantity(value * factor * multiplier, unit)
        }.toList()
        return found.firstOrNull { it.unit != BaseUnit.PIECE } ?: found.firstOrNull()
    }
}
