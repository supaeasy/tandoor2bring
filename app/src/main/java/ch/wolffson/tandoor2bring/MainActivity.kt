package ch.wolffson.tandoor2bring

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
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
    var showSettings by remember { mutableStateOf(false) }

    // Beim ersten Start direkt die Einstellungen öffnen
    LaunchedEffect(vm.settingsLoaded) {
        if (vm.settingsLoaded && !vm.settings.tandoorConfigured) showSettings = true
    }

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
                title = { Text(if (showSettings) "Einstellungen" else "Tandoor → Bring!") },
                navigationIcon = {
                    if (showSettings) {
                        IconButton(onClick = { showSettings = false }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Zurück")
                        }
                    }
                },
                actions = {
                    if (!showSettings) {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Einstellungen")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (showSettings) {
            SettingsScreen(vm, Modifier.padding(padding)) { showSettings = false }
        } else {
            SearchScreen(vm, Modifier.padding(padding))
        }
    }
}
