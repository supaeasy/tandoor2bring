package ch.wolffson.tandoor2bring.optimize

import ch.wolffson.tandoor2bring.shop.Candidate
import ch.wolffson.tandoor2bring.shop.Shop
import kotlin.math.ceil

enum class Category { FLEISCH, HALTBAR, FRISCH, TIEFKUEHL }

/** Ein Artikel der Einkaufsliste mit den vom LLM als passend beurteilten Treffern. */
data class JudgedItem(
    val name: String,
    val spec: ParsedSpec,
    val category: Category,
    val matches: List<Match>
)

data class Match(val candidate: Candidate, val quality: Int)

data class OptimizerConfig(
    val chfPerHour: Double = 30.0,
    val stopMinutes: Map<Shop, Double> = Shop.entries.associateWith { if (it == Shop.ALIGRO) 20.0 else 12.0 },
    /** Fleisch bei Aligro wird mit diesem Faktor bewertet (portionieren & einfrieren). */
    val aligroMeatFactor: Double = 0.85,
    /** Höchstens so viel mal den Bedarf kaufen (haltbar bzw. Fleisch/Tiefkühl). */
    val bulkMaxShelfStable: Double = 30.0,
    val bulkMaxFrozen: Double = 10.0,
    /** Bewertung eines Artikels, der in der gewählten Laden-Kombination fehlt. */
    val missingPenalty: Double = 15.0
) {
    /** Anteil, zu dem Restmengen als Verlust zählen: Frischware verdirbt, Haltbares kaum. */
    fun leftoverLoss(c: Category) = when (c) {
        Category.FRISCH -> 1.0
        Category.FLEISCH -> 0.10
        Category.HALTBAR, Category.TIEFKUEHL -> 0.05
    }
}

/** Kauf eines Artikels: wie viele Packungen, was es heute kostet, wie es bewertet wurde. */
data class Purchase(
    val candidate: Candidate,
    /** Anzahl Packungen; bei Offenverkauf 0 (die Menge steht dann in [looseAmount]). */
    val packs: Int,
    val looseAmount: Quantity? = null,
    /** Gekaufte Menge in Basiseinheit, falls bekannt (Packungen × Inhalt). */
    val bought: Double? = null,
    val payNow: Double,
    val score: Double
)

data class Assignment(
    val item: JudgedItem,
    val purchase: Purchase?,
    /** Billigeres Angebot in einem Laden ausserhalb der Tour (lohnt den Umweg nicht). */
    val cheaperElsewhere: Purchase? = null
)

/** Eine durchgerechnete Laden-Kombination, zum Vergleich mit der gewählten. */
data class Variant(
    val stops: List<Shop>,
    val payNow: Double,
    val totalMinutes: Double,
    /** Artikel, die in dieser Kombination nicht zu finden sind. */
    val missing: Int,
    /** Bewertung inkl. Zeitkosten - die gewählte Kombination hat die tiefste. */
    val cost: Double
)

/**
 * Ein einzelner Laden gegen die gewählte Tour, verglichen über dieselben Artikel:
 * was der Laden hat, kostet dort [payHere] und in der Tour [payInPlan].
 */
data class ShopComparison(
    val shop: Shop,
    val items: Int,
    val payHere: Double,
    val payInPlan: Double,
    /** Artikel, die dieser Laden hat, die gewählte Tour aber nicht. */
    val onlyHere: Int,
    /** Fahrt hin und zurück plus Einkaufszeit, wenn man nur diesen Laden besucht. */
    val minutes: Double
) {
    val saving: Double get() = payInPlan - payHere
}

