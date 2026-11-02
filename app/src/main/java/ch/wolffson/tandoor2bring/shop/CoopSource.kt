package ch.wolffson.tandoor2bring.shop

import ch.wolffson.tandoor2bring.optimize.Quantities
import org.jsoup.Jsoup
import java.net.URLEncoder

/**
 * coop.ch sperrt automatisierte Zugriffe; diese Sperre wird respektiert und nicht
 * umgangen. Stattdessen kommen die laufenden Coop-Aktionen vom Aggregator
 * aktionis.ch - Normalpreise fehlen damit, Coop zählt nur bei passender Aktion.
 */
class CoopSource : ShopSource {

    override val shop = Shop.COOP

    // Nur Aktionen, mehr Varianten bringen wenig
    override val maxVariants = 2

    companion object {
        /**
         * Aktionen aus der aktionis.ch-Liste. Mit [query] bleiben nur Angebote übrig,
         * deren Titel zum Suchbegriff passt - ohne Treffer liefert aktionis sonst
         * beliebige Coop-Aktionen.
         */
        fun parseAktionis(html: String, query: String? = null): List<Candidate> =
            Jsoup.parse(html, "https://www.aktionis.ch").select(".card-wrapper").mapNotNull { card ->
                val title = card.selectFirst(".card-title")?.text()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (query != null && !QueryMatch.matches(title, query)) return@mapNotNull null
                val price = price(card.selectFirst(".price-new")?.text()) ?: return@mapNotNull null
                val description = card.selectFirst(".card-description")?.text().orEmpty()
                val size = Quantities.parse(title) ?: Quantities.parse(description)
                Candidate(
                    shop = Shop.COOP,
                    title = title,
                    sizeText = size?.format(),
                    size = size,
                    price = price,
                    regularPrice = price(card.selectFirst(".price-old")?.text())?.takeIf { it > price },
                    // "13.10.2026 - 04.11.2026" -> Enddatum
                    promoUntil = card.selectFirst(".card-date")?.text()?.substringAfterLast(" - ")?.trim(),
                    url = card.selectFirst("a[href]")?.absUrl("href")
                )
            }

        /** "29.–" / "4.95" -> Zahl */
        private fun price(text: String?): Double? =
            text?.replace("–", "00")?.replace("-", "00")?.let { Regex("""\d+(?:[.,]\d+)?""").find(it)?.value }
                ?.let(Quantities::number)
    }

    override suspend fun search(query: String, limit: Int): List<Candidate> {
        val q = URLEncoder.encode(query, "UTF-8")
        return parseAktionis(Http.get("https://www.aktionis.ch/vendors/coop?q=$q").body, query).take(limit)
    }
}
