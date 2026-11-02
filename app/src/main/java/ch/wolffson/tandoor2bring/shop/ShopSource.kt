package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.Quantity
import kotlinx.serialization.Serializable

enum class Shop(val label: String, val code: Char) {
    ALIGRO("Aligro", 'A'),
    MIGROS("Migros", 'M'),
    ALDI("Aldi", 'D'),
    LIDL("Lidl", 'L'),
    DENNER("Denner", 'N'),
    OTTOS("Otto's", 'O'),
    VOLG("Volg", 'V'),
    COOP("Coop", 'C')
}

/** Ein Produkt aus der Suche eines Ladens. */
@Serializable
data class Candidate(
    val shop: Shop,
    val title: String,
    /** Gebinde-Text, wie der Laden ihn anzeigt (z. B. "4 x 500g"). */
    val sizeText: String?,
    /** Inhalt einer Packung; null, wenn er sich nicht bestimmen lässt. */
    val size: Quantity?,
    /** Aktueller Preis pro Packung, Aktionen bereits eingerechnet. */
    val price: Double,
    /** Normalpreis, falls gerade eine Aktion läuft. */
    val regularPrice: Double? = null,
    val promoUntil: String? = null,
    /** Offenverkauf/Gewichtsware: [price] gilt pro [size], die Menge ist frei wählbar. */
    val looseWeight: Boolean = false,
    val url: String? = null
) {
    val isPromo: Boolean get() = regularPrice != null && regularPrice > price + 0.001
}

class ShopException(message: String) : Exception(message)

interface ShopSource {
    val shop: Shop

    /** Bis zu [limit] Treffer für einen Suchbegriff; Artikel ohne Preis werden ausgelassen. */
    suspend fun search(query: String, limit: Int): List<Candidate>

    /** Wie viele Suchvarianten pro Begriff probiert werden (teure Quellen weniger). */
    val maxVariants: Int get() = 4
}
