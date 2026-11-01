package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.Quantities
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.util.Locale

/**
 * Lidl-Normalsortiment von sortiment.lidl.ch. Die Seite hat keine erlaubte
 * Suche (robots.txt sperrt URLs mit `?`), aber ihre Sitemap listet alle rund
 * 2800 Produkte mit Namen. Die App lädt die Sitemap einmal (12 h zwischengespeichert),
 * sucht darin nach dem Begriff und holt für die besten Treffer die Produktseite
 * mit Preis und Gebinde ("pro 500g | 100g = 0.18 CHF").
 */
class LidlSortiment {

    data class Entry(val url: String, val name: String)

    companion object {
        private const val SITEMAP = "https://sortiment.lidl.ch/sitemaps/de.xml"
        private const val TTL_MS = 12 * 60 * 60 * 1000L
        private const val PARALLEL_PAGES = 4

        private val lock = Mutex()
        private var cached: List<Entry>? = null
        private var cachedAt = 0L

        fun parseSitemap(xml: String): List<Entry> =
            Jsoup.parse(xml, "", Parser.xmlParser()).select("url").mapNotNull { u ->
                val loc = u.selectFirst("loc")?.text() ?: return@mapNotNull null
                if (!loc.contains("/catalog/product/view/")) return@mapNotNull null
                val name = u.selectFirst("image|title")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                Entry(loc, name)
            }

        /**
         * Produkte, deren Name alle Wörter des Begriffs enthält (Endungen abgeschnitten
         * wie bei [QueryMatch]). Vorne stehen Namen mit dem ganzen Wort am Wortanfang
         * ("Zwiebeln gelb"), dann mit dem Wortstamm am Wortanfang ("Zwieback"), dann
         * mitten im Wort ("Silberzwiebeln"); bei Gleichstand kurze Namen zuerst.
         */
        fun rank(entries: List<Entry>, query: String, limit: Int): List<Entry> {
            val words = query.lowercase(Locale.ROOT).split(Regex("""[^\p{L}]+""")).filter { it.length >= 3 }
            if (words.isEmpty()) return emptyList()
            val stems = QueryMatch.stems(query)
            return entries.mapNotNull { e ->
                val name = e.name.lowercase(Locale.ROOT)
                if (!stems.all { name.contains(it) }) return@mapNotNull null
                val score = words.zip(stems).sumOf { (word, stem) ->
                    when {
                        atWordStart(name, word) -> 3
                        atWordStart(name, stem) -> 2
                        else -> 1
                    }.toInt()
                }
                Triple(e, score, name.length)
            }
                .sortedWith(compareByDescending<Triple<Entry, Int, Int>> { it.second }.thenBy { it.third })
                .map { it.first }
                .distinctBy { it.url }
                .take(limit)
        }

        private fun atWordStart(text: String, part: String) =
            Regex("""(^|[^\p{L}])${Regex.escape(part)}""").containsMatchIn(text)

        fun parseProduct(html: String, url: String): Candidate? {
            val doc = Jsoup.parse(html)
            val price = doc.selectFirst("meta[property=product:price:amount]")?.attr("content")
                ?.toDoubleOrNull() ?: return null
            val title = doc.selectFirst("h1 .base")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
                ?: return null
            // "pro 500g | 100g = 0.18 CHF" bzw. "pro 1kg"
            val sizeText = doc.selectFirst(".pricefield__footer")?.text()
                ?.substringAfter("pro ", "")?.substringBefore("|")?.trim()?.ifBlank { null }
            return Candidate(
                shop = Shop.LIDL,
                title = title,
                sizeText = sizeText,
                size = Quantities.parse(sizeText) ?: Quantities.parse(title),
                price = price,
                url = url
            )
        }
    }

    private suspend fun entries(): List<Entry> = lock.withLock {
        val now = System.currentTimeMillis()
        cached?.takeIf { now - cachedAt < TTL_MS }
            ?: parseSitemap(Http.get(SITEMAP).body).also {
                if (it.isEmpty()) throw ShopException("Lidl-Sortiment: Sitemap ohne Produkte")
                cached = it
                cachedAt = now
            }
    }

    suspend fun search(query: String, limit: Int): List<Candidate> {
        val hits = rank(entries(), query, limit)
        val gate = Semaphore(PARALLEL_PAGES)
        return coroutineScope {
            hits.map { e ->
                async { gate.withPermit { runCatching { parseProduct(Http.get(e.url).body, e.url) }.getOrNull() } }
            }.mapNotNull { it.await() }
        }
    }
}
