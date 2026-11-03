package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.Quantities
import org.jsoup.parser.Parser
import java.net.URLEncoder

/**
 * Otto's: Produktsuche der Shop-Schnittstelle api.ottos.ch (SAP Commerce), dieselbe,
 * die die Website nutzt. Otto's führt nur haltbare Lebensmittel (Pasta, Reis,
 * Konserven, Getränke) plus Haushalt und Drogerie. Treffer aus anderen Abteilungen
 * (Möbel, Kleider) fallen weg, sonst kämen für "Rahm" Bilderrahmen.
 */
class OttosSource : ShopSource {

    override val shop = Shop.OTTOS

    companion object {
        // "Supermarkt & Weine" (Lebensmittel, Getränke, Haushalt) und "Beauty & Gesundheit"
        private val DEPARTMENTS = setOf("m_10000", "m_20000")

        fun parseSearch(body: String): List<Candidate> {
            val products = Http.json.parseToJsonElement(body).arr("products") ?: return emptyList()
            return products.mapNotNull { p ->
                if (p.arr("categories")?.none { it.str("code") in DEPARTMENTS } == true) return@mapNotNull null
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
        // Grosse Seite, weil Möbel und Kleider erst hier aussortiert werden
        val q = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.ottos.ch/occ/v2/ottos/products/search?query=$q&pageSize=48&lang=de&curr=CHF&fields=FULL"
        return parseSearch(Http.get(url).body).take(limit)
    }
}