data class ShoppingPlan(
    /** Läden in Fahrreihenfolge. */
    val stops: List<Shop>,
    val assignments: List<Assignment>,
    val payNow: Double,
    val driveMinutes: Double,
    val totalMinutes: Double,
    /** Die günstigsten Kombinationen, beginnend mit der gewählten. */
    val variants: List<Variant> = emptyList(),
    /** Zum Vergleich: jeder Laden einzeln gegen die Tour, grösstes Sparpotenzial zuerst. */
    val singleShops: List<ShopComparison> = emptyList(),
    /** Läden ohne einen einzigen passenden Treffer. */
    val shopsWithoutHits: List<Shop> = emptyList(),
    /** Artikel mit mindestens einem passenden Treffer in irgendeinem Laden. */
    val findable: Int = 0
)

/** Fahrzeiten in Minuten; `null` steht für den Startort (zu Hause). */
fun interface TravelTimes {
    fun minutes(from: Shop?, to: Shop?): Double
}

class ShoppingOptimizer(private val config: OptimizerConfig = OptimizerConfig()) {

    /**
     * Bewertet einen Treffer für den Bedarf. Haltbares/Fleisch zählt nach Kilopreis
     * (Rest wird später verbraucht, nur ein kleiner Verlustanteil), Frischware nach
     * dem tatsächlich bezahlten Preis - so gewinnt dort das passende Gebinde.
     */
    fun purchase(item: JudgedItem, match: Match): Purchase? {
        val c = match.candidate
        val need = item.spec.need
        val size = c.size

        val packs: Int
        val payNow: Double
        var looseAmount: Quantity? = null
        var bought: Double? = null
        var baseScore: Double

        when {
            c.looseWeight && size != null && need != null && need.unit == size.unit -> {
                packs = 0
                looseAmount = need
                payNow = c.price / size.amount * need.amount
                baseScore = payNow
            }
            size != null && need != null && need.unit == size.unit && size.amount > 0 -> {
                packs = ceil(need.amount / size.amount - 1e-9).toInt().coerceAtLeast(1)
                payNow = packs * c.price
                val total = packs * size.amount
                bought = total
                val leftover = total - need.amount
                val unitPrice = c.price / size.amount
                baseScore = unitPrice * (need.amount + config.leftoverLoss(item.category) * leftover)
            }
            need != null && need.unit == BaseUnit.PIECE && size == null -> {
                // "3 Zwiebeln" gegen einen Stückpreis ohne Grössenangabe
                packs = ceil(need.amount - 1e-9).toInt().coerceAtLeast(1)
                payNow = packs * c.price
                baseScore = payNow
            }
            else -> {
                // Menge oder Gebinde unbekannt bzw. nicht vergleichbar: eine Packung
                packs = 1
                payNow = c.price
                baseScore = payNow
            }
        }

        if (item.category == Category.FLEISCH && c.shop == Shop.ALIGRO) baseScore *= config.aligroMeatFactor
        baseScore *= 1 + 0.05 * (3 - match.quality.coerceIn(1, 5))
        return Purchase(c, packs, looseAmount, bought, payNow, baseScore)
    }

    /**
     * Günstigster erlaubter Kauf in den [shops]. Grosspackungen sind nur bis zum
     * Vielfachen des Bedarfs erlaubt (Frischware unbegrenzt, sie trägt den Rest
     * ohnehin voll als Kosten) - die kleinste überhaupt erhältliche Packung bleibt
     * aber immer erlaubt, sonst fände sich für 2 g Gewürz nie etwas.
     */
    private fun bestIn(item: JudgedItem, shops: Set<Shop>): Purchase? {
        val all = item.matches.mapNotNull { purchase(item, it) }
        val need = item.spec.need?.amount
        val bulkMax = when (item.category) {
            Category.HALTBAR -> config.bulkMaxShelfStable
            Category.FLEISCH, Category.TIEFKUEHL -> config.bulkMaxFrozen
            Category.FRISCH -> Double.MAX_VALUE
        }
        val smallest = all.mapNotNull { it.bought }.minOrNull() ?: 0.0
        return all.filter { it.candidate.shop in shops }
            .filter { p -> need == null || p.bought == null || p.bought <= maxOf(need * bulkMax, smallest) }
            .minByOrNull { it.score }
    }

