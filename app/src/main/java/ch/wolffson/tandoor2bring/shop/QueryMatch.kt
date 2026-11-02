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

    fun stems(query: String): List<String> =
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
     * Trennt Nomen und Adjektive. Adjektive sind kleingeschrieben ("Tomaten gehackt")
     * oder stehen als grossgeschriebenes erstes Wort mit Adjektiv-Endung vorne
     * ("Gelbe Zwiebeln").
     */
    private fun split(query: String): Pair<List<String>, List<String>> {
        val words = query.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        var nouns = words.filter { it.first().isUpperCase() }
        if (nouns.size >= 2 && nouns.first() == words.first() &&
            Regex("""(?i).*(e|er|es|en|em)""").matches(nouns.first())
        ) nouns = nouns.drop(1)
        return nouns to words.filter { it !in nouns }
    }

    /**
     * Ersatz-Suchbegriff ohne Adjektive, die Nomen bleiben. Migros findet für
     * "gelbe Zwiebeln" nichts, für "Zwiebeln" schon.
     */
    fun simplified(query: String): String? {
        val (nouns, adjectives) = split(query)
        if (nouns.isEmpty() || adjectives.isEmpty()) return null
        return nouns.joinToString(" ")
    }

    /** Grundform eines Adjektivs: "geriebener" → "gerieben", "Gelbe" → "gelb", "gehackten" → "gehackt". */
    fun baseForm(adjective: String): String {
        val w = adjective.lowercase(Locale.ROOT)
        for (ending in listOf("er", "es", "em", "e")) {
            if (w.endsWith(ending) && w.length - ending.length >= 3) return w.dropLast(ending.length)
        }
        // "-en" nur, wenn es nicht zum Partizip gehört ("gerieben" bleibt)
        val cut = w.removeSuffix("en")
        return if (cut != w && (cut.endsWith("en") || cut.endsWith("t"))) cut else w
    }

    /** Ein- bzw. Mehrzahl eines Nomens, soweit eindeutig: "Zwiebeln" ↔ "Zwiebel", "Tomaten" ↔ "Tomate". */
    fun otherNumber(noun: String): String? = when {
        noun.length < 4 -> null
        noun.endsWith("eln") || noun.endsWith("en") -> noun.dropLast(1)
        noun.endsWith("el") || noun.endsWith("e") -> noun + "n"
        else -> null
    }

    /**
     * Suchbegriffe in der Reihenfolge, in der sie probiert werden: der Begriff selbst,
     * Nomen vorne mit Adjektiv in Grundform ("geriebener Sbrinz" → "Sbrinz gerieben",
     * so benennen die Läden ihre Produkte), nur die Nomen, dann Ein-/Mehrzahl.
     */
    fun variants(query: String): List<String> {
        val q = query.trim()
        val (nouns, adjectives) = split(q)
        val out = mutableListOf(q)
        if (nouns.isNotEmpty() && adjectives.isNotEmpty()) {
            out += (nouns + adjectives.map(::baseForm)).joinToString(" ")
            out += nouns.joinToString(" ")
        }
        if (nouns.isNotEmpty()) {
            otherNumber(nouns.last())?.let { out += (nouns.dropLast(1) + it).joinToString(" ") }
        }
        return out.distinctBy { it.lowercase(Locale.ROOT) }
    }

    /**
     * Enthält [title] alle Wörter des Suchbegriffs? Nur grob gekürzt (Adjektiv-Grundform,
     * Endungen weg), damit "Sbrinz gerieben" zu "geriebener Sbrinz" passt, ein Block
     * Sbrinz aber nicht.
     */
    fun containsAll(title: String, query: String): Boolean {
        val t = title.lowercase(Locale.ROOT)
        val (nouns, adjectives) = split(query)
        val words = nouns.map { it.lowercase(Locale.ROOT) } + adjectives.map(::baseForm)
        return words.filter { it.length >= 3 }
            .map { it.take(maxOf(4, it.length - 2)) }
            .all { t.contains(it) }
    }
}
