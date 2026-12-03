package ch.wolffson.tandoor2bring

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.DecimalFormat

private val servingsFormat = DecimalFormat("0.#")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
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
                    label = { Text(stringResource(R.string.search_hint)) },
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
                    Text(stringResource(R.string.selected_recipes), style = MaterialTheme.typography.titleMedium)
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
                                Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.cd_fewer_servings))
                            }
                            Text(
                                servingsFormat.format(recipe.servings),
                                modifier = Modifier.width(32.dp),
                                textAlign = TextAlign.Center
                            )
                            IconButton(onClick = { vm.changeServings(recipe, 1.0) }) {
                                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_more_servings))
                            }
                            IconButton(onClick = { vm.removeRecipe(recipe) }) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.cd_remove))
                            }
                        }
                    }
                }
            }

            if (vm.onTandoorList.isNotEmpty()) {
                item {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text(
                        stringResource(R.string.tandoor_list_header, vm.onTandoorList.size),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(vm.onTandoorList) { entry ->
                    val recipe = entry.recipe?.let { stringResource(R.string.note_for_recipe, it) }
                    val details = listOfNotNull(entry.qty, recipe).joinToString(" ")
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
                    Text(stringResource(R.string.button_add_to_tandoor))
                }
                OutlinedButton(
                    onClick = vm::syncToBring,
                    enabled = !vm.busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.button_sync))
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
