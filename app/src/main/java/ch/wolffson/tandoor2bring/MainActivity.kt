package ch.wolffson.tandoor2bring

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel

private enum class Screen { SEARCH, SETTINGS, OPTIMIZE }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TandoorTheme {
                App(viewModel())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: MainViewModel) {
    var screen by remember { mutableStateOf(Screen.SEARCH) }

    // Beim ersten Start direkt die Einstellungen öffnen
    LaunchedEffect(vm.settingsLoaded) {
        if (vm.settingsLoaded && !vm.settings.tandoorConfigured) screen = Screen.SETTINGS
    }
    BackHandler(enabled = screen != Screen.SEARCH) { screen = Screen.SEARCH }

    Scaffold(
        topBar = {
            TopAppBar(
                // Sandbeige wie die Tandoor-Navigationsleiste
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TandoorSand,
                    titleContentColor = TandoorDark,
                    navigationIconContentColor = TandoorDark,
                    actionIconContentColor = TandoorDark
                ),
                title = {
                    Text(
                        when (screen) {
                            Screen.SEARCH -> "Tandoor → Bring!"
                            Screen.SETTINGS -> "Einstellungen"
                            Screen.OPTIMIZE -> "Einkauf optimieren"
                        }
                    )
                },
                navigationIcon = {
                    if (screen != Screen.SEARCH) {
                        IconButton(onClick = { screen = Screen.SEARCH }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Zurück")
                        }
                    }
                },
                actions = {
                    if (screen == Screen.SEARCH) {
                        if (ShopOptimizerGate.enabled) {
                            IconButton(onClick = { screen = Screen.OPTIMIZE }) {
                                Icon(Icons.Default.ShoppingCart, contentDescription = "Einkauf optimieren")
                            }
                        }
                        IconButton(onClick = { screen = Screen.SETTINGS }) {
                            Icon(Icons.Default.Settings, contentDescription = "Einstellungen")
                        }
                    }
                }
            )
        }
    ) { padding ->
        when (screen) {
            Screen.SETTINGS -> SettingsScreen(vm, Modifier.padding(padding)) { screen = Screen.SEARCH }
            Screen.OPTIMIZE -> OptimizeScreen(
                viewModel(),
                vm.settings.bringListName,
                useApi = vm.settings.llmUseApi,
                apiConfigured = vm.settings.llmApiConfigured,
                modifier = Modifier.padding(padding)
            )
            Screen.SEARCH -> SearchScreen(vm, Modifier.padding(padding))
        }
    }
}
