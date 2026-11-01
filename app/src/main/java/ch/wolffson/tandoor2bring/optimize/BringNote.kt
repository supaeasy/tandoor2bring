package ch.wolffson.tandoor2bring.optimize

import java.util.Locale

/**
 * Notiz, die der Optimierer in Bring! schreibt:
 * "① Aligro: Rinds-Hackfleisch 1 Kg 8 mm, 1 kg, 16.40 | 500 g für Bolognese".
 * Die Ziffer ist die Reihenfolge in der Tour; hinter [SpecParser.SEPARATOR] steht
 * die ursprüngliche Notiz, damit ein erneuter Lauf sie wiederfindet.
 */
object BringNote {

    fun stopMarker(stop: Int): String = ('①' + (stop - 1).coerceIn(0, 19)).toString()

    fun chf(value: Double): String = String.format(Locale.ROOT, "%.2f", value)

    fun describe(p: Purchase): String {
        val c = p.candidate
        val amount = when {
            p.looseAmount != null -> p.looseAmount.format()
            p.packs > 1 -> "${p.packs}× ${c.sizeText ?: "Packung"}"
            else -> c.sizeText
        }
        val promo = if (c.isPromo) " (Aktion)" else ""
        return listOfNotNull(c.title, amount, chf(p.payNow) + promo).joinToString(", ")
    }

    fun format(stop: Int, p: Purchase, original: String): String {
        val head = "${stopMarker(stop)} ${p.candidate.shop.label}: ${describe(p)}"
        return if (original.isBlank()) head else head + SpecParser.SEPARATOR + original
    }
}
