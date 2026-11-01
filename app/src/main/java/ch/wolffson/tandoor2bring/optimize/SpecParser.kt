package ch.wolffson.tandoor2bring.optimize

/** Eine Bring!-Notiz, zerlegt in Menge und Gerichte. */
data class ParsedSpec(
    /** Ursprüngliche Notiz ohne einen früheren Optimierer-Präfix. */
    val original: String,
    /** Mengenangabe(n) so, wie sie in der Notiz stehen, z. B. "500 g" oder "2 EL". */
    val quantityText: String?,
    /** Benötigte Menge in Basiseinheit; null, wenn unbekannt oder nicht umrechenbar (EL, Bund …). */
    val need: Quantity?,
    val dishes: List<String>
)

/**
 * Liest Notizen im Format von tandoor2bring ("500 g für Bolognese"), auch mehrere
 * durch Komma/Semikolon getrennt ("500 g für Bolognese, 200 g für Lasagne").
 * Der Optimierer schreibt seine Empfehlung vor die ursprüngliche Notiz
 * ("① Aligro: … | 500 g für Bolognese"); dieser Präfix wird hier wieder entfernt.
 */
object SpecParser {

    const val SEPARATOR = " | "
    private val PREFIX = Regex("^[①-⑳] ")
    // Nur vor einer neuen Menge oder einem neuen "für" trennen - Gerichtnamen dürfen Kommas enthalten
    private val SEGMENTS = Regex("""\s*;\s*|,\s+(?=\d|für\s)""")
    private val AMOUNT = Regex("""^(\d+(?:[.,]\d+)?)\s*(.*)$""")

    fun original(spec: String): String = when {
        spec.contains(SEPARATOR) -> spec.substringAfter(SEPARATOR)
        PREFIX.containsMatchIn(spec) -> ""
        else -> spec
    }.trim()

    fun parse(spec: String): ParsedSpec {
        val original = original(spec)
        val quantities = mutableListOf<String>()
        val dishes = mutableListOf<String>()
        val needs = mutableListOf<Quantity?>()

        for (segment in original.split(SEGMENTS).map { it.trim() }.filter { it.isNotEmpty() }) {
            val forIdx = Regex("""(^|\s)für\s+""").find(segment)
            val qtyPart = (if (forIdx != null) segment.substring(0, forIdx.range.first) else segment).trim()
            forIdx?.let { dishes += segment.substring(it.range.last + 1).trim() }
            if (qtyPart.isEmpty()) continue
            quantities += qtyPart
            needs += parseAmount(qtyPart)
        }

        // Mengen nur zusammenzählen, wenn alle umrechenbar sind und dieselbe Basiseinheit haben
        val need = needs.takeIf { n -> n.isNotEmpty() && n.all { it != null } && n.map { it!!.unit }.distinct().size == 1 }
            ?.let { n -> Quantity(n.sumOf { it!!.amount }, n.first()!!.unit) }

        return ParsedSpec(
            original = original,
            quantityText = quantities.joinToString(", ").ifBlank { null },
            need = need,
            dishes = dishes.distinct()
        )
    }

    /** "500 g" -> 500 g, "1.5 kg" -> 1500 g, "2" -> 2 Stk, "2 EL" -> null */
    private fun parseAmount(text: String): Quantity? {
        val m = AMOUNT.find(text) ?: return null
        val value = Quantities.number(m.groupValues[1]) ?: return null
        val unitWord = m.groupValues[2].trim()
        if (unitWord.isEmpty()) return Quantity(value, BaseUnit.PIECE)
        val (factor, unit) = Quantities.unitOf(unitWord) ?: return null
        return Quantity(value * factor, unit)
    }
}
