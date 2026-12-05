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
import dev.appforge.manager.ui.screens.ApkBrowserScreen
import dev.appforge.manager.ui.screens.DashboardScreen
import dev.appforge.manager.ui.screens.PatchExecutionScreen
import dev.appforge.manager.ui.screens.PatchSelectScreen
import dev.appforge.manager.ui.theme.AccentPalette
import dev.appforge.manager.ui.theme.AppForgeTheme
import dev.appforge.manager.ui.theme.ThemePreferences
import dev.appforge.patcher.patch.Patch
import kotlinx.coroutines.launch

sealed class Screen {
    object Dashboard : Screen()
    data class PatchSelect(val apkUri: Uri) : Screen()
    data class PatchExecution(val apkUri: Uri, val patches: List<Patch>) : Screen()
    data class ApkBrowser(val version: String?, val hasOverride: Boolean) : Screen()
}

class MainActivity : ComponentActivity() {

    private lateinit var patcherEngine: PatcherExecutionEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        patcherEngine = PatcherExecutionEngine(this)

        setContent {
            val activity = this

            var accent by remember { mutableStateOf(ThemePreferences.accent(activity)) }
            var darkTheme by remember { mutableStateOf(ThemePreferences.isDark(activity)) }
            var dynamicColor by remember { mutableStateOf(ThemePreferences.isDynamic(activity)) }
            val supportsDynamicColor = ThemePreferences.supportsDynamic()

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
                        context = activity,
                        engine = patcherEngine,
                        initialApkUri = intent?.data,
                        accent = accent,
                        darkTheme = darkTheme,
                        dynamicColor = dynamicColor,
                        supportsDynamicColor = supportsDynamicColor,
                        onAccentChange = { palette ->
                            accent = palette
                            ThemePreferences.setAccent(activity, palette)
                        },
                        onDarkChange = { dark ->
                            darkTheme = dark
                            ThemePreferences.setDark(activity, dark)
                        },
                        onDynamicChange = { enabled ->
                            dynamicColor = enabled
                            ThemePreferences.setDynamic(activity, enabled)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AppNavigation(
    context: android.content.Context,
    engine: PatcherExecutionEngine,
    initialApkUri: Uri?,
    accent: AccentPalette,
    darkTheme: Boolean,
    dynamicColor: Boolean,
    supportsDynamicColor: Boolean,
    onAccentChange: (AccentPalette) -> Unit,
    onDarkChange: (Boolean) -> Unit,
    onDynamicChange: (Boolean) -> Unit
) {
    var currentScreen by remember {
        mutableStateOf<Screen>(
            if (initialApkUri != null) Screen.PatchSelect(initialApkUri) else Screen.Dashboard
        )
    }
    val coroutineScope = rememberCoroutineScope()
    val patchState by engine.patchState.collectAsState()

    when (val screen = currentScreen) {
        is Screen.Dashboard -> {
            DashboardScreen(
                onApkSelected = { uri ->
                    currentScreen = Screen.PatchSelect(uri)
                },
                onBrowseApkMirror = { version, hasOverride ->
                    currentScreen = Screen.ApkBrowser(version, hasOverride)
                },
                accent = accent,
                darkTheme = darkTheme,
                dynamicColor = dynamicColor,
                supportsDynamicColor = supportsDynamicColor,
                onAccentChange = onAccentChange,
                onDarkChange = onDarkChange,
                onDynamicChange = onDynamicChange
            )
        }

        is Screen.ApkBrowser -> {
            ApkBrowserScreen(
                version = screen.version,
                hasOverride = screen.hasOverride,
                onCancel = { currentScreen = Screen.Dashboard },
                onFileReady = { uri -> currentScreen = Screen.PatchSelect(uri) }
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
