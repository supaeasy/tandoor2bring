package ch.wolffson.tandoor2bring

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ch.wolffson.tandoor2bring.optimize.OpenAiJudge
import ch.wolffson.tandoor2bring.optimize.Place
import ch.wolffson.tandoor2bring.optimize.Travel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DecimalFormat

data class SelectedRecipe(val id: Int, val name: String, val servings: Double)

/** Ein Artikel auf der Tandoor-Einkaufsliste, wie er in der App angezeigt wird. */
data class TandoorListItem(val food: String, val qty: String?, val recipe: String?)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = SettingsRepo(app)

    var settings by mutableStateOf(AppSettings())
        private set
    var settingsLoaded by mutableStateOf(false)
        private set

    var query by mutableStateOf("")
        private set
    var suggestions by mutableStateOf<List<RecipeHit>>(emptyList())
        private set
    val selected = mutableStateListOf<SelectedRecipe>()

    var busy by mutableStateOf(false)
        private set
    var status by mutableStateOf<String?>(null)
    var bringLists by mutableStateOf<List<BringShoppingList>>(emptyList())
        private set
    /** Modelle, die der LLM-Server meldet (nach "Modelle laden"). */
    var llmModels by mutableStateOf<List<String>>(emptyList())
        private set

    /** Alle offenen Artikel auf der Tandoor-Einkaufsliste (inkl. manuell hinzugefügter). */
    var onTandoorList by mutableStateOf<List<TandoorListItem>>(emptyList())
        private set
    var refreshing by mutableStateOf(false)
        private set

    /** Wird true, wenn das Gratis-Limit erreicht ist und der Kauf-Dialog erscheinen soll. */
    var showPaywall by mutableStateOf(false)

    init {
        FeatureGate.init(app, viewModelScope)
        viewModelScope.launch {
            var refreshed = false
            repo.flow.collect {
                settings = it
                settingsLoaded = true
                if (!refreshed && it.tandoorConfigured) {
                    refreshed = true
                    refreshTandoorList()
                }
            }
        }
    }

    /** Lädt alle offenen Artikel der Tandoor-Einkaufsliste (auch per Pull-to-Refresh). */
    fun refreshTandoorList() {
        viewModelScope.launch {
            refreshing = true
            try {
                val t = tandoor()
                val entries = t.getShoppingEntries().filter { !it.checked }
                val names = t.getShoppingListRecipeNames(entries.mapNotNull { it.listRecipeId })
                onTandoorList = entries.map { e ->
                    val unit = e.unit?.trim()?.takeIf { it.isNotEmpty() && it != "-" }
                    val qty = if (e.amount > 0) {
                        listOfNotNull(amountFormat.format(e.amount), unit).joinToString(" ")
                    } else null
                    TandoorListItem(e.food, qty, e.listRecipeId?.let { names[it] })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "Liste konnte nicht geladen werden: ${e.message}"
            } finally {
                refreshing = false
            }
        }
    }

    private fun tandoor(): TandoorClient {
        val s = settings
        if (!s.tandoorConfigured) throw TandoorException("Tandoor-URL/-Token fehlen (Einstellungen)")
        return TandoorClient(s.tandoorUrl, s.tandoorToken)
    }

    // ---- Suche ----------------------------------------------------------

    private var searchJob: Job? = null

    fun onQueryChange(q: String) {
        query = q
        searchJob?.cancel()
        if (q.trim().length < 2) {
            suggestions = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            delay(300) // Debounce, damit nicht jeder Tastendruck eine Anfrage auslöst
            try {
                suggestions = tandoor().searchRecipes(q.trim())
            } catch (e: CancellationException) {
                // Absichtlicher Abbruch durch neuere Eingabe – kein Fehler
                throw e
            } catch (e: Exception) {
                status = "Suche fehlgeschlagen: ${e.message}"
            }
        }
    }

    fun selectRecipe(hit: RecipeHit) {
        if (selected.none { it.id == hit.id }) {
            selected.add(SelectedRecipe(hit.id, hit.name, hit.servings))
        }
        query = ""
        suggestions = emptyList()
    }

    fun changeServings(recipe: SelectedRecipe, delta: Double) {
        val idx = selected.indexOfFirst { it.id == recipe.id }
        if (idx >= 0) {
            val newServings = (selected[idx].servings + delta).coerceAtLeast(0.5)
            selected[idx] = selected[idx].copy(servings = newServings)
        }
    }

    fun removeRecipe(recipe: SelectedRecipe) {
        selected.removeAll { it.id == recipe.id }
    }

    // ---- Tandoor-Einkaufsliste ------------------------------------------

    fun addSelectedToTandoor() {
        if (selected.isEmpty()) return
        viewModelScope.launch {
            busy = true
            try {
                val t = tandoor()
                var ok = 0
                for (r in selected.toList()) {
                    t.addRecipeToShopping(r.id, r.servings)
                    ok++
                }
                selected.clear()
                status = "$ok Rezept(e) auf die Tandoor-Einkaufsliste gesetzt."
                refreshTandoorList()
            } catch (e: Exception) {
                status = "Fehler: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    // ---- Übertragung zu Bring! ------------------------------------------

    private val amountFormat = DecimalFormat("0.##")

    private fun entrySpec(e: ShoppingEntry, recipeNames: Map<Int, String>): String {
        // "-" wird in Tandoor als Platzhalter-Einheit verwendet und ausgeblendet
        val unit = e.unit?.trim()?.takeIf { it.isNotEmpty() && it != "-" }
        val qty = if (e.amount > 0) {
            listOfNotNull(amountFormat.format(e.amount), unit).joinToString(" ")
        } else null
        val recipe = e.listRecipeId?.let { recipeNames[it] }?.let { "für $it" }
        return listOfNotNull(qty, recipe).joinToString(" ")
    }

    fun syncToBring() {
        if (FeatureGate.enabled && !FeatureGate.unlimited.value &&
            FeatureGate.used.value >= FeatureGate.FREE_LIMIT
        ) {
            showPaywall = true
            return
        }
        viewModelScope.launch {
            busy = true
            try {
                val s = settings
                if (!s.bringConfigured) throw BringException("Bring!-Zugangsdaten fehlen (Einstellungen)")
                val t = tandoor()

                val entries = t.getShoppingEntries().filter { !it.checked }
                if (entries.isEmpty()) {
                    status = "Die Tandoor-Einkaufsliste ist leer – nichts zu übertragen."
                    return@launch
                }
                val recipeNames = t.getShoppingListRecipeNames(entries.mapNotNull { it.listRecipeId })

                val bring = BringClient()
                val session = bring.login(s.bringEmail, s.bringPassword)
                val listUuid = s.bringListUuid.ifBlank { session.defaultListUuid }
                if (listUuid.isBlank()) throw BringException("Keine Bring!-Liste gefunden")

                // Jeder Tandoor-Eintrag wird einzeln übertragen, jeweils mit
                // der Notiz, zu welchem Rezept er gehört.
                val items = entries.map { e ->
                    BringItem(name = e.food.trim(), spec = entrySpec(e, recipeNames))
                }

                // saveItems bricht bei einem einzelnen fehlgeschlagenen Artikel nicht
                // ab, sondern meldet zurück, welche wirklich angekommen sind - nur
                // deren Tandoor-Einträge werden gelöscht. Sonst würden bereits
                // übertragene Artikel bei einem erneuten Versuch doppelt in Bring
                // landen, weil in Tandoor nichts gelöscht wurde.
                val succeededIndices = bring.saveItems(session, listUuid, items).toSet()
                val bringErrors = entries.size - succeededIndices.size

                var deleted = 0
                var deleteErrors = 0
                val transferredEntries = entries.filterIndexed { index, _ -> index in succeededIndices }
                for (e in transferredEntries) {
                    runCatching { t.deleteShoppingEntry(e.id) }
                        .onSuccess { deleted++ }
                        .onFailure { deleteErrors++ }
                }

                val recipeCount = transferredEntries.mapNotNull { it.listRecipeId }
                    .distinct().size.coerceAtLeast(if (transferredEntries.isEmpty()) 0 else 1)
                FeatureGate.recordTransfer(getApplication(), recipeCount)

                status = buildString {
                    append("${succeededIndices.size} Artikel zu Bring! übertragen, ")
                    append("$deleted Einträge in Tandoor gelöscht.")
                    if (bringErrors > 0) append(" ($bringErrors Artikel konnten nicht zu Bring! übertragen werden)")
                    if (deleteErrors > 0) append(" ($deleteErrors konnten nicht gelöscht werden)")
                }
                refreshTandoorList()
            } catch (e: Exception) {
                status = "Fehler: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    // ---- Einstellungen ---------------------------------------------------

    fun saveSettings(s: AppSettings) {
        viewModelScope.launch {
            val failed = mutableListOf<String>()
            // Geänderte Adressen (Startort, Filialen) in Koordinaten umrechnen
            suspend fun resolve(new: Place, old: Place): Place {
                val address = new.address.trim()
                if (address == old.address) return old
                val found = runCatching { Travel.geocode(address) }.getOrNull()
                delay(1100) // Nominatim erlaubt höchstens eine Anfrage pro Sekunde
                return found ?: old.also { failed += address }
            }
            val resolved = s.copy(
                home = resolve(s.home, settings.home),
                shopPlaces = s.shopPlaces.mapValues { (shop, place) ->
                    resolve(place, settings.shopPlaces.getValue(shop))
                }
            )
            repo.save(resolved)
            status = if (failed.isEmpty()) "Einstellungen gespeichert."
            else "Gespeichert, aber Adresse nicht gefunden (bisherige bleibt): ${failed.joinToString("; ")}"
        }
    }

    fun loadBringLists(email: String, password: String) {
        viewModelScope.launch {
            busy = true
            try {
                val bring = BringClient()
                val session = bring.login(email, password)
                bringLists = bring.getLists(session)
                if (settings.bringListUuid.isBlank() && session.defaultListUuid.isNotBlank()) {
                    val default = bringLists.firstOrNull { it.uuid == session.defaultListUuid }
                    repo.save(
                        settings.copy(
                            bringEmail = email,
                            bringPassword = password,
                            bringListUuid = session.defaultListUuid,
                            bringListName = default?.name ?: ""
                        )
                    )
                }
                status = "Bring!-Login erfolgreich, ${bringLists.size} Liste(n) gefunden."
            } catch (e: Exception) {
                status = "Fehler: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    /** Fragt den LLM-Server nach seinen Modellen - zugleich ein Verbindungstest. */
    fun loadLlmModels(baseUrl: String, apiKey: String) {
        viewModelScope.launch {
            busy = true
            try {
                llmModels = OpenAiJudge(baseUrl, apiKey, model = "", systemPrompt = "").listModels()
                status = if (llmModels.isEmpty()) "Server erreichbar, meldet aber keine Modelle."
                else "Server erreichbar, ${llmModels.size} Modell(e) – eines antippen."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "LLM-Server: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    fun selectBringList(list: BringShoppingList) {
        viewModelScope.launch {
            repo.save(settings.copy(bringListUuid = list.uuid, bringListName = list.name))
            status = "Bring!-Liste „${list.name}“ ausgewählt."
        }
    }
}
