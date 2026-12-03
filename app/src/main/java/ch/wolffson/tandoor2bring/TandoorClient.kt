package ch.wolffson.tandoor2bring

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class RecipeHit(val id: Int, val name: String, val servings: Double)

data class ShoppingEntry(
    val id: Int,
    val food: String,
    val amount: Double,
    val unit: String?,
    val listRecipeId: Int?,
    val checked: Boolean
)

class TandoorException(reason: Int, detail: String = "") : AppException(reason, detail)

/**
 * Minimaler Client für die Tandoor-Recipes-REST-API.
 * Benötigt einen API-Token mit Schreibrechten (Scope "read write").
 */
class TandoorClient(baseUrl: String, private val token: String) {

    private val base = baseUrl.trim().trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun builder(path: String): Request.Builder =
        Request.Builder()
            .url("$base$path")
            .header("Authorization", "Bearer $token")

    private suspend fun call(req: Request): JsonElement? = withContext(Dispatchers.IO) {
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw TandoorException(R.string.err_tandoor_http, "HTTP ${resp.code}: ${body.take(200)}")
            }
            if (body.isBlank()) null else json.parseToJsonElement(body)
        }
    }

    /** Listen-Endpunkte liefern je nach Tandoor-Version ein Array oder {results: [...]}. */
    private fun JsonElement?.asItems(): JsonArray = when (this) {
        is JsonArray -> this
        is JsonObject -> this["results"] as? JsonArray ?: JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }

    suspend fun searchRecipes(query: String): List<RecipeHit> {
        val q = URLEncoder.encode(query, "UTF-8")
        val el = call(builder("/api/recipe/?query=$q&page_size=10").get().build())
        return el.asItems().mapNotNull { r ->
            val o = r.jsonObject
            val id = o["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val name = o["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val servings = o["servings"]?.jsonPrimitive?.doubleOrNull ?: 1.0
            RecipeHit(id, name, if (servings > 0) servings else 1.0)
        }
    }

    /**
     * Setzt ein Rezept (skaliert auf [servings] Portionen) auf die Tandoor-Einkaufsliste.
     *
     * "ingredients" muss mitgeschickt werden: Seit Tandoor 2.7.3 filtert der Server
     * damit ungeprüft (id__in=None -> HTTP 500). Eine leere Liste heisst wie bisher
     * "alle Zutaten" (inkl. Vorrat-/Unterrezept-Logik von Tandoor), auch bei älteren
     * Versionen.
     */
    suspend fun addRecipeToShopping(recipeId: Int, servings: Double) {
        val payload = buildJsonObject {
            put("servings", servings)
            put("ingredients", JsonArray(emptyList()))
        }.toString().toRequestBody("application/json".toMediaType())
        val put = builder("/api/recipe/$recipeId/shopping/").put(payload).build()
        try {
            call(put)
        } catch (e: TandoorException) {
            // Ältere Tandoor-Versionen erwarten POST statt PUT
            if ("405" in (e.message ?: "")) {
                val post = builder("/api/recipe/$recipeId/shopping/").post(payload).build()
                call(post)
            } else {
                throw e
            }
        }
    }

    suspend fun getShoppingEntries(): List<ShoppingEntry> {
        val el = call(builder("/api/shopping-list-entry/?page_size=500").get().build())
        return el.asItems().mapNotNull { r ->
            val o = r.jsonObject
            val id = o["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val food = o["food"]?.let { it as? JsonObject }?.get("name")
                ?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val amount = o["amount"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val unit = o["unit"]?.let { it as? JsonObject }?.get("name")
                ?.jsonPrimitive?.contentOrNull
            val listRecipe = o["list_recipe"]?.jsonPrimitive?.intOrNull
            val checked = o["checked"]?.jsonPrimitive?.contentOrNull == "true"
            ShoppingEntry(id, food, amount, unit, listRecipe, checked)
        }
    }

    /**
     * Map: ShoppingListRecipe-ID -> Rezeptname für genau die übergebenen IDs.
     * Der Listen-Endpunkt ist paginiert und enthält alle jemals angelegten
     * Zuordnungen, daher werden die benötigten IDs einzeln abgerufen.
     *
     * Tandoors ShoppingListRecipe verknüpft die Zutat auf zwei verschiedene
     * Arten mit ihrer Quelle, je nachdem, wie sie auf die Liste kam:
     * - Direkt über ein Rezept ("Zur Einkaufsliste hinzufügen"): "recipe"-FK
     *   gesetzt, Name steht in "recipe_data.name".
     * - Über den Essensplan: "mealplan"-FK gesetzt, "recipe_data" bleibt leer,
     *   der Name steckt stattdessen verschachtelt in "meal_plan_data.recipe_name"
     *   (bzw. "meal_plan_data.recipe.name").
     * "name" selbst ist nur bei manuell benannten Zuordnungen gesetzt.
     */
    suspend fun getShoppingListRecipeNames(ids: Collection<Int>): Map<Int, String> {
        val map = mutableMapOf<Int, String>()
        for (id in ids.distinct()) {
            val name = try {
                val o = call(builder("/api/shopping-list-recipe/$id/").get().build())
                    ?.jsonObject ?: continue
                val mealPlanData = o["meal_plan_data"] as? JsonObject
                o["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: (o["recipe_data"] as? JsonObject)?.get("name")
                        ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: mealPlanData?.get("recipe_name")
                        ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: (mealPlanData?.get("recipe") as? JsonObject)?.get("name")
                        ?.jsonPrimitive?.contentOrNull
            } catch (e: TandoorException) {
                null
            }
            if (name != null) map[id] = name
        }
        return map
    }

    suspend fun deleteShoppingEntry(id: Int) {
        call(builder("/api/shopping-list-entry/$id/").delete().build())
    }
}
