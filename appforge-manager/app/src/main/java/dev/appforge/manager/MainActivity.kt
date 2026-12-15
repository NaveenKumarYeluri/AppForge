package dev.appforge.manager

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.appforge.manager.patch.PatchRepository
import dev.appforge.manager.service.PatcherExecutionEngine
import dev.appforge.manager.source.SourceApkStore
import dev.appforge.manager.ui.screens.ApkBrowserScreen
import dev.appforge.manager.ui.screens.DashboardScreen
import dev.appforge.manager.ui.screens.PatchExecutionScreen
import dev.appforge.manager.ui.screens.PatchSelectScreen
import dev.appforge.manager.ui.screens.PreparingScreen
import dev.appforge.manager.ui.theme.AccentPalette
import dev.appforge.manager.ui.theme.AppForgeTheme
import dev.appforge.manager.ui.theme.ThemePreferences
import dev.appforge.manager.util.AppBranding
import dev.appforge.patcher.patch.Patch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class Screen {
    object Dashboard : Screen()
    object Preparing : Screen()
    data class PatchSelect(val source: SourceApkStore.SourceApk) : Screen()
    data class PatchExecution(
        val source: SourceApkStore.SourceApk,
        val patches: List<Patch>,
        val packageSuffix: String?,
        val branding: AppBranding.Options
    ) : Screen()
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
    var currentScreen by remember { mutableStateOf<Screen>(Screen.Dashboard) }
    val coroutineScope = rememberCoroutineScope()
    val patchState by engine.patchState.collectAsState()

    // Copy + inspect the APK off the main thread, then show the patches for the
    // detected app. Doing this up front means the picker can use app-specific
    // bundles instead of assuming YouTube.
    fun openApk(uri: Uri) {
        if (currentScreen is Screen.Preparing) return
        currentScreen = Screen.Preparing
        coroutineScope.launch {
            runCatching {
                val imported = withContext(Dispatchers.IO) {
                    SourceApkStore.import(context, uri)
                }
                // Make sure the newest verified bundle is active before showing patches.
                withContext(Dispatchers.IO) { PatchRepository.refresh(context) }
                imported
            }.onSuccess { source ->
                currentScreen = Screen.PatchSelect(source)
            }.onFailure { error ->
                Toast.makeText(
                    context,
                    error.message ?: "Could not read the selected APK",
                    Toast.LENGTH_LONG
                ).show()
                currentScreen = Screen.Dashboard
            }
        }
    }

    // Opening the activity with an APK URI (share/open-with) starts the same flow.
    LaunchedEffect(initialApkUri) {
        if (initialApkUri != null && currentScreen is Screen.Dashboard) {
            openApk(initialApkUri)
        }
    }

    when (val screen = currentScreen) {
        is Screen.Dashboard -> {
            DashboardScreen(
                onApkSelected = { uri -> openApk(uri) },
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

        is Screen.Preparing -> {
            PreparingScreen()
        }

        is Screen.ApkBrowser -> {
            ApkBrowserScreen(
                version = screen.version,
                hasOverride = screen.hasOverride,
                onCancel = { currentScreen = Screen.Dashboard },
                onFileReady = { uri -> openApk(uri) }
            )
        }

        is Screen.PatchSelect -> {
            PatchSelectScreen(
                source = screen.source,
                onStartPatching = { selectedPatches, packageSuffix, branding ->
                    currentScreen = Screen.PatchExecution(
                        source = screen.source,
                        patches = selectedPatches,
                        packageSuffix = packageSuffix,
                        branding = branding
                    )
                    coroutineScope.launch {
                        engine.executePatching(
                            screen.source,
                            selectedPatches,
                            packageSuffix,
                            branding
                        )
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
                appLabel = screen.source.label,
                targetPackage = screen.source.packageName + (screen.packageSuffix ?: ""),
                onDone = {
                    currentScreen = Screen.Dashboard
                }
            )
        }
    }
}
