package ch.wolffson.tandoor2bring.optimize

import ch.wolffson.tandoor2bring.shop.Shop
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

/**
 * Vorab ermittelte Suchbegriffe pro Tandoor-Zutat und Laden (assets/search-catalog.json,
 * erzeugt aus allen Zutaten der Tandoor-Instanz). Migros nennt geriebenen Sbrinz
 * "Reibkäse Sbrinz", Aldi "Sbrinz gerieben" - solche Begriffe findet die Suche mit
 * Varianten nicht selbst. Eine leere Liste heisst: der Laden führt die Zutat nicht.
 */
class TermCatalog(private val foods: Map<String, Map<Shop, List<String>>>) {

    val size: Int get() = foods.size

    /** Begriffe für [shop]; leer = führt der Laden nicht, null = unbekannt (normal suchen). */
    fun termsFor(name: String, shop: Shop): List<String>? = foods[key(name)]?.get(shop)

    companion object {
        val EMPTY = TermCatalog(emptyMap())

        private fun key(name: String) = name.trim().lowercase(Locale.ROOT)

        fun parse(text: String): TermCatalog {
            val root = Json.parseToJsonElement(text) as? JsonObject ?: return EMPTY
            val foods = (root["foods"] as? JsonObject).orEmpty().mapNotNull { (name, value) ->
                val shops = (value as? JsonObject)?.mapNotNull { (shop, terms) ->
                    val s = Shop.entries.firstOrNull { it.name == shop } ?: return@mapNotNull null
                    s to ((terms as? JsonArray)?.map { it.jsonPrimitive.content } ?: return@mapNotNull null)
                }?.toMap() ?: return@mapNotNull null
                key(name) to shops
            }.toMap()
            return TermCatalog(foods)
        }
    }
}
