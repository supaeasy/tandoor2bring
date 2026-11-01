package ch.wolffson.tandoor2bring.shop

import java.util.Locale

/**
 * Grober Wortabgleich für Aktions-Feeds (Lidl, aktionis.ch), deren Suche bei
 * fehlenden Treffern beliebige Angebote liefert. Ein Treffer muss mindestens ein
 * Wort des Suchbegriffs enthalten; Endungen werden abgeschnitten ("Zwiebeln" →
 * "zwieb"), damit Ein- und Mehrzahl zusammenpassen. Die richtigen Suchmaschinen
 * (Migros, Aldi, Aligro) werden nicht gefiltert - dort sind auch Synonyme wie
 * "Cornichons" für "Essiggurken" wertvoll.
 */
object QueryMatch {

    private fun stems(query: String): List<String> =
        query.lowercase(Locale.ROOT).split(Regex("""[^\p{L}]+"""))
            .filter { it.length >= 3 }
            .map { it.take(maxOf(4, it.length - 2)) }

    fun matches(text: String, query: String): Boolean {
        val stems = stems(query)
        if (stems.isEmpty()) return true // z. B. "Ei": zu kurz zum Filtern
        val t = text.lowercase(Locale.ROOT)
        return stems.any { t.contains(it) }
    }
}