    /** Kürzeste Rundtour ab Startort über alle [shops] (bei ≤ 8 Läden per Durchprobieren). */
    fun bestRoute(shops: List<Shop>, travel: TravelTimes): Pair<List<Shop>, Double> {
        if (shops.isEmpty()) return emptyList<Shop>() to 0.0
        var best: List<Shop> = shops
        var bestMinutes = Double.MAX_VALUE
        for (perm in permutations(shops)) {
            var t = travel.minutes(null, perm.first())
            for (i in 0 until perm.size - 1) t += travel.minutes(perm[i], perm[i + 1])
            t += travel.minutes(perm.last(), null)
            if (t < bestMinutes) {
                bestMinutes = t
                best = perm
            }
        }
        return best to bestMinutes
    }

    /**
     * Probiert alle Laden-Kombinationen durch: Warenkosten (bewertet) plus Zeit
     * (Fahrt + Aufenthalt) zum Stundenansatz. Ein Laden, in dem nur wenig günstiger
     * ist, lohnt sich so nicht und fällt aus der Tour.
     */
    fun optimize(items: List<JudgedItem>, travel: TravelTimes, available: Set<Shop> = Shop.entries.toSet()): ShoppingPlan {
        val shops = available.filter { s -> items.any { i -> i.matches.any { it.candidate.shop == s } } }
        val findable = items.filter { i -> i.matches.any { it.candidate.shop in shops } }

        val variants = (1 until (1 shl shops.size)).map { mask ->
            val subset = shops.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
            val purchases = findable.map { bestIn(it, subset) }
            val goods = purchases.sumOf { it?.score ?: config.missingPenalty }
            val (route, drive) = bestRoute(subset.toList(), travel)
            val minutes = drive + subset.sumOf { config.stopMinutes[it] ?: 12.0 }
            Variant(
                stops = route,
                payNow = purchases.sumOf { it?.payNow ?: 0.0 },
                totalMinutes = minutes,
                missing = purchases.count { it == null },
                cost = goods + minutes / 60 * config.chfPerHour
            ) to drive
        }.sortedBy { it.first.cost }
        val (best, bestDrive) = variants.firstOrNull() ?: (Variant(emptyList(), 0.0, 0.0, 0, 0.0) to 0.0)
        val bestSet = best.stops.toSet()
        val others = shops.toSet() - bestSet

        val assignments = items.map { item ->
            val chosen = bestIn(item, bestSet)
            val elsewhere = bestIn(item, others)
                ?.takeIf { chosen == null || it.payNow < chosen.payNow - 0.005 }
            Assignment(item, chosen, elsewhere)
        }
        return ShoppingPlan(
            stops = best.stops,
            assignments = assignments,
            payNow = assignments.sumOf { it.purchase?.payNow ?: 0.0 },
            driveMinutes = bestDrive,
            totalMinutes = best.totalMinutes,
            variants = variants.take(4).map { it.first },
            singleShops = shops.map { shop ->
                val here = assignments.mapNotNull { a -> bestIn(a.item, setOf(shop))?.let { a to it } }
                val both = here.filter { (a, _) -> a.purchase != null }
                ShopComparison(
                    shop = shop,
                    items = both.size,
                    payHere = both.sumOf { (_, p) -> p.payNow },
                    payInPlan = both.sumOf { (a, _) -> a.purchase!!.payNow },
                    onlyHere = here.size - both.size,
                    minutes = variants.first { it.first.stops == listOf(shop) }.first.totalMinutes
                )
            }.sortedByDescending { it.saving },
            shopsWithoutHits = available.filter { it !in shops },
            findable = findable.size
        )
    }

    private fun <T> permutations(list: List<T>): List<List<T>> =
        if (list.size <= 1) listOf(list)
        else list.flatMapIndexed { i, head ->
            permutations(list.filterIndexed { j, _ -> j != i }).map { listOf(head) + it }
        }
}
