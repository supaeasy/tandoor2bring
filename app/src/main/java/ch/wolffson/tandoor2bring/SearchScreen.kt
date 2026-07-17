package ch.wolffson.tandoor2bring

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.DecimalFormat

private val servingsFormat = DecimalFormat("0.#")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val unlimited by FeatureGate.unlimited.collectAsState()
    val used by FeatureGate.used.collectAsState()
    val price by FeatureGate.price.collectAsState()
    val activity = LocalContext.current as? Activity

    if (vm.showPaywall) {
        AlertDialog(
            onDismissRequest = { vm.showPaywall = false },
            title = { Text("Gratis-Limit erreicht") },
            text = {
                Text(
                    "Die ${FeatureGate.FREE_LIMIT} kostenlosen Rezeptübertragungen sind aufgebraucht. " +
                        "Mit einem einmaligen Kauf${price?.let { " ($it)" } ?: ""} schaltest du " +
                        "unbegrenzte Übertragungen frei."
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.showPaywall = false
                    activity?.let { FeatureGate.launchPurchase(it) }
                }) { Text("Freischalten") }
            },
            dismissButton = {
                TextButton(onClick = { vm.showPaywall = false }) { Text("Später") }
            }
        )
    }

    PullToRefreshBox(
        isRefreshing = vm.refreshing,
        onRefresh = vm::refreshTandoorList,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
        item {
            OutlinedTextField(
                value = vm.query,
                onValueChange = vm::onQueryChange,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                label = { Text("Rezept suchen …") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true
            )
        }

        items(vm.suggestions, key = { "s${it.id}" }) { hit ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { vm.selectRecipe(hit) }
            ) {
                Text(
                    hit.name,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        if (vm.selected.isNotEmpty()) {
            item {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("Ausgewählte Rezepte", style = MaterialTheme.typography.titleMedium)
            }
            items(vm.selected, key = { "r${it.id}" }) { recipe ->
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            recipe.name,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        IconButton(onClick = { vm.changeServings(recipe, -1.0) }) {
                            Icon(Icons.Default.Remove, contentDescription = "Weniger Portionen")
                        }
                        Text(
                            servingsFormat.format(recipe.servings),
                            modifier = Modifier.width(32.dp),
                            textAlign = TextAlign.Center
                        )
                        IconButton(onClick = { vm.changeServings(recipe, 1.0) }) {
                            Icon(Icons.Default.Add, contentDescription = "Mehr Portionen")
                        }
                        IconButton(onClick = { vm.removeRecipe(recipe) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Entfernen")
                        }
                    }
                }
            }
        }

        if (vm.onTandoorList.isNotEmpty()) {
            item {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text(
                    "Auf der Tandoor-Einkaufsliste (${vm.onTandoorList.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            itemsIndexed(vm.onTandoorList) { i, entry ->
                val details = listOfNotNull(entry.qty, entry.recipe?.let { "für $it" })
                    .joinToString(" ")
                Text(
                    "•  ${entry.food}" + if (details.isNotBlank()) "  ($details)" else "",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        item {
            Spacer(Modifier.padding(2.dp))
            Button(
                onClick = vm::addSelectedToTandoor,
                enabled = !vm.busy && vm.selected.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("1. Rezepte auf Tandoor-Einkaufsliste setzen")
            }
            OutlinedButton(
                onClick = vm::syncToBring,
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("2. Zutaten zu Bring! übertragen + in Tandoor löschen")
            }
        }

        if (FeatureGate.enabled && !unlimited) {
            item {
                Text(
                    "Gratis-Übertragungen übrig: " +
                        "${(FeatureGate.FREE_LIMIT - used).coerceAtLeast(0)} von ${FeatureGate.FREE_LIMIT}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        item {
            if (vm.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 4.dp))
            }
            vm.status?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
        }
        }
    }
}
