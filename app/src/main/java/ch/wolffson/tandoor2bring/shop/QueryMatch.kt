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

    /**
     * Ersatz-Suchbegriff, wenn ein Laden gar nichts findet: Adjektive weglassen,
     * die Nomen bleiben. Migros findet für "gelbe Zwiebeln" nichts, für "Zwiebeln"
     * schon. Adjektive sind kleingeschrieben ("Tomaten gehackt") oder stehen als
     * grossgeschriebenes erstes Wort mit Adjektiv-Endung vorne ("Gelbe Zwiebeln").
     */
    fun simplified(query: String): String? {
        val words = query.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        var nouns = words.filter { it.first().isUpperCase() }
        if (nouns.size >= 2 && nouns.first() == words.first() &&
            Regex("""(?i).*(e|er|es|en|em)""").matches(nouns.first())
        ) nouns = nouns.drop(1)
        if (nouns.isEmpty() || nouns.size == words.size) return null
        return nouns.joinToString(" ")
    }
}
