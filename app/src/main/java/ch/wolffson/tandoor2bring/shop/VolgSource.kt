package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.Quantities
import kotlinx.serialization.json.JsonArray
import org.jsoup.parser.Parser
import java.net.URLEncoder

/**
 * Volg: Sortiment des Volg-Onlineshops volgshop.ch über dessen öffentliche
 * WooCommerce-Store-API (Normal- und Aktionspreise, auch Frischware). Die Preise
 * gelten für den Onlineshop; die Filialen haben in der Regel dieselben.
 */
class VolgSource : ShopSource {

    override val shop = Shop.VOLG

    companion object {
        fun parseSearch(body: String): List<Candidate> {
            val items = Http.json.parseToJsonElement(body) as? JsonArray ?: return emptyList()
            return items.mapNotNull { p ->
                val name = p.str("name")?.let { Parser.unescapeEntities(it, false) }?.trim()
                    ?.ifEmpty { null } ?: return@mapNotNull null
                val prices = p.obj("prices") ?: return@mapNotNull null
                val divisor = Math.pow(10.0, prices.str("currency_minor_unit")?.toIntOrNull()?.toDouble() ?: 2.0)
                val price = prices.str("price")?.toDoubleOrNull()?.div(divisor) ?: return@mapNotNull null
                val regular = prices.str("regular_price")?.toDoubleOrNull()?.div(divisor)
                val size = Quantities.parse(name)
                Candidate(
                    shop = Shop.VOLG,
                    title = name,
                    sizeText = size?.format(),
                    size = size,
                    price = price,
                    regularPrice = regular?.takeIf { it > price + 0.001 },
                    url = p.str("permalink")
                )
            }
        }
    }

    override suspend fun search(query: String, limit: Int): List<Candidate> {
        val q = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.volgshop.ch/wp-json/wc/store/v1/products?search=$q&per_page=${limit.coerceAtMost(50)}" +
            "&_fields=name,prices,permalink,on_sale,categories"
        return parseSearch(Http.get(url).body).take(limit)
    }
}
