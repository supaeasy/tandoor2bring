package ch.wolffson.tandoor2bring

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(vm: MainViewModel, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val s = vm.settings
    var tandoorUrl by remember(vm.settingsLoaded) { mutableStateOf(s.tandoorUrl) }
    var tandoorToken by remember(vm.settingsLoaded) { mutableStateOf(s.tandoorToken) }
    var bringEmail by remember(vm.settingsLoaded) { mutableStateOf(s.bringEmail) }
    var bringPassword by remember(vm.settingsLoaded) { mutableStateOf(s.bringPassword) }

    fun current() = s.copy(
        tandoorUrl = tandoorUrl,
        tandoorToken = tandoorToken,
        bringEmail = bringEmail,
        bringPassword = bringPassword
    )

    // Ein Sprachwechsel startet die Activity neu; danach zeigt die Liste die neue Auswahl
    val currentLanguage = AppLanguages.current()
    val languages = listOf("" to stringResource(R.string.settings_language_system)) + AppLanguages.supported

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                stringResource(R.string.settings_language),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        items(languages, key = { "lang-${it.first}" }) { (tag, name) ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { AppLanguages.set(tag) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = currentLanguage == tag, onClick = { AppLanguages.set(tag) })
                Text(name)
            }
        }

        item {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text("Tandoor", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = tandoorUrl,
                onValueChange = { tandoorUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.settings_tandoor_url)) },
                singleLine = true
            )
            OutlinedTextField(
                value = tandoorToken,
                onValueChange = { tandoorToken = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.settings_tandoor_token)) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true
            )
            Text(
                stringResource(R.string.settings_tandoor_token_help),
                style = MaterialTheme.typography.bodySmall
            )
        }

        item {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text("Bring!", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = bringEmail,
                onValueChange = { bringEmail = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.settings_bring_email)) },
                singleLine = true
            )
            OutlinedTextField(
                value = bringPassword,
                onValueChange = { bringPassword = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.settings_bring_password)) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true
            )
            OutlinedButton(
                onClick = { vm.loadBringLists(bringEmail, bringPassword) },
                enabled = !vm.busy && bringEmail.isNotBlank() && bringPassword.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.settings_bring_test))
            }
        }

        if (vm.bringLists.isNotEmpty()) {
            item { Text(stringResource(R.string.settings_target_list), style = MaterialTheme.typography.titleSmall) }
            items(vm.bringLists, key = { it.uuid }) { list ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { vm.selectBringList(list) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = s.bringListUuid == list.uuid,
                        onClick = { vm.selectBringList(list) }
                    )
                    Text(list.name)
                }
            }
        } else if (s.bringListName.isNotBlank()) {
            item {
                Text(
                    stringResource(R.string.settings_target_list_value, s.bringListName),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        item {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text(stringResource(R.string.settings_share_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_share_help),
                style = MaterialTheme.typography.bodySmall
            )
            val context = LocalContext.current
            val clipboard = LocalClipboardManager.current
            OutlinedButton(
                onClick = {
                    val code = SettingsCodec.encode(current())
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.settings_share_message, code))
                    }
                    context.startActivity(
                        Intent.createChooser(send, context.getString(R.string.settings_share_chooser))
                    )
                },
                enabled = tandoorUrl.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.settings_export))
            }
            OutlinedButton(
                onClick = {
                    val decoded = SettingsCodec.decode(clipboard.getText()?.text.orEmpty())
                    if (decoded == null) {
                        vm.showMessage(R.string.status_import_invalid)
                    } else {
                        tandoorUrl = decoded.tandoorUrl
                        tandoorToken = decoded.tandoorToken
                        bringEmail = decoded.bringEmail
                        bringPassword = decoded.bringPassword
                        vm.saveSettings(decoded, R.string.status_import_ok)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.settings_import))
            }
        }

        item {
            Button(
                onClick = {
                    vm.saveSettings(current())
                    onDone()
                },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                Text(stringResource(R.string.settings_save))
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
