package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.Quantities
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * Produktsuche von denner.ch (dieselbe Schnittstelle wie die Suche auf der Website).
 * Online ist nur ein Teil des Sortiments, dafür mit Normal- und Aktionspreisen.
 * Die Suche ist unscharf ("gelbe Zwiebeln" findet "Kiwi gelb"); enthält kein Treffer
 * alle Suchwörter, sucht die App zusätzlich ohne Adjektive.
 */
class DennerSource : ShopSource {

    override val shop = Shop.DENNER

    companion object {
        private const val URL = "https://www.denner.ch/nuxt-api/search"
        private const val HITS = 48
        private val ZURICH = ZoneId.of("Europe/Zurich")

        // "per kg", "Schweiz, ca. 250 g, per 100 g", "per Stück": Preis gilt pro Einheit
        private val PER = Regex("""\bper\s+(?:(\d+(?:[.,]\d+)?)\s*)?(kg|g|stück)\b""", RegexOption.IGNORE_CASE)

        /** Suchtreffer kommen als Liste von {attributeName, vals[{value}]}. */
        private fun attributes(item: JsonElement): Map<String, String> =
            item.arr("attributeInfo").orEmpty().mapNotNull { a ->
                val name = a.str("attributeName") ?: return@mapNotNull null
                val value = a.arr("vals")?.firstOrNull()?.str("value")?.replace(' ', ' ')?.trim()
                    ?.ifEmpty { null } ?: return@mapNotNull null
                name to value
            }.toMap()

        fun parseSearch(body: String, nowSeconds: Long = System.currentTimeMillis() / 1000): List<Candidate> {
            val items = Http.json.parseToJsonElement(body).arr("items") ?: return emptyList()
            return items.mapNotNull { item ->
                val a = attributes(item)
                // Aktionen ab nächster Woche gelten noch nicht
                if ((a["promotionFrom"]?.toLongOrNull() ?: 0) > nowSeconds) return@mapNotNull null
                val price = item.dbl("price") ?: a["price"]?.toDoubleOrNull() ?: return@mapNotNull null
                val title = a["name"] ?: return@mapNotNull null
                val sizeText = a["nameSubline"]
                val per = sizeText?.let { PER.find(it) }
                val unit = per?.groupValues?.get(2)?.lowercase(Locale.ROOT)
                val size = if (per != null) Quantities.parse("${per.groupValues[1].ifEmpty { "1" }} $unit")
                else Quantities.parse(sizeText) ?: Quantities.parse(title)
                val regular = a["insteadPriceText"]?.let { Regex("""\d+(?:[.,]\d+)?""").find(it)?.value }
                    ?.let(Quantities::number)?.takeIf { it > price }
                Candidate(
                    shop = Shop.DENNER,
                    title = title,
                    sizeText = sizeText,
                    size = size,
                    price = price,
                    regularPrice = regular,
                    // Ende ist exklusiv (Mitternacht nach dem letzten Aktionstag)
                    promoUntil = a["promotionTo"]?.toLongOrNull()?.takeIf { regular != null }
                        ?.let { Instant.ofEpochSecond(it - 1).atZone(ZURICH).toLocalDate().toString() },
                    looseWeight = unit == "kg" || unit == "g",
                    url = a["itemUrl"]?.substringBefore('?')?.let { "https://www.denner.ch$it" }
                ) to a["articleId"]
            }
                // Gleicher Artikel erscheint in mehreren Publikationen
                .distinctBy { (c, id) -> id ?: c.url ?: c.title }
                .map { it.first }
        }
    }

    private suspend fun query(q: String): List<Candidate> {
        val body = buildJsonObject {
            put("mode", "products")
            put("lang", "de")
            put("q", q)
            put("type", "product")
            put("hitsPerPage", HITS)
        }.toString()
        return parseSearch(Http.postJson(URL, body).body)
    }

    override suspend fun search(query: String, limit: Int): List<Candidate> {
        val hits = query(query)
        val stems = QueryMatch.stems(query)
        val exact = hits.any { c -> c.title.lowercase(Locale.ROOT).let { t -> stems.all { t.contains(it) } } }
        val simpler = QueryMatch.simplified(query)
        val extra = if (!exact && simpler != null) query(simpler) else emptyList()
        return (extra + hits).distinctBy { it.url ?: it.title }.take(limit)
    }
}
