package ch.wolffson.tandoor2bring.optimize

import ch.wolffson.tandoor2bring.shop.Candidate
import ch.wolffson.tandoor2bring.shop.Shop
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import java.util.Locale

/**
 * Austauschformat mit dem LLM, das die Treffer beurteilt (passt das Produkt zum
 * Artikel? Qualität? haltbar oder frisch?). In der Testphase wird die Anfrage als
 * Datei an ein Claude-Cowork-Projekt geteilt und die Antwort per Zwischenablage
 * zurückgeholt; später geht dieselbe Anfrage mit demselben Prompt
 * (assets/judge-prompt.md) direkt an Qwen. Gerichte werden bewusst nicht
 * mitgeschickt - sie sollen die Produktwahl nicht beeinflussen.
 */
object JudgeProtocol {

    @Serializable
    data class Request(val version: Int, val hinweis: String, val artikel: List<RequestItem>)

    @Serializable
    data class RequestItem(
        val nr: Int,
        val name: String,
        val menge: String? = null,
        /** Womit gesucht wurde (Artikelname oder früher gelernte Suchbegriffe). */
        val suche: List<String>? = null,
        /** Läden, die nicht geantwortet haben - fehlende Treffer dort sagen nichts aus. */
        @SerialName("nicht_erreichbar") val nichtErreichbar: List<String>? = null,
        val kandidaten: List<RequestCandidate>
    )

    @Serializable
    data class RequestCandidate(
        val id: String,
        val laden: String,
        val produkt: String,
        val gebinde: String? = null,
        val preis: Double,
        val statt: Double? = null,
        @SerialName("aktion_bis") val aktionBis: String? = null,
        val offenverkauf: Boolean? = null
    )

    @Serializable
    data class Reply(val artikel: List<ReplyItem> = emptyList())

    @Serializable
    data class ReplyItem(
        val nr: Int,
        val kategorie: String = "frisch",
        val passend: List<ReplyMatch> = emptyList(),
        /** Vorschläge für bessere Suchbegriffe, wenn die Treffer schlecht waren. */
        val suchbegriffe: List<String> = emptyList()
    )

    @Serializable
    data class ReplyMatch(
        val id: String,
        val qualitaet: Int = 3,
        val notiz: String? = null,
        /** Verwendbar, aber nicht genau das Gesuchte (Sbrinz am Stück statt gerieben). */
        val ersatz: Boolean = false
    )

    // Felder mit Standardwert (z. B. null) werden nicht geschrieben - hält die Anfrage kompakt
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
    }

    fun buildRequest(session: OptimizeSession): String {
        val request = Request(
            version = 1,
            hinweis = "Bitte gemäss Projektanweisung beurteilen und nur den JSON-Block der Antwort zurückgeben.",
            artikel = session.items.map { item ->
                RequestItem(
                    nr = item.nr,
                    name = item.name,
                    menge = SpecParser.parse(item.spec).quantityText,
                    suche = item.queries.takeIf { it.isNotEmpty() && it != listOf(item.name) },
                    nichtErreichbar = item.failedShops.map { it.label }.ifEmpty { null },
                    kandidaten = item.candidates.map { (id, c) ->
                        RequestCandidate(
                            id = id,
                            laden = c.shop.label,
                            produkt = c.title,
                            gebinde = c.sizeText,
                            preis = c.price,
                            statt = c.regularPrice.takeIf { c.isPromo },
                            aktionBis = c.promoUntil,
                            offenverkauf = true.takeIf { c.looseWeight }
                        )
                    }
                )
            }
        )
        return json.encodeToString(request)
    }

    /** Anfrage samt Urteil in einer Datei - zum Nachvollziehen schlechter Treffer. */
    fun buildAnalysis(session: OptimizeSession, reply: Reply): String =
        json.encodeToString(buildJsonObject {
            put("anfrage", json.parseToJsonElement(buildRequest(session)))
            put("antwort", json.encodeToJsonElement(reply))
        })

    /** Liest die Antwort, auch wenn sie in Text oder einen ```json-Block eingebettet ist. */
    fun parseReply(text: String): Reply {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) throw IllegalArgumentException("Kein JSON-Block gefunden")
        return json.decodeFromString(Reply.serializer(), text.substring(start, end + 1))
    }

    fun category(text: String): Category = when (text.trim().lowercase(Locale.ROOT)) {
        "fleisch", "fisch", "fleisch/fisch" -> Category.FLEISCH
        "haltbar", "vorrat" -> Category.HALTBAR
        "tiefkühl", "tiefkuehl", "tk", "tiefgekühlt" -> Category.TIEFKUEHL
        else -> Category.FRISCH
    }

    /**
     * Verbindet Antwort und Sitzung; Artikel ohne Antwort gelten als frisch und ohne
     * Treffer. Gibt es in irgendeinem Laden genau das Gesuchte, fallen die Ersatz-Treffer
     * weg - sonst würde der günstigere Block Sbrinz den geriebenen verdrängen.
     */
    fun judge(session: OptimizeSession, reply: Reply): List<JudgedItem> {
        val byNr = reply.artikel.associateBy { it.nr }
        return session.items.map { item ->
            val r = byNr[item.nr]
            val known = r?.passend.orEmpty().filter { it.id in item.candidates }
            val chosen = known.filterNot { it.ersatz }.ifEmpty { known }
            JudgedItem(
                name = item.name,
                spec = SpecParser.parse(item.spec),
                category = r?.let { category(it.kategorie) } ?: Category.FRISCH,
                matches = chosen.map { Match(item.candidates.getValue(it.id), it.qualitaet) }
            )
        }
    }
}

/** Zwischenstand zwischen "Preise sammeln" und "Ergebnis einfügen" (überlebt einen App-Neustart). */
@Serializable
data class OptimizeSession(val listUuid: String, val createdAt: String, val items: List<SessionItem>) {
    fun encode(): String = Json.encodeToString(this)

    companion object {
        fun decode(text: String): OptimizeSession? =
            runCatching { Json { ignoreUnknownKeys = true }.decodeFromString(serializer(), text) }.getOrNull()
    }
}

/** Ein Bring!-Artikel mit seiner Notiz und den Treffern, deren ID das LLM zurückgibt. */
@Serializable
data class SessionItem(
    val nr: Int,
    val name: String,
    val spec: String,
    val candidates: Map<String, Candidate>,
    /** Verwendete Suchbegriffe; leer bei Sitzungen aus Version 1.4.0 (= nur der Name). */
    val queries: List<String> = emptyList(),
    /** Läden, deren Suche fehlgeschlagen ist (auch nach Wiederholungen). */
    val failedShops: List<Shop> = emptyList()
)
