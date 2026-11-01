package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.Quantities
import java.net.URLEncoder

/** Öffentliche Produkt-API von aldi-suisse.ch (Filialsortiment inkl. Aktionen). */
class AldiSource(private val servicePoint: String = "E172") : ShopSource {

    override val shop = Shop.ALDI

    companion object {
        // Die API akzeptiert nur diese Seitengrössen
        private val PAGE_SIZES = listOf(12, 16, 24, 30, 32, 48, 60)

        /** "CHF 2.99" -> 2.99 */
        private fun chf(text: String?): Double? =
            text?.let { Regex("""(\d+(?:[.,]\d+)?)""").find(it)?.value }?.let(Quantities::number)

        fun parseSearch(body: String): List<Candidate> {
            val data = Http.json.parseToJsonElement(body).arr("data") ?: return emptyList()
            return data.mapNotNull { p ->
                val cents = p.obj("price").dbl("amount") ?: return@mapNotNull null
                val name = p.str("name") ?: return@mapNotNull null
                val sizeText = p.str("sellingSize")
                val price = cents / 100
                Candidate(
                    shop = Shop.ALDI,
                    title = listOfNotNull(p.str("brandName"), name).joinToString(" "),
                    sizeText = sizeText,
                    size = Quantities.parse(sizeText) ?: Quantities.parse(name),
                    price = price,
                    regularPrice = chf(p.obj("price").str("wasPriceDisplay"))?.takeIf { it > price },
                    url = "https://www.aldi-suisse.ch/de/ergebnisse?q=" + URLEncoder.encode(name, "UTF-8")
                )
            }
        }
    }

    override suspend fun search(query: String, limit: Int): List<Candidate> {
        val q = URLEncoder.encode(query, "UTF-8")
        val pageSize = PAGE_SIZES.first { it >= limit.coerceAtMost(60) }
        val url = "https://asl.api.aldi-suisse.ch/commerce/v3/product-search?currency=CHF" +
            "&serviceType=walk-in&q=$q&limit=$pageSize&offset=0&sort=relevance&servicePoint=$servicePoint"
        return parseSearch(Http.get(url).body).take(limit)
    }
}
