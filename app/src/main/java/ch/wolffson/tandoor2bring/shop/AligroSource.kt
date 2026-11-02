package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.Quantities
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.jsonObject
import org.jsoup.Jsoup
import java.net.URLEncoder

/**
 * Aligro zeigt Privatkunden nur Aktionspreise an, die Normalpreise stehen aber
 * trotzdem im Quelltext jeder Produktseite: Das Vue-Element `<product-detail data="…">`
 * enthält `articleDetailPrices` für jeden Markt (mit `visible:false`, wenn ausgeblendet).
 * Die Suchseite liefert nur die Produktliste ohne Preise, darum wird für jeden
 * Treffer die Produktseite geladen.
 */
class AligroSource(private val marketId: Int = MARKET_BRUETTISELLEN) : ShopSource {

    override val shop = Shop.ALIGRO

    // Jeder Treffer braucht einen eigenen Seitenabruf
    override val maxVariants = 2

    companion object {
        const val MARKET_BRUETTISELLEN = 11
        private const val BASE = "https://www.aligro.ch"
        private const val PARALLEL_PAGES = 4

        // Ohne dieses Cookie leitet Aligro je nach Accept-Language auf die
        // französische Seite um und verliert dabei den Suchbegriff.
        private val HEADERS = mapOf(
            "Accept-Language" to "de-CH,de;q=0.9",
            "Cookie" to "aligro_locale=de"
        )

        /** Produkt-URLs aus der Suchseite (Vue-Prop `pagination` von `<articles-pagination>`). */
        fun parseSearch(html: String): List<String> {
            val raw = Jsoup.parse(html).selectFirst("articles-pagination")?.attr("pagination")
                ?: return emptyList()
            val items = Http.json.parseToJsonElement(raw).arr("items") ?: return emptyList()
            return items.mapNotNull { it.obj("href").str("self") }
        }

        fun parseProduct(html: String, url: String?, marketId: Int): Candidate? {
            val doc = Jsoup.parse(html)
            val raw = doc.selectFirst("product-detail")?.attr("data")?.takeIf { it.isNotBlank() } ?: return null
            val p = Http.json.parseToJsonElement(raw).jsonObject
            val de = p.obj("translations").obj("de")
            val description = de.str("description") ?: return null

            // Privatkundenpreis = Verkaufspreis abzüglich Privat-Rabatt (bei Aktionen > 0).
            // Preise der kommenden Woche (nextWeek) sind noch nicht gültig.
            val price = p.arr("articleDetailPrices")
                ?.map { it.jsonObject }
                ?.firstOrNull { it.obj("market").dbl("id")?.toInt() == marketId && it.bool("nextWeek") != true }
                ?: p.obj("mainArticleDetailPrice")
                ?: return null
            val regular = price.dbl("salesPriceTTC") ?: return null
            val rate = price.dbl("discountRatePrivate") ?: 0.0
            val current = (regular * (1 - rate)).roundRappen()

            // weightVolume/packagingLabel gelten pro Einheit, quantityUnit.number ist
            // die Anzahl Einheiten im Verkaufsgebinde ("3 x 500 g" vs. Z03 + "500 g").
            val unitText = de.str("weightVolume") ?: p.str("packagingLabel")
            val unitSize = Quantities.parse(unitText) ?: Quantities.parse(description)
            val count = p.obj("quantityUnit").dbl("number")?.toInt()?.coerceAtLeast(1) ?: 1
            val size = unitSize?.times(count)
            val sizeText = listOfNotNull(
                if (count > 1) "$count x" else null,
                unitText ?: unitSize?.format()
            ).joinToString(" ").ifBlank { null }

            // Gewichtsware (z. B. "ca. 1.5 kg", Einheit KG): Preis gilt pro kg.
            val weightSellable = p.bool("weightSellable") == true
            val title = listOfNotNull(description, de.str("origin")).joinToString(", ")
            return if (weightSellable) {
                Candidate(
                    shop = Shop.ALIGRO,
                    title = title,
                    sizeText = "${sizeText ?: "Gewichtsware"} (Preis pro kg)",
                    size = Quantities.parse("1 kg"),
                    price = current,
                    regularPrice = regular.takeIf { rate > 0 },
                    looseWeight = true,
                    url = url
                )
            } else {
                Candidate(
                    shop = Shop.ALIGRO,
                    title = title,
                    sizeText = sizeText,
                    size = size,
                    price = current,
                    regularPrice = regular.takeIf { rate > 0 },
                    url = url
                )
            }
        }
    }

    override suspend fun search(query: String, limit: Int): List<Candidate> {
        val q = URLEncoder.encode(query, "UTF-8")
        val urls = parseSearch(Http.get("$BASE/de/suche?q=$q", HEADERS).body).take(limit)
        val gate = Semaphore(PARALLEL_PAGES)
        return coroutineScope {
            urls.map { url ->
                async {
                    gate.withPermit {
                        runCatching { parseProduct(Http.get(url, HEADERS).body, url, marketId) }.getOrNull()
                    }
                }
            }.mapNotNull { it.await() }
        }
    }
}
