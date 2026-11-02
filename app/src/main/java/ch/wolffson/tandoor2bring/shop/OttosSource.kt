package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.Quantities
import org.jsoup.parser.Parser
import java.net.URLEncoder

/**
 * Otto's: Produktsuche der Shop-Schnittstelle api.ottos.ch (SAP Commerce), dieselbe,
 * die die Website nutzt. Otto's führt nur haltbare Lebensmittel (Pasta, Reis,
 * Konserven, Getränke); die Suche ist auf die Kategorie "Lebensmittel" begrenzt,
 * sonst kämen für "Rahm" Bilderrahmen.
 */
class OttosSource : ShopSource {

    override val shop = Shop.OTTOS

    companion object {
        private const val LEBENSMITTEL = "m_10100"

        fun parseSearch(body: String): List<Candidate> {
            val products = Http.json.parseToJsonElement(body).arr("products") ?: return emptyList()
            return products.mapNotNull { p ->
                if (p.arr("categories")?.none { it.str("code") == LEBENSMITTEL } == true) return@mapNotNull null
                val price = p.obj("price").dbl("value") ?: return@mapNotNull null
                // Suchbegriffe sind mit <em> hervorgehoben
                val name = p.str("name")?.replace(Regex("<[^>]+>"), "")
                    ?.let { Parser.unescapeEntities(it, false) }?.replace(Regex("""\s+"""), " ")?.trim()
                    ?.ifEmpty { null } ?: return@mapNotNull null
                val size = Quantities.parse(name)
                Candidate(
                    shop = Shop.OTTOS,
                    title = name,
                    sizeText = size?.format(),
                    size = size,
                    price = price,
                    url = p.str("url")?.let { "https://www.ottos.ch$it" }
                )
            }
        }
    }

    override suspend fun search(query: String, limit: Int): List<Candidate> {
        val q = URLEncoder.encode("$query:relevance:allCategories:$LEBENSMITTEL", "UTF-8")
        val url = "https://api.ottos.ch/occ/v2/ottos/products/search?query=$q&pageSize=${limit.coerceAtMost(48)}" +
            "&lang=de&curr=CHF&fields=FULL"
        return parseSearch(Http.get(url).body).take(limit)
    }
}
