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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ch.wolffson.tandoor2bring.shop.Shop

@Composable
fun SettingsScreen(vm: MainViewModel, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val s = vm.settings
    var tandoorUrl by remember(vm.settingsLoaded) { mutableStateOf(s.tandoorUrl) }
    var tandoorToken by remember(vm.settingsLoaded) { mutableStateOf(s.tandoorToken) }
    var bringEmail by remember(vm.settingsLoaded) { mutableStateOf(s.bringEmail) }
    var bringPassword by remember(vm.settingsLoaded) { mutableStateOf(s.bringPassword) }
    var homeAddress by remember(vm.settingsLoaded) { mutableStateOf(s.home.address) }
    var shopAddresses by remember(vm.settingsLoaded) { mutableStateOf(s.shopPlaces.mapValues { it.value.address }) }
    var chfPerHour by remember(vm.settingsLoaded) { mutableStateOf(number(s.chfPerHour)) }
    var meatBonus by remember(vm.settingsLoaded) { mutableStateOf(number(s.aligroMeatBonusPercent)) }
    var stopMinutes by remember(vm.settingsLoaded) { mutableStateOf(number(s.stopMinutes)) }
    var aligroStopMinutes by remember(vm.settingsLoaded) { mutableStateOf(number(s.aligroStopMinutes)) }
    var llmUseApi by remember(vm.settingsLoaded) { mutableStateOf(s.llmUseApi) }
    var llmBaseUrl by remember(vm.settingsLoaded) { mutableStateOf(s.llmBaseUrl) }
    var llmApiKey by remember(vm.settingsLoaded) { mutableStateOf(s.llmApiKey) }
    var llmModel by remember(vm.settingsLoaded) { mutableStateOf(s.llmModel) }

    fun current() = s.copy(
        tandoorUrl = tandoorUrl,
        tandoorToken = tandoorToken,
        bringEmail = bringEmail,
        bringPassword = bringPassword,
        // Adressen werden beim Speichern in Koordinaten umgerechnet (MainViewModel.saveSettings)
        home = s.home.copy(address = homeAddress),
        shopPlaces = s.shopPlaces.mapValues { (shop, place) -> place.copy(address = shopAddresses[shop] ?: place.address) },
        chfPerHour = chfPerHour.toDoubleOrNull() ?: s.chfPerHour,
        aligroMeatBonusPercent = meatBonus.toDoubleOrNull() ?: s.aligroMeatBonusPercent,
        stopMinutes = stopMinutes.toDoubleOrNull() ?: s.stopMinutes,
        aligroStopMinutes = aligroStopMinutes.toDoubleOrNull() ?: s.aligroStopMinutes,
        llmUseApi = llmUseApi,
        llmBaseUrl = llmBaseUrl,
        llmApiKey = llmApiKey,
        llmModel = llmModel
    )

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                "Tandoor",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
            OutlinedTextField(
                value = tandoorUrl,
                onValueChange = { tandoorUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Tandoor-URL (z. B. https://rezepte.example.com)") },
                singleLine = true
            )
            OutlinedTextField(
                value = tandoorToken,
                onValueChange = { tandoorToken = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("API-Token (Scope: read write)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true
            )
            Text(
                "Token in Tandoor unter Einstellungen → API erstellen. " +
                    "Es braucht Schreibrechte, damit die App die Einkaufsliste füllen und leeren kann.",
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
                label = { Text("Bring!-E-Mail") },
                singleLine = true
            )
            OutlinedTextField(
                value = bringPassword,
                onValueChange = { bringPassword = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Bring!-Passwort") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true
            )
            OutlinedButton(
                onClick = { vm.loadBringLists(bringEmail, bringPassword) },
                enabled = !vm.busy && bringEmail.isNotBlank() && bringPassword.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Bring!-Login testen & Listen laden")
            }
        }

        if (vm.bringLists.isNotEmpty()) {
            item { Text("Ziel-Liste", style = MaterialTheme.typography.titleSmall) }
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
                    "Ziel-Liste: ${s.bringListName}",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        item {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text("Zugangsdaten teilen", style = MaterialTheme.typography.titleMedium)
            Text(
                "Zum schnellen Einrichten auf weiteren Geräten. Achtung: Der Code enthält " +
                    "Token und Passwort – nur an Familienmitglieder senden.",
                style = MaterialTheme.typography.bodySmall
            )
            val context = LocalContext.current
            val clipboard = LocalClipboardManager.current
            OutlinedButton(
                onClick = {
                    val code = SettingsCodec.encode(current())
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "Tandoor2Bring-Zugangsdaten – in der App unter Einstellungen " +
                                "→ „Aus Zwischenablage importieren“ einfügen:\n$code"
                        )
                    }
                    context.startActivity(Intent.createChooser(send, "Zugangsdaten senden"))
                },
                enabled = tandoorUrl.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Exportieren & senden")
            }
            OutlinedButton(
                onClick = {
                    val decoded = SettingsCodec.decode(clipboard.getText()?.text.orEmpty())
                    if (decoded == null) {
                        vm.status = "Kein gültiger Zugangsdaten-Code in der Zwischenablage."
                    } else {
                        tandoorUrl = decoded.tandoorUrl
                        tandoorToken = decoded.tandoorToken
                        bringEmail = decoded.bringEmail
                        bringPassword = decoded.bringPassword
                        // Nur Zugangsdaten übernehmen, Optimierer-Einstellungen bleiben
                        vm.saveSettings(
                            s.copy(
                                tandoorUrl = decoded.tandoorUrl,
                                tandoorToken = decoded.tandoorToken,
                                bringEmail = decoded.bringEmail,
                                bringPassword = decoded.bringPassword,
                                bringListUuid = decoded.bringListUuid,
                                bringListName = decoded.bringListName
                            )
                        )
                        vm.status = "Zugangsdaten importiert und gespeichert."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Aus Zwischenablage importieren")
            }
        }

        if (ShopOptimizerGate.enabled) {
            item {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("Einkaufs-Optimierer", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Startort und Filialen für die Fahrzeiten. Geänderte Adressen werden beim " +
                        "Speichern über OpenStreetMap gesucht.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = homeAddress,
                    onValueChange = { homeAddress = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Startort") },
                    singleLine = true
                )
                Shop.entries.forEach { shop ->
                    OutlinedTextField(
                        value = shopAddresses[shop].orEmpty(),
                        onValueChange = { shopAddresses = shopAddresses + (shop to it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Filiale ${shop.label}") },
                        singleLine = true
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(chfPerHour, { chfPerHour = it }, "Zeitwert CHF/h", Modifier.weight(1f))
                    NumberField(meatBonus, { meatBonus = it }, "Aligro-Fleisch-Bonus %", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(stopMinutes, { stopMinutes = it }, "Min. pro Laden", Modifier.weight(1f))
                    NumberField(aligroStopMinutes, { aligroStopMinutes = it }, "Min. bei Aligro", Modifier.weight(1f))
                }
                Text(
                    "Ein zusätzlicher Laden lohnt sich nur, wenn er mehr spart, als Fahrt und Einkauf " +
                        "zum Zeitwert kosten. Der Fleisch-Bonus bevorzugt Aligro bei Fleisch.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (ShopOptimizerGate.enabled) {
            item {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("LLM (beurteilt die Treffer)", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { llmUseApi = true },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = llmUseApi, onClick = { llmUseApi = true })
                    Text("Eigener Server (z. B. Qwen), automatisch")
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { llmUseApi = false },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = !llmUseApi, onClick = { llmUseApi = false })
                    Text("Claude Cowork, manuell teilen und einfügen")
                }
                if (llmUseApi) {
                    OutlinedTextField(
                        value = llmBaseUrl,
                        onValueChange = { llmBaseUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Server-Adresse (z. B. http://192.168.1.20:8000/v1)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = llmApiKey,
                        onValueChange = { llmApiKey = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("API-Key (leer lassen, falls keiner nötig)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = llmModel,
                        onValueChange = { llmModel = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Modell") },
                        singleLine = true
                    )
                    OutlinedButton(
                        onClick = { vm.loadLlmModels(llmBaseUrl, llmApiKey) },
                        enabled = !vm.busy && llmBaseUrl.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Verbindung testen & Modelle laden") }
                    vm.llmModels.forEach { m ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { llmModel = m },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = llmModel == m, onClick = { llmModel = m })
                            Text(m, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text(
                        "Jeder Server mit OpenAI-kompatibler Schnittstelle (vLLM, Ollama, LM Studio …). " +
                            "Der Key wird verschlüsselt auf dem Gerät gespeichert.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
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
                Text("Speichern")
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

private fun number(d: Double): String = if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    )
}
