package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.Quantities
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.LocalDate

/**
 * Migros-Webshop-API, wie sie migros.ch selbst nutzt: Gast-Token holen, Suche
 * liefert Produkt-IDs, `product-cards` liefert Preise der Filialen (OFFLINE,
 * national) inkl. laufender Aktionen.
 */
class MigrosSource : ShopSource {

    override val shop = Shop.MIGROS

    companion object {
        private const val BASE = "https://www.migros.ch"

        fun parseSearchIds(body: String): List<Long> =
            Http.json.parseToJsonElement(body).arr("items")
                ?.filter { it.str("type") == "PRODUCT" }
                ?.mapNotNull { it.dbl("id")?.toLong() }
                .orEmpty()

        fun parseCards(body: String): List<Candidate> {
            val cards = Http.json.parseToJsonElement(body) as? JsonArray ?: return emptyList()
            return cards.mapNotNull { c ->
                val offer = c.obj("offer") ?: return@mapNotNull null
                // Regionale Artikel haben teils keinen nationalen Preis - auslassen
                val regular = offer.obj("price").dbl("effectiveValue") ?: return@mapNotNull null
                val promo = offer.obj("promotionPrice").dbl("effectiveValue")
                val quantity = offer.str("quantity")
                Candidate(
                    shop = Shop.MIGROS,
                    title = c.str("title") ?: listOfNotNull(c.str("brand"), c.str("name")).joinToString(" · "),
                    sizeText = quantity,
                    size = Quantities.parse(quantity),
                    price = promo ?: regular,
                    regularPrice = regular.takeIf { promo != null },
                    promoUntil = offer.obj("promotionDateRange").str("endDate").takeIf { promo != null },
                    looseWeight = offer.bool("isVariableWeight") == true,
                    url = c.str("productUrls")
                )
            }
        }
    }

    private var token: String? = null

    private suspend fun headers(): Map<String, String> {
        val t = token ?: Http.get("$BASE/authentication/public/v1/api/guest?authorizationNotRequired=true")
            .headers["leshopch"]
            ?.also { token = it }
            ?: throw ShopException("Migros: kein Gast-Token erhalten")
        return mapOf("leshopch" to t, "Accept-Language" to "de", "migros-language" to "de")
    }

    override suspend fun search(query: String, limit: Int): List<Candidate> {
        val h = headers()
        val searchBody = buildJsonObject {
            put("query", query)
            put("language", "de")
            put("storeType", "OFFLINE")
            put("region", "national")
            putJsonArray("sortFields") {}
            put("sortOrder", "asc")
            put("from", 0)
            put("limit", 30)
            putJsonObject("filters") {}
            put("searchAlgorithm", "DEFAULT")
            put("enabledSponsoredProducts", false)
        }
        val ids = parseSearchIds(
            Http.postJson("$BASE/product-display/public/v2/products/search", searchBody.toString(), h).body
        ).take(limit)
        if (ids.isEmpty()) return emptyList()

        val cardsBody = buildJsonObject {
            putJsonObject("offerFilter") {
                put("storeType", "OFFLINE")
                put("region", "national")
                put("ongoingOfferDate", "${LocalDate.now()}T00:00:00")
            }
            putJsonObject("productFilter") {
                put("uids", buildJsonArray { ids.forEach { add(it) } })
            }
        }
        return parseCards(Http.postJson("$BASE/product-display/public/v4/product-cards", cardsBody.toString(), h).body)
    }
}
