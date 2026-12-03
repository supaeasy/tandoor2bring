package ch.wolffson.tandoor2bring

import android.app.Application
import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
    private val amountFormat = DecimalFormat("0.##")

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

    /** Alle offenen Artikel auf der Tandoor-Einkaufsliste (inkl. manuell hinzugefügter). */
    var onTandoorList by mutableStateOf<List<TandoorListItem>>(emptyList())
        private set
    var refreshing by mutableStateOf(false)
        private set

    init {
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

    // ---- Texte in der gewählten App-Sprache ------------------------------

    private fun ctx(): Context = getApplication<Application>().localized()
    private fun str(@StringRes id: Int, vararg args: Any): String = ctx().getString(id, *args)
    private fun plural(@PluralsRes id: Int, n: Int): String = ctx().resources.getQuantityString(id, n, n)
    private fun errorText(e: Throwable): String = str(R.string.status_error, ctx().describe(e))

    /** Lädt alle offenen Artikel der Tandoor-Einkaufsliste (auch per Pull-to-Refresh). */
    fun refreshTandoorList() {
        viewModelScope.launch {
            refreshing = true
            try {
                val t = tandoor()
                val entries = t.getShoppingEntries().filter { !it.checked }
                val names = t.getShoppingListRecipeNames(entries.mapNotNull { it.listRecipeId })
                onTandoorList = entries.map { e ->
                    TandoorListItem(e.food, quantity(e), e.listRecipeId?.let { names[it] })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = str(R.string.status_list_load_failed, ctx().describe(e))
            } finally {
                refreshing = false
            }
        }
    }

    private fun tandoor(): TandoorClient {
        val s = settings
        if (!s.tandoorConfigured) throw TandoorException(R.string.err_tandoor_not_configured)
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
                status = str(R.string.status_search_failed, ctx().describe(e))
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
                status = plural(R.plurals.recipes_added, ok)
                refreshTandoorList()
            } catch (e: Exception) {
                status = errorText(e)
            } finally {
                busy = false
            }
        }
    }

    // ---- Übertragung zu Bring! ------------------------------------------

    /** Menge mit Einheit; "-" wird in Tandoor als Platzhalter-Einheit verwendet und ausgeblendet. */
    private fun quantity(e: ShoppingEntry): String? {
        val unit = e.unit?.trim()?.takeIf { it.isNotEmpty() && it != "-" }
        return if (e.amount > 0) {
            listOfNotNull(amountFormat.format(e.amount), unit).joinToString(" ")
        } else null
    }

    /** Notiz für Bring!, z. B. "500 g für Lasagne" – "für" in der App-Sprache. */
    private fun entrySpec(e: ShoppingEntry, recipeNames: Map<Int, String>): String {
        val recipe = e.listRecipeId?.let { recipeNames[it] }?.let { str(R.string.note_for_recipe, it) }
        return listOfNotNull(quantity(e), recipe).joinToString(" ")
    }

    fun syncToBring() {
        viewModelScope.launch {
            busy = true
            try {
                val s = settings
                if (!s.bringConfigured) throw BringException(R.string.err_bring_not_configured)
                val t = tandoor()

                val entries = t.getShoppingEntries().filter { !it.checked }
                if (entries.isEmpty()) {
                    status = str(R.string.status_tandoor_list_empty)
                    return@launch
                }
                val recipeNames = t.getShoppingListRecipeNames(entries.mapNotNull { it.listRecipeId })

                val bring = BringClient()
                val session = bring.login(s.bringEmail, s.bringPassword)
                val listUuid = s.bringListUuid.ifBlank { session.defaultListUuid }
                if (listUuid.isBlank()) throw BringException(R.string.err_bring_no_list)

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

                status = buildString {
                    append(plural(R.plurals.items_transferred, succeededIndices.size))
                    append(", ")
                    append(plural(R.plurals.entries_deleted, deleted))
                    append(".")
                    if (bringErrors > 0) append(" ").append(str(R.string.sync_bring_errors, bringErrors))
                    if (deleteErrors > 0) append(" ").append(str(R.string.sync_delete_errors, deleteErrors))
                }
                refreshTandoorList()
            } catch (e: Exception) {
                status = errorText(e)
            } finally {
                busy = false
            }
        }
    }

    // ---- Einstellungen ---------------------------------------------------

    fun saveSettings(s: AppSettings, @StringRes message: Int = R.string.status_settings_saved) {
        viewModelScope.launch {
            repo.save(s)
            status = str(message)
        }
    }

    fun showMessage(@StringRes message: Int) {
        status = str(message)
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
                status = plural(R.plurals.bring_login_ok, bringLists.size)
            } catch (e: Exception) {
                status = errorText(e)
            } finally {
                busy = false
            }
        }
    }

    fun selectBringList(list: BringShoppingList) {
        viewModelScope.launch {
            repo.save(settings.copy(bringListUuid = list.uuid, bringListName = list.name))
            status = str(R.string.status_bring_list_selected, list.name)
        }
    }
}
