package dev.appforge.manager

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.appforge.manager.service.PatcherExecutionEngine
import dev.appforge.manager.ui.screens.DashboardScreen
import dev.appforge.manager.ui.screens.PatchExecutionScreen
import dev.appforge.manager.ui.screens.PatchSelectScreen
import dev.appforge.manager.ui.theme.AppForgeTheme
import dev.appforge.manager.ui.theme.ThemePreferences
import dev.appforge.patcher.patch.Patch
import kotlinx.coroutines.launch

sealed class Screen {
    object Dashboard : Screen()
    data class PatchSelect(val apkUri: Uri) : Screen()
    data class PatchExecution(val apkUri: Uri, val patches: List<Patch>) : Screen()
}

class MainActivity : ComponentActivity() {

    private lateinit var patcherEngine: PatcherExecutionEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        patcherEngine = PatcherExecutionEngine(this)

        setContent {
            // Theme choices are read once per process start; the picker UI (added
            // with the manager redesign) updates these through ThemePreferences.
            val accent = remember { ThemePreferences.accent(this) }
            val darkTheme = remember { ThemePreferences.isDark(this) }
            val dynamicColor = remember { ThemePreferences.isDynamic(this) }

            AppForgeTheme(
                accent = accent,
                darkTheme = darkTheme,
                dynamicColor = dynamicColor
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(
                        context = this,
                        engine = patcherEngine
                    )
                }
            }
        }
    }
}

@Composable
fun AppNavigation(
    context: android.content.Context,
    engine: PatcherExecutionEngine
) {
    var currentScreen by remember { mutableStateOf<Screen>(Screen.Dashboard) }
    val coroutineScope = rememberCoroutineScope()
    val patchState by engine.patchState.collectAsState()

    when (val screen = currentScreen) {
        is Screen.Dashboard -> {
            DashboardScreen(
                onApkSelected = { uri ->
                    currentScreen = Screen.PatchSelect(uri)
                }
            )
        }

        is Screen.PatchSelect -> {
            PatchSelectScreen(
                apkUri = screen.apkUri,
                onStartPatching = { selectedPatches ->
                    currentScreen = Screen.PatchExecution(screen.apkUri, selectedPatches)
                    coroutineScope.launch {
                        engine.executePatching(screen.apkUri, selectedPatches)
                    }
                },
                onCancel = {
                    currentScreen = Screen.Dashboard
                }
            )
        }

        is Screen.PatchExecution -> {
            PatchExecutionScreen(
                context = context,
                patchState = patchState,
                onDone = {
                    currentScreen = Screen.Dashboard
                }
            )
        }
    }
}

