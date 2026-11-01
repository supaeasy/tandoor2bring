package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.Quantities
import org.jsoup.Jsoup
import java.net.URLEncoder

/**
 * Lidl Schweiz stellt nur die aktuellen Aktionen online - das Normalsortiment
 * fehlt. Ein Lidl-Treffer ist darum immer ein Angebot.
 */
class LidlSource : ShopSource {

    override val shop = Shop.LIDL

    companion object {
        fun parseSearch(body: String): List<Candidate> {
            val items = Http.json.parseToJsonElement(body).arr("items") ?: return emptyList()
            return items.mapNotNull { item ->
                val d = item.obj("gridbox").obj("data") ?: return@mapNotNull null
                if (d.str("category") != "Food") return@mapNotNull null
                val title = d.str("fullTitle") ?: return@mapNotNull null
                val price = d.obj("price").dbl("price") ?: return@mapNotNull null
                // Gebinde steht in den Keyfacts als HTML-Liste, z. B. "<li>Pro 370 g</li> <li>100 g = 3.51</li>"
                val facts = d.obj("keyfacts").str("description")?.let { Jsoup.parse(it).text() }.orEmpty()
                val sizeText = facts.substringAfter("Pro ", "")
                    .substringBefore(" 100 g =").substringBefore(" 1 kg =").substringBefore(" 100 ml =").substringBefore(" 1 l =")
                    .trim().ifBlank { null }
                Candidate(
                    shop = Shop.LIDL,
                    title = title,
                    sizeText = sizeText,
                    size = Quantities.parse(sizeText) ?: Quantities.parse(title),
                    price = price,
                    regularPrice = d.obj("price").dbl("oldPrice")?.takeIf { it > price },
                    url = d.str("canonicalUrl")?.let { "https://www.lidl.ch$it" }
                )
            }
        }
    }

    override suspend fun search(query: String, limit: Int): List<Candidate> {
        val q = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.lidl.ch/q/api/search?q=$q&locale=de_CH&assortment=CH&version=2.1.0&fetchsize=24"
        return parseSearch(Http.get(url).body).take(limit)
    }
}
