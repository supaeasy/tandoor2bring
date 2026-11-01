package ch.wolffson.tandoor2bring

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ch.wolffson.tandoor2bring.optimize.BringNote
import ch.wolffson.tandoor2bring.optimize.JudgeProtocol
import ch.wolffson.tandoor2bring.optimize.OptimizeSession
import ch.wolffson.tandoor2bring.optimize.SearchTerms
import ch.wolffson.tandoor2bring.optimize.SessionItem
import ch.wolffson.tandoor2bring.optimize.ShoppingOptimizer
import ch.wolffson.tandoor2bring.optimize.ShoppingPlan
import ch.wolffson.tandoor2bring.optimize.SpecParser
import ch.wolffson.tandoor2bring.optimize.Travel
import ch.wolffson.tandoor2bring.shop.AldiSource
import ch.wolffson.tandoor2bring.shop.AligroSource
import ch.wolffson.tandoor2bring.shop.Candidate
import ch.wolffson.tandoor2bring.shop.CoopSource
import ch.wolffson.tandoor2bring.shop.LidlSource
import ch.wolffson.tandoor2bring.shop.MigrosSource
import ch.wolffson.tandoor2bring.shop.Shop
import ch.wolffson.tandoor2bring.shop.ShopSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDateTime

/**
 * Einkaufs-Optimierer: Bring!-Liste lesen → Preise in allen Läden sammeln →
 * Treffer vom LLM beurteilen lassen (Testphase: Übergabe an Claude Cowork) →
 * Laden-Kombination und Tour berechnen → Empfehlung als Notiz in Bring! schreiben.
 */
class OptimizeViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        private const val HITS_PER_SHOP = 8
        private const val ALIGRO_HITS = 6 // jede Aligro-Treffer braucht einen eigenen Seitenabruf
    }

    private val repo = SettingsRepo(app)
    private val sessionFile = File(app.filesDir, "optimizer-session.json")
    private val shareFile = File(File(app.cacheDir, "shared"), "einkauf-anfrage.json")
    private val terms = SearchTerms(File(app.filesDir, "search-terms.json"))

    var busy by mutableStateOf(false)
        private set
    var progress by mutableStateOf<String?>(null)
        private set
    var status by mutableStateOf<String?>(null)
    var session by mutableStateOf<OptimizeSession?>(null)
        private set
    var plan by mutableStateOf<ShoppingPlan?>(null)
        private set
    var travelEstimated by mutableStateOf(false)
        private set
    /** Anzahl Artikel mit gelernten Suchbegriffen. */
    var learnedTerms by mutableStateOf(terms.size)
        private set
    /** Artikel, für die die letzte Antwort neue Suchbegriffe vorgeschlagen hat. */
    var improvedItems by mutableStateOf(0)
        private set

    init {
        // Sitzung überlebt den Wechsel in die Claude-App, auch wenn Android die App beendet
        session = sessionFile.takeIf { it.exists() }?.readText()?.let(OptimizeSession::decode)
    }

    private fun sources(): List<ShopSource> =
        listOf(AligroSource(), MigrosSource(), AldiSource(), LidlSource(), CoopSource())

    fun collect() {
        viewModelScope.launch {
            busy = true
            plan = null
            improvedItems = 0
            try {
                val s = repo.flow.first()
                if (!s.bringConfigured) throw BringException("Bring!-Zugangsdaten fehlen (Einstellungen)")
                val bring = BringClient()
                val bs = bring.login(s.bringEmail, s.bringPassword)
                val listUuid = s.bringListUuid.ifBlank { bs.defaultListUuid }
                val items = bring.getItems(bs, listUuid)
                if (items.isEmpty()) {
                    val name = s.bringListName.takeIf { s.bringListUuid.isNotBlank() } ?: "Standardliste"
                    status = "Die Bring!-Liste „$name“ enthält keine offenen Artikel. " +
                        "Andere Liste? In den Einstellungen unter „Ziel-Liste“ wählen."
                    return@launch
                }

                val sources = sources()
                val failed = mutableMapOf<Shop, String>()
                val sessionItems = items.mapIndexed { index, item ->
                    progress = "Suche ${index + 1}/${items.size}: ${item.name}"
                    // Gesucht wird mit dem Artikelnamen bzw. gelernten Suchbegriffen -
                    // das Gericht in der Notiz bleibt aussen vor
                    val queries = terms.queriesFor(item.name)
                    val hits: List<Pair<Shop, List<Candidate>>> = coroutineScope {
                        sources.map { src ->
                            async {
                                try {
                                    val limit = if (src.shop == Shop.ALIGRO) ALIGRO_HITS else HITS_PER_SHOP
                                    src.shop to queries.flatMap { q -> src.search(q, limit) }
                                        .distinctBy { it.title to it.price }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    failed[src.shop] = e.message ?: e.javaClass.simpleName
                                    src.shop to emptyList()
                                }
                            }
                        }.map { it.await() }
                    }
                    val nr = index + 1
                    val candidates = linkedMapOf<String, Candidate>()
                    hits.forEach { (shop, list) ->
                        list.forEachIndexed { k, c -> candidates["$nr${shop.code}${k + 1}"] = c }
                    }
                    SessionItem(nr, item.name, SpecParser.original(item.spec), candidates, queries)
                }

                val newSession = OptimizeSession(listUuid, LocalDateTime.now().toString(), sessionItems)
                sessionFile.writeText(newSession.encode())
                shareFile.parentFile?.mkdirs()
                shareFile.writeText(JudgeProtocol.buildRequest(newSession))
                session = newSession

                val total = sessionItems.sumOf { it.candidates.size }
                status = buildString {
                    append("${sessionItems.size} Artikel, $total Treffer gesammelt. Jetzt an Claude teilen.")
                    if (failed.isNotEmpty()) {
                        append("\nNicht erreichbar: ")
                        append(failed.entries.joinToString("; ") { "${it.key.label} (${it.value})" })
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "Fehler: ${e.message}"
            } finally {
                progress = null
                busy = false
            }
        }
    }

    /** Teilen-Intent mit der Anfrage als Datei (für die Claude-App / das Cowork-Projekt). */
    fun shareIntent(): Intent? {
        if (!shareFile.exists()) return null
        val ctx = getApplication<Application>()
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", shareFile)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Einkaufs-Anfrage von tandoor2bring – bitte gemäss Projektanweisung beurteilen.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Anfrage teilen")
    }

    fun requestText(): String? = shareFile.takeIf { it.exists() }?.readText()

    fun promptText(): String =
        getApplication<Application>().assets.open("judge-prompt.md").bufferedReader().use { it.readText() }

    /** Antwort des LLM einlesen und Tour berechnen. */
    fun importReply(text: String) {
        val current = session ?: run { status = "Zuerst Preise sammeln."; return }
        viewModelScope.launch {
            busy = true
            try {
                val reply = JudgeProtocol.parseReply(text)
                improvedItems = terms.learn(current, reply)
                learnedTerms = terms.size
                val judged = JudgeProtocol.judge(current, reply)
                if (judged.none { it.matches.isNotEmpty() }) {
                    throw IllegalArgumentException("Die Antwort enthält keine passenden Treffer – richtige Antwort kopiert?")
                }
                val s = repo.flow.first()
                progress = "Fahrzeiten berechnen …"
                val (times, estimated) = Travel.times(s.home, s.shopPlaces)
                travelEstimated = estimated
                plan = ShoppingOptimizer(s.optimizerConfig()).optimize(judged, times)
                status = if (improvedItems > 0) {
                    "Für $improvedItems Artikel gibt es jetzt bessere Suchbegriffe – " +
                        "„Mit besseren Suchbegriffen neu sammeln“ sucht damit erneut."
                } else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "Antwort konnte nicht verarbeitet werden: ${e.message}"
            } finally {
                progress = null
                busy = false
            }
        }
    }

    /** Empfehlungen als Notiz in dieselbe Bring!-Liste schreiben (Artikel ohne Treffer bleiben unverändert). */
    fun writeToBring() {
        val p = plan ?: return
        val listUuid = session?.listUuid ?: return
        viewModelScope.launch {
            busy = true
            try {
                val s = repo.flow.first()
                val bring = BringClient()
                val bs = bring.login(s.bringEmail, s.bringPassword)
                val items = p.assignments.mapNotNull { a ->
                    val purchase = a.purchase ?: return@mapNotNull null
                    val stop = p.stops.indexOf(purchase.candidate.shop) + 1
                    BringItem(a.item.name, BringNote.format(stop, purchase, a.item.spec.original))
                }
                val ok = bring.saveItems(bs, listUuid, items).size
                status = buildString {
                    append("$ok Notizen in Bring! aktualisiert.")
                    if (ok < items.size) append(" (${items.size - ok} fehlgeschlagen – nochmals versuchen)")
                }
                if (ok == items.size) {
                    sessionFile.delete()
                    session = null
                    plan = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "Fehler: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    fun clearSearchTerms() {
        terms.clear()
        learnedTerms = 0
        improvedItems = 0
        status = "Gelernte Suchbegriffe gelöscht."
    }

    fun reset() {
        sessionFile.delete()
        session = null
        plan = null
        status = null
    }
}
