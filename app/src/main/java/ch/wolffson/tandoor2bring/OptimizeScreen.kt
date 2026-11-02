package ch.wolffson.tandoor2bring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.wolffson.tandoor2bring.optimize.Assignment
import ch.wolffson.tandoor2bring.optimize.BringNote
import ch.wolffson.tandoor2bring.optimize.ShoppingPlan
import kotlin.math.roundToInt

@Composable
fun OptimizeScreen(
    vm: OptimizeViewModel,
    listName: String,
    /** true: Qwen über den eigenen LLM-Server, false: manuelle Übergabe an Claude Cowork. */
    useApi: Boolean,
    apiConfigured: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val session = vm.session
    val plan = vm.plan

    // Während des Sammelns Bildschirm anlassen: im Hintergrund kappt Android
    // Apps oft das Netz, und die restlichen Läden würden nicht mehr antworten
    val view = LocalView.current
    DisposableEffect(vm.busy) {
        view.keepScreenOn = vm.busy
        onDispose { view.keepScreenOn = false }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                "Sucht für jeden Artikel der Bring!-Liste${listName.takeIf { it.isNotBlank() }?.let { " „$it“" } ?: ""} " +
                    "die Angebote bei Aligro, Migros, Aldi, Lidl, Denner, Otto's, Volg und Coop, lässt die Treffer von " +
                    (if (useApi) "Qwen" else "Claude") + " " +
                    "beurteilen und schreibt Laden, Produkt und Preis als Notiz zurück.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (useApi) {
            item {
                Button(
                    onClick = vm::optimizeAuto,
                    enabled = !vm.busy && apiConfigured,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Einkauf optimieren") }
                if (!apiConfigured) {
                    Text(
                        "Zuerst in den Einstellungen unter „LLM“ Serveradresse und Modell eintragen.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            item {
                Button(
                    onClick = vm::collect,
                    enabled = !vm.busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (session == null) "1. Preise sammeln" else "1. Preise neu sammeln") }
            }
        }

        if (session != null && !useApi) {
            item {
                Text(
                    "Stand: ${session.items.size} Artikel, ${session.items.sumOf { it.candidates.size }} Treffer " +
                        "(${session.createdAt.take(16).replace('T', ' ')})",
                    style = MaterialTheme.typography.bodySmall
                )
                val failed = session.items.count { it.failedShops.isNotEmpty() }
                if (failed > 0) {
                    OutlinedButton(
                        onClick = vm::retryFailed,
                        enabled = !vm.busy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Fehlgeschlagene nachladen ($failed Artikel)") }
                }
                Button(
                    onClick = { vm.shareIntent()?.let { context.startActivity(it) } },
                    enabled = !vm.busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("2. Anfrage an Claude teilen") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            vm.requestText()?.let { clipboard.setText(AnnotatedString(it)) }
                            vm.status = "Anfrage als Text kopiert."
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Als Text kopieren") }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(vm.promptText()))
                            vm.status = "Projektanweisung kopiert – im Cowork-Projekt als Anweisung einfügen."
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Anweisung kopieren") }
                }
                Button(
                    onClick = { vm.importReply(clipboard.getText()?.text.orEmpty()) },
                    enabled = !vm.busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("3. Antwort aus Zwischenablage einfügen") }
            }
        }

        if (vm.learnedTerms > 0) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Gelernte Suchbegriffe für ${vm.learnedTerms} Artikel",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = vm::clearSearchTerms, enabled = !vm.busy) { Text("Zurücksetzen") }
                }
            }
        }

        item {
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 4.dp))
            vm.progress?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            vm.status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }

        if (plan != null) {
            item { PlanSummary(plan, vm.travelEstimated) }
            if (vm.improvedItems > 0 && !useApi) {
                item {
                    OutlinedButton(
                        onClick = vm::collect,
                        enabled = !vm.busy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Mit besseren Suchbegriffen neu sammeln (${vm.improvedItems})") }
                }
            }
            plan.stops.forEachIndexed { i, shop ->
                val stopItems = plan.assignments.filter { it.purchase?.candidate?.shop == shop }
                item {
                    Text(
                        "${BringNote.stopMarker(i + 1)} ${shop.label} – CHF ${BringNote.chf(stopItems.sumOf { it.purchase!!.payNow })}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(stopItems, key = { "${shop.name}-${it.item.name}" }) { AssignmentRow(it) }
            }
            val missing = plan.assignments.filter { it.purchase == null }
            if (missing.isNotEmpty()) {
                item {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text("Ohne passenden Treffer (Notiz bleibt unverändert)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        missing.joinToString(", ") { m ->
                            m.item.name + (m.cheaperElsewhere?.let { " (nur ${it.candidate.shop.label})" } ?: "")
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            item {
                Button(
                    onClick = vm::writeToBring,
                    enabled = !vm.busy,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) { Text("4. In Bring! schreiben") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 16.dp)) {
                    TextButton(onClick = vm::reset) { Text("Verwerfen") }
                    TextButton(onClick = { vm.analysisIntent()?.let { context.startActivity(it) } }) {
                        Text("Analyse-Daten teilen")
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanSummary(plan: ShoppingPlan, estimated: Boolean) {
    Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Total CHF ${BringNote.chf(plan.payNow)}", style = MaterialTheme.typography.titleLarge)
            Text("Tour: Start → ${plan.stops.joinToString(" → ") { it.label }} → zurück")
            Text(
                "Fahrzeit ${plan.driveMinutes.roundToInt()} Min. + Einkaufen " +
                    "${(plan.totalMinutes - plan.driveMinutes).roundToInt()} Min. = ca. ${plan.totalMinutes.roundToInt()} Min." +
                    if (estimated) " (Fahrzeit geschätzt, Routendienst nicht erreichbar)" else ""
            )
            val best = plan.variants.firstOrNull()
            if (best != null && plan.variants.size > 1) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("Nächstbeste Varianten (Zeit zu CHF/h eingerechnet)", style = MaterialTheme.typography.labelMedium)
                plan.variants.drop(1).forEach { v ->
                    Text(
                        "${v.stops.joinToString(" + ") { it.label }}: CHF ${BringNote.chf(v.payNow)}, " +
                            "${v.totalMinutes.roundToInt()} Min." +
                            (if (v.missing > 0) ", ${v.missing} fehlen" else "") +
                            " → insgesamt CHF ${BringNote.chf(v.cost - best.cost)} schlechter",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (best != null && (plan.singleShops.isNotEmpty() || plan.shopsWithoutHits.isNotEmpty())) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("Einzelne Läden (gleiche Artikel wie in der Tour)", style = MaterialTheme.typography.labelMedium)
                plan.singleShops.forEach { c ->
                    val verdict = when {
                        c.saving > 0.005 -> "${c.shop.label} CHF ${BringNote.chf(c.saving)} günstiger"
                        c.saving < -0.005 -> "${c.shop.label} CHF ${BringNote.chf(-c.saving)} teurer"
                        else -> "gleich teuer"
                    }
                    Text(
                        "${c.shop.label}: ${c.items} von ${plan.findable} Artikeln CHF ${BringNote.chf(c.payHere)}, " +
                            "in der Tour CHF ${BringNote.chf(c.payInPlan)} → $verdict" +
                            (if (c.onlyHere > 0) "; dazu ${c.onlyHere} Artikel, die nur hier zu finden sind" else "") +
                            " · ${c.minutes.roundToInt()} Min. allein",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                plan.shopsWithoutHits.forEach { shop ->
                    Text("${shop.label}: keine passenden Treffer", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun AssignmentRow(a: Assignment) {
    val p = a.purchase ?: return
    Column(Modifier.fillMaxWidth()) {
        Text(a.item.name, fontWeight = FontWeight.SemiBold)
        Text(BringNote.describe(p), style = MaterialTheme.typography.bodySmall)
        a.cheaperElsewhere?.let { e ->
            Text(
                "Günstiger: ${e.candidate.shop.label} ${e.candidate.title}, CHF ${BringNote.chf(e.payNow)} – lohnt den Umweg nicht",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
        a.item.spec.original.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
