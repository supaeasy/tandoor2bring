package ch.wolffson.tandoor2bring.optimize

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

/**
 * Vom LLM gelernte Suchbegriffe pro Bring!-Artikel ("Gemischtes Hack" → "Hackfleisch
 * gemischt"). Da sich Einkaufslisten stark wiederholen, wird die Suche mit jeder
 * Runde besser. Gespeichert als kleine JSON-Datei im App-Speicher.
 */
class SearchTerms(private val file: File) {

    private val serializer = MapSerializer(String.serializer(), ListSerializer(String.serializer()))
    private var map: Map<String, List<String>> =
        runCatching { Json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyMap())

    val size: Int get() = map.size

    private fun key(name: String) = name.trim().lowercase(Locale.ROOT)

    /** Suchbegriffe für einen Artikel: gelernte, sonst der Artikelname selbst. */
    fun queriesFor(name: String): List<String> = map[key(name)] ?: listOf(name.trim())

    /** Übernimmt die Vorschläge einer Antwort; gibt die Nummern der Artikel mit neuen Begriffen zurück. */
    fun learn(session: OptimizeSession, reply: JudgeProtocol.Reply): List<Int> {
        val names = session.items.associate { it.nr to it.name }
        val changed = mutableListOf<Int>()
        val updated = map.toMutableMap()
        for (r in reply.artikel) {
            val name = names[r.nr] ?: continue
            val terms = r.suchbegriffe.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(2)
            if (terms.isEmpty() || terms == queriesFor(name)) continue
            updated[key(name)] = terms
            changed += r.nr
        }
        if (changed.isNotEmpty()) {
            map = updated
            file.writeText(Json.encodeToString(serializer, map))
        }
        return changed
    }

    fun clear() {
        map = emptyMap()
        file.delete()
    }
}
