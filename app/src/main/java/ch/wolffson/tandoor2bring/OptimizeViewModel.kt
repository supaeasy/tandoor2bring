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
import ch.wolffson.tandoor2bring.optimize.OpenAiJudge
import ch.wolffson.tandoor2bring.optimize.OptimizeSession
import ch.wolffson.tandoor2bring.optimize.SearchTerms
import ch.wolffson.tandoor2bring.optimize.SessionItem
import ch.wolffson.tandoor2bring.optimize.ShoppingOptimizer
import ch.wolffson.tandoor2bring.optimize.ShoppingPlan
import ch.wolffson.tandoor2bring.optimize.SpecParser
import ch.wolffson.tandoor2bring.optimize.TermCatalog
import ch.wolffson.tandoor2bring.optimize.Travel
import ch.wolffson.tandoor2bring.shop.AldiSource
import ch.wolffson.tandoor2bring.shop.AligroSource
import ch.wolffson.tandoor2bring.shop.Candidate
import ch.wolffson.tandoor2bring.shop.CoopSource
import ch.wolffson.tandoor2bring.shop.DennerSource
import ch.wolffson.tandoor2bring.shop.LidlSource
import ch.wolffson.tandoor2bring.shop.MigrosSource
import ch.wolffson.tandoor2bring.shop.OttosSource
import ch.wolffson.tandoor2bring.shop.QueryMatch
import ch.wolffson.tandoor2bring.shop.Shop
import ch.wolffson.tandoor2bring.shop.ShopSource
import ch.wolffson.tandoor2bring.shop.VolgSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
        /** Höchstens so viele Treffer pro Laden und Artikel gehen ans LLM (aus allen Suchvarianten). */
        private const val MAX_HITS_PER_SHOP = 12
    }

    private val repo = SettingsRepo(app)
    private val sessionFile = File(app.filesDir, "optimizer-session.json")
    private val shareFile = File(File(app.cacheDir, "shared"), "einkauf-anfrage.json")
    private val analysisFile = File(File(app.cacheDir, "shared"), "einkauf-analyse.json")
    private val terms = SearchTerms(File(app.filesDir, "search-terms.json"))
    private val catalog: TermCatalog = runCatching {
        TermCatalog.parse(app.assets.open("search-catalog.json").bufferedReader().use { it.readText() })
    }.getOrDefault(TermCatalog.EMPTY)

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
        listOf(AligroSource(), MigrosSource(), AldiSource(), LidlSource(), DennerSource(), OttosSource(), VolgSource(), CoopSource())

    /** Meldung für den Benutzer, kein Fehler (z. B. leere Liste). */
    private class Notice(message: String) : Exception(message)

    /** Führt einen Ablauf mit Fortschrittsanzeige aus; [block] liefert die Statusmeldung. */
    private fun launchStep(block: suspend () -> String?) {
        viewModelScope.launch {
            busy = true
            try {
                status = block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Notice) {
                status = e.message
            } catch (e: Exception) {
                status = "Fehler: ${e.message}"
            } finally {
                progress = null
                busy = false
            }
        }
    }

    /** Fehlermeldungen der Läden aus dem letzten Such-Durchgang (für die Statuszeile). */
    private val lastErrors = mutableMapOf<Shop, String>()

    /** Bring!-Liste lesen und für jeden Artikel alle Läden absuchen. */
    private suspend fun collectSession(): OptimizeSession {
        val s = repo.flow.first()
        if (!s.bringConfigured) throw Notice("Bring!-Zugangsdaten fehlen (Einstellungen)")
        val bring = BringClient()
        val bs = bring.login(s.bringEmail, s.bringPassword)
        val listUuid = s.bringListUuid.ifBlank { bs.defaultListUuid }
        val items = bring.getItems(bs, listUuid)
        if (items.isEmpty()) {
            val name = s.bringListName.takeIf { s.bringListUuid.isNotBlank() } ?: "Standardliste"
            throw Notice(
                "Die Bring!-Liste „$name“ enthält keine offenen Artikel. " +
                    "Andere Liste? In den Einstellungen unter „Ziel-Liste“ wählen."
            )
        }

        val sources = sources()
        lastErrors.clear()
        val sessionItems = items.mapIndexed { index, item ->
            progress = "Suche ${index + 1}/${items.size}: ${item.name}"
            // Gesucht wird mit dem Artikelnamen bzw. gelernten Suchbegriffen -
            // das Gericht in der Notiz bleibt aussen vor
            val queries = terms.queriesFor(item.name)
            val outcome = searchShops(sources, item.name, queries)
            lastErrors.putAll(outcome.errors)
            val nr = index + 1
            SessionItem(
                nr, item.name, SpecParser.original(item.spec),
                candidateIds(nr, outcome.hits, linkedMapOf()), queries, outcome.errors.keys.toList()
            )
        }
        return OptimizeSession(listUuid, LocalDateTime.now().toString(), sessionItems).also(::store)
    }

    /** Nur bei Artikeln und Läden nochmals suchen, die nicht geantwortet haben. */
    private suspend fun reloadFailed(current: OptimizeSession): OptimizeSession {
        val byShop = sources().associateBy { it.shop }
        lastErrors.clear()
        val todo = current.items.count { it.failedShops.isNotEmpty() }
        var done = 0
        val items = current.items.map { item ->
            if (item.failedShops.isEmpty()) return@map item
            progress = "Nachladen ${++done}/$todo: ${item.name}"
            val outcome = searchShops(item.failedShops.mapNotNull { byShop[it] }, item.name, item.queries.ifEmpty { listOf(item.name) })
            lastErrors.putAll(outcome.errors)
            item.copy(
                candidates = candidateIds(item.nr, outcome.hits, LinkedHashMap(item.candidates)),
                failedShops = outcome.errors.keys.toList()
            )
        }
        return current.copy(items = items).also(::store)
    }

    /** Artikel [nrs] mit den (neu gelernten) Suchbegriffen komplett neu suchen. */
    private suspend fun research(current: OptimizeSession, nrs: Set<Int>): OptimizeSession {
        val sources = sources()
        val items = current.items.map { item ->
            if (item.nr !in nrs) return@map item
            progress = "Suche mit besseren Begriffen: ${item.name}"
            val queries = terms.queriesFor(item.name)
            val outcome = searchShops(sources, item.name, queries)
            lastErrors.putAll(outcome.errors)
            item.copy(
                candidates = candidateIds(item.nr, outcome.hits, linkedMapOf()),
                queries = queries,
                failedShops = outcome.errors.keys.toList()
            )
        }
        return current.copy(items = items).also(::store)
    }

    /** Urteil anwenden: Fahrzeiten holen und Laden-Kombination berechnen. */
    private suspend fun planFrom(current: OptimizeSession, reply: JudgeProtocol.Reply) {
        analysisFile.parentFile?.mkdirs()
        analysisFile.writeText(JudgeProtocol.buildAnalysis(current, reply))
        val judged = JudgeProtocol.judge(current, reply)
        if (judged.none { it.matches.isNotEmpty() }) {
            throw Notice("Die Antwort enthält keine passenden Treffer – richtige Antwort kopiert?")
        }
        val s = repo.flow.first()
        progress = "Fahrzeiten berechnen …"
        val (times, estimated) = Travel.times(s.home, s.shopPlaces)
        travelEstimated = estimated
        plan = ShoppingOptimizer(s.optimizerConfig()).optimize(judged, times)
    }

    private fun withNote(message: String, items: List<SessionItem>): String =
        failureNote(items).let { if (it.isBlank()) message else "$message\n$it" }

    /**
     * Ein Knopf für alles (LLM-Server): sammeln, Ausfälle nachladen, beurteilen lassen,
     * Artikel mit vorgeschlagenen besseren Suchbegriffen einmal neu suchen und
     * nochmals beurteilen lassen, dann die Tour berechnen.
     */
    fun optimizeAuto() = launchStep {
        val s = repo.flow.first()
        if (!s.llmApiConfigured) throw Notice("LLM-Server und Modell in den Einstellungen eintragen.")
        plan = null
        improvedItems = 0
        var current = collectSession()
        if (current.items.any { it.failedShops.isNotEmpty() }) current = reloadFailed(current)

        val judge = OpenAiJudge(s.llmBaseUrl, s.llmApiKey, s.llmModel, promptText())
        var reply = judge.judge(current) { done, total -> progress = "Qwen beurteilt Paket $done/$total …" }
        val improved = terms.learn(current, reply).toSet()
        if (improved.isNotEmpty()) {
            current = research(current, improved)
            val again = judge.judge(current.copy(items = current.items.filter { it.nr in improved })) { done, total ->
                progress = "Zweite Runde mit besseren Suchbegriffen: Paket $done/$total …"
            }
            reply = JudgeProtocol.Reply(reply.artikel.filter { it.nr !in improved } + again.artikel)
            terms.learn(current, again) // Vorschläge der zweiten Runde gelten fürs nächste Mal
        }
        learnedTerms = terms.size
        planFrom(current, reply)
        val message = if (improved.isEmpty()) "" else
            "${improved.size} Artikel wurden mit besseren Suchbegriffen nochmals gesucht."
        withNote(message, current.items).trim().ifBlank { null }
    }

    /** Manueller Weg (Claude Cowork): nur sammeln, danach teilen. */
    fun collect() = launchStep {
        plan = null
        improvedItems = 0
        val current = collectSession()
        withNote(
            "${current.items.size} Artikel, ${current.items.sumOf { it.candidates.size }} Treffer gesammelt. " +
                "Jetzt an Claude teilen.",
            current.items
        )
    }

    fun retryFailed() {
        val current = session ?: return
        launchStep {
            plan = null
            val updated = reloadFailed(current)
            val added = updated.items.sumOf { it.candidates.size } - current.items.sumOf { it.candidates.size }
            withNote("Nachgeladen: $added neue Treffer.", updated.items)
        }
    }

    private class SearchOutcome(val hits: Map<Shop, List<Candidate>>, val errors: Map<Shop, String>)

    /**
     * Sucht in allen [sources] parallel. Ein Laden, der auch nach den Wiederholungen
     * in [ch.wolffson.tandoor2bring.shop.Http] nicht antwortet, landet in
     * [SearchOutcome.errors] - so wird er nicht still als "keine Treffer" gezählt.
     */
    private suspend fun searchShops(sources: List<ShopSource>, name: String, queries: List<String>): SearchOutcome =
        coroutineScope {
            val results = sources.map { src ->
                async {
                    try {
                        src.shop to Result.success(searchShop(src, name, queries))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        src.shop to Result.failure<List<Candidate>>(e)
                    }
                }
            }.awaitAll()
            SearchOutcome(
                hits = results.mapNotNull { (shop, r) -> r.getOrNull()?.let { shop to it } }.toMap(),
                errors = results.mapNotNull { (shop, r) ->
                    r.exceptionOrNull()?.let { shop to (it.message ?: it.javaClass.simpleName) }
                }.toMap()
            )
        }

    /**
     * Suche in einem Laden. Kennt der Katalog die Zutat, gelten seine Begriffe für
     * diesen Laden (leer = führt ihn nicht); vom LLM gelernte Begriffe kommen dazu.
     * Sonst - oder wenn die Katalog-Begriffe nichts mehr finden - wie bisher mit
     * Suchvarianten.
     */
    private suspend fun searchShop(src: ShopSource, name: String, queries: List<String>): List<Candidate> {
        val fixed = catalog.termsFor(name, src.shop)
        val limit = if (src.shop == Shop.ALIGRO) ALIGRO_HITS else HITS_PER_SHOP
        val fromCatalog = fixed.orEmpty().flatMap { src.search(it, limit) }
        val learned = queries.filterNot { it.equals(name.trim(), ignoreCase = true) }
        val usual = fixed == null || (fixed.isNotEmpty() && fromCatalog.isEmpty())
        val hits = fromCatalog + (if (usual) queries else learned).flatMap { searchVariants(src, it) }
        return hits.distinctBy { it.title to it.price }.take(MAX_HITS_PER_SHOP)
    }

    /**
     * Probiert die Suchvarianten eines Begriffs der Reihe nach, bis ein Treffer alle
     * Wörter enthält ("Sbrinz gerieben" für "geriebener Sbrinz"). Gesammelt wird aus
     * allen probierten Varianten; Treffer mit allen Wörtern kommen nach vorne, damit
     * nicht einfach der erstbeste (ein Block Sbrinz) zum Vergleich geht.
     */
    private suspend fun searchVariants(src: ShopSource, query: String): List<Candidate> {
        val limit = if (src.shop == Shop.ALIGRO) ALIGRO_HITS else HITS_PER_SHOP
        val found = mutableListOf<Candidate>()
        for (variant in QueryMatch.variants(query).take(src.maxVariants)) {
            val hits = src.search(variant, limit)
            found += hits
            if (hits.any { QueryMatch.containsAll(it.title, query) }) break
        }
        return found.distinctBy { it.title to it.price }
            .sortedByDescending { QueryMatch.containsAll(it.title, query) }
    }

    /** Vergibt die IDs, unter denen das LLM die Treffer zurückmeldet ("3A1" = Artikel 3, Aligro, Treffer 1). */
    private fun candidateIds(
        nr: Int,
        hits: Map<Shop, List<Candidate>>,
        into: LinkedHashMap<String, Candidate>
    ): Map<String, Candidate> {
        hits.forEach { (shop, list) ->
            list.forEachIndexed { k, c -> into["$nr${shop.code}${k + 1}"] = c }
        }
        return into
    }

    private fun store(newSession: OptimizeSession) {
        sessionFile.writeText(newSession.encode())
        shareFile.parentFile?.mkdirs()
        shareFile.writeText(JudgeProtocol.buildRequest(newSession))
        session = newSession
    }

    private fun failureNote(items: List<SessionItem>): String {
        val affected = items.filter { it.failedShops.isNotEmpty() }
        if (affected.isEmpty()) return ""
        return "⚠ Bei ${affected.size} Artikeln waren Läden nicht erreichbar: " +
            affected.joinToString("; ") { i -> "${i.name} (${i.failedShops.joinToString { it.label }})" } +
            ". „Fehlgeschlagene nachladen“ versucht es nochmals.\nGrund: " +
            lastErrors.entries.joinToString("; ") { "${it.key.label}: ${it.value}" }
    }

    /** Teilen-Intent mit der Anfrage als Datei (für die Claude-App / das Cowork-Projekt). */
    fun shareIntent(): Intent? = fileIntent(
        shareFile, "Einkaufs-Anfrage von tandoor2bring – bitte gemäss Projektanweisung beurteilen.", "Anfrage teilen"
    )

    /** Treffer aller Läden plus Urteil des LLM, um schlechte Suchergebnisse zu untersuchen. */
    fun analysisIntent(): Intent? = fileIntent(
        analysisFile, "Einkaufs-Optimierer von tandoor2bring: Suchtreffer und Urteil zur Analyse.", "Analyse-Daten teilen"
    )

    private fun fileIntent(file: File, text: String, title: String): Intent? {
        if (!file.exists()) return null
        val ctx = getApplication<Application>()
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, title)
    }

    fun requestText(): String? = shareFile.takeIf { it.exists() }?.readText()

    fun promptText(): String =
        getApplication<Application>().assets.open("judge-prompt.md").bufferedReader().use { it.readText() }

    /** Antwort des LLM (manuell eingefügt) einlesen und Tour berechnen. */
    fun importReply(text: String) {
        val current = session ?: run { status = "Zuerst Preise sammeln."; return }
        launchStep {
            val reply = try {
                JudgeProtocol.parseReply(text)
            } catch (e: Exception) {
                throw Notice("Antwort konnte nicht gelesen werden: ${e.message}")
            }
            improvedItems = terms.learn(current, reply).size
            learnedTerms = terms.size
            planFrom(current, reply)
            if (improvedItems > 0) {
                "Für $improvedItems Artikel gibt es jetzt bessere Suchbegriffe – " +
                    "„Mit besseren Suchbegriffen neu sammeln“ sucht damit erneut."
            } else null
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
