package dev.appforge.manager.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.appforge.manager.diagnostics.DiagnosticsLog
import dev.appforge.manager.source.ApkSourceRepository
import dev.appforge.manager.source.DeviceTarget
import dev.appforge.manager.source.SourceApkStore
import dev.appforge.manager.source.SourcePreferences
import dev.appforge.manager.source.TargetVersionPreferences
import dev.appforge.manager.update.UpdateChecker
import dev.appforge.manager.update.UpdateInfo
import dev.appforge.manager.ui.theme.AccentPalette
import dev.appforge.manager.util.ApkInstaller
import dev.appforge.manager.patch.PatchBundleUpdater
import dev.appforge.manager.patch.PatchRepository
import dev.appforge.patches.youtube.YouTubePatches
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun DashboardScreen(
    onApkSelected: (Uri) -> Unit,
    onBrowseApkMirror: (String?, Boolean) -> Unit,
    accent: AccentPalette,
    darkTheme: Boolean,
    dynamicColor: Boolean,
    supportsDynamicColor: Boolean,
    onAccentChange: (AccentPalette) -> Unit,
    onDarkChange: (Boolean) -> Unit,
    onDynamicChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Target YouTube version: recommended by the patches, but user-overridable
    // because Google blocks old clients and the device also limits what runs.
    var targetVersion by remember { mutableStateOf(TargetVersionPreferences.target(context)) }
    var hasVersionOverride by remember {
        mutableStateOf(TargetVersionPreferences.hasOverride(context))
    }
    var showVersionDialog by remember { mutableStateOf(false) }
    var versionInput by remember { mutableStateOf(targetVersion) }

    // A source APK stays on disk after a failed run so it can be reused.
    var savedSource by remember { mutableStateOf(SourceApkStore.last(context)) }
    var keepSourceApk by remember { mutableStateOf(SourcePreferences.keepAfterPatch(context)) }

    // In-app updates
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var patchBundleVersion by remember { mutableStateOf(PatchRepository.bundleVersion()) }
    var checkingPatches by remember { mutableStateOf(false) }
    var patchUpdateStatus by remember { mutableStateOf<String?>(null) }
    var patchUpdateFailed by remember { mutableStateOf(false) }

    // Opt-in diagnostics
    var diagEnabled by remember { mutableStateOf(DiagnosticsLog.isEnabled(context)) }
    var diagNotifGranted by remember {
        mutableStateOf(
            NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
        )
    }
    var diagSize by remember { mutableStateOf(DiagnosticsLog.file(context).length()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                diagEnabled = DiagnosticsLog.isEnabled(context)
                diagNotifGranted = NotificationManagerCompat
                    .getEnabledListenerPackages(context)
                    .contains(context.packageName)
                diagSize = DiagnosticsLog.file(context).length()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun checkPatchUpdates(manual: Boolean) {
        if (checkingPatches) return
        checkingPatches = true
        if (manual) patchUpdateStatus = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                PatchBundleUpdater.checkForUpdate(context)
            }
            when (result) {
                is PatchBundleUpdater.Result.Updated -> {
                    withContext(Dispatchers.IO) { PatchRepository.refresh(context) }
                    patchBundleVersion = PatchRepository.bundleVersion()
                    patchUpdateStatus = "Patches updated to ${result.version}"
                    patchUpdateFailed = false
                    DiagnosticsLog.log(context, "PATCH", "bundle updated to ${result.version}")
                }
                is PatchBundleUpdater.Result.UpToDate -> {
                    patchUpdateStatus = "Patches are up to date"
                    patchUpdateFailed = false
                    DiagnosticsLog.log(context, "PATCH", "bundle up to date: ${result.version}")
                }
                is PatchBundleUpdater.Result.Failed -> {
                    DiagnosticsLog.log(context, "PATCH", "bundle update failed: ${result.reason}")
                    if (manual) {
                        patchUpdateStatus = result.reason
                        patchUpdateFailed = true
                    }
                }
            }
            checkingPatches = false
        }
    }

    LaunchedEffect(Unit) { update = UpdateChecker.check(context) }
    LaunchedEffect(Unit) { checkPatchUpdates(manual = false) }

    // Direct-URL download dialog
    var showUrlDialog by remember { mutableStateOf(false) }
    var urlText by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf<String?>(null) }
    var urlDownloading by remember { mutableStateOf(false) }
    var urlProgress by remember { mutableStateOf<Int?>(null) }

    val apkFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { onApkSelected(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "AppForge",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Personal Mobile Patcher Engine",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        )

        // ── App update banner ────────────────────────────────────────
        update?.let { info ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Update available — v${info.version}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "A newer signed build of AppForge is available.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (downloadingUpdate) return@Button
                            downloadingUpdate = true
                            scope.launch {
                                val file = UpdateChecker.download(context, info)
                                downloadingUpdate = false
                                if (file != null) {
                                    runCatching {
                                        ApkInstaller.installApk(context, file, context.packageName)
                                    }
                                }
                            }
                        },
                        enabled = !downloadingUpdate
                    ) {
                        Text(if (downloadingUpdate) "Downloading…" else "Download & Install")
                    }
                }
            }
        }

        // ── Patch updates ────────────────────────────────────────
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Patch updates",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Installed bundle: " +
                        (patchBundleVersion ?: "built-in (no downloaded bundle)"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                patchUpdateStatus?.let { status ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (patchUpdateFailed) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { checkPatchUpdates(manual = true) },
                    enabled = !checkingPatches,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (checkingPatches) "Checking…" else "Check for patch updates")
                }
            }
        }

        // ── Diagnostic logs (opt-in) ────────────────────────────────
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Diagnostic logs",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Capture diagnostic logs", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Off by default. When on, records patch results, device/app " +
                                "versions and posted notifications for troubleshooting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                    Switch(
                        checked = diagEnabled,
                        onCheckedChange = { enabled ->
                            DiagnosticsLog.setEnabled(context, enabled)
                            diagEnabled = enabled
                            diagSize = DiagnosticsLog.file(context).length()
                        }
                    )
                }
                if (diagEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (diagNotifGranted) {
                            "Notification access: granted"
                        } else {
                            "Notification access: not granted. Grant it to record which app " +
                                "posts each notification."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (diagNotifGranted) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    if (!diagNotifGranted) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Allow notification access")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Log size: ${diagSize / 1024} KB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val file = DiagnosticsLog.file(context)
                                if (!file.isFile || file.length() == 0L) return@Button
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file
                                )
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_SUBJECT, "AppForge diagnostics log")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(
                                    Intent.createChooser(send, "Share diagnostics log")
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                            enabled = diagSize > 0L,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Share log")
                        }
                        OutlinedButton(
                            onClick = {
                                DiagnosticsLog.clear(context)
                                diagSize = DiagnosticsLog.file(context).length()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear")
                        }
                    }
                }
            }
        }

        // ── Theme ────────────────────────────────────────────────────
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Theme",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Material You is only offered on Android 12+ (API 31); on older
                // devices the option is hidden entirely instead of crashing.
                if (supportsDynamicColor) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Material You", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Wallpaper colours (Android 12+)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                        }
                        Switch(checked = dynamicColor, onCheckedChange = onDynamicChange)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (!dynamicColor) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AccentPalette.entries.forEach { palette ->
                            val selected = palette == accent
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(palette.primary)
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable { onAccentChange(palette) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Dark mode",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = darkTheme, onCheckedChange = onDarkChange)
                }
            }
        }

        // ── APK source ───────────────────────────────────────────────
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "YouTube",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "YouTube",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = YouTubePatches.PACKAGE_NAME,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Target version: $targetVersion",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Device: ${DeviceTarget.deviceSummary()} — " +
                                (if (hasVersionOverride) "custom version"
                                 else "auto-selected for your Android version"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    TextButton(
                        onClick = {
                            versionInput = targetVersion
                            showVersionDialog = true
                        }
                    ) {
                        Text("Change")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { apkFilePicker.launch("application/vnd.android.package-archive") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Select APK from storage")
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { onBrowseApkMirror(targetVersion, hasVersionOverride) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Download from APKMirror")
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { showUrlDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Link, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Download from URL")
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Keep source APK", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Saved builds stay after a failure. Enable to keep them " +
                                "after a successful patch too.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                    Switch(
                        checked = keepSourceApk,
                        onCheckedChange = { keep ->
                            keepSourceApk = keep
                            SourcePreferences.setKeepAfterPatch(context, keep)
                        }
                    )
                }
            }
        }

        // ── Saved source APK ────────────────────────────────────────
        savedSource?.let { source ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Saved APK",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${source.label} ${source.versionName ?: ""} — " +
                            "${formatMegabytes(source.file.length())} kept for retries",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApkSelected(SourceApkStore.uri(context, source)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Use saved APK")
                        }
                        OutlinedButton(
                            onClick = {
                                SourceApkStore.remove(context, source)
                                savedSource = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Remove")
                        }
                    }
                }
            }
        }

        // ── Instructions ─────────────────────────────────────────────
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "How it works",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "1. Pick an APK — YouTube or another supported app. AppForge " +
                        "detects the package and shows that app's patches.\n" +
                        "2. Choose patches and whether to install alongside the original.\n" +
                        "3. Install the result; the original app stays untouched." +
                        "\n\nSupported apps: " +
                        PatchRepository.supportedApps().joinToString { it.second } +
                        ".\nPatch bundle: " + (patchBundleVersion ?: "built-in") + ".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
        }
    }

    // ── Target version dialog ────────────────────────────────────────
    if (showVersionDialog) {
        AlertDialog(
            onDismissRequest = { showVersionDialog = false },
            title = { Text("Target YouTube version") },
            text = {
                Column {
                    OutlinedTextField(
                        value = versionInput,
                        onValueChange = { versionInput = it },
                        label = { Text("e.g. 21.47.483") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "The newest build on APKMirror may already be newer. " +
                            "Google blocks very old versions from signing in.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val value = versionInput.trim()
                        if (value.isNotEmpty()) {
                            targetVersion = value
                            hasVersionOverride = true
                            TargetVersionPreferences.setTarget(context, value)
                        }
                        showVersionDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        TargetVersionPreferences.reset(context)
                        targetVersion = TargetVersionPreferences.target(context)
                        hasVersionOverride = false
                        showVersionDialog = false
                    }
                ) { Text("Use recommended") }
            }
        )
    }

    // ── Direct URL dialog ────────────────────────────────────────────
    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!urlDownloading) {
                    showUrlDialog = false
                    urlError = null
                }
            },
            title = {
                Text(if (urlDownloading) "Preparing APK…" else "Download from URL")
            },
            text = {
                Column {
                    if (urlDownloading) {
                        val value = urlProgress
                        if (value != null) {
                            LinearProgressIndicator(
                                progress = { value / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = value?.let { "$it%" } ?: "Downloading…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        OutlinedTextField(
                            value = urlText,
                            onValueChange = {
                                urlText = it
                                urlError = null
                            },
                            label = { Text("Direct APK or .apkm link") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        urlError?.let { message ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (!urlDownloading) {
                    TextButton(
                        onClick = {
                            val url = urlText.trim()
                            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                                urlError = "Enter a direct http(s) link"
                                return@TextButton
                            }
                            urlDownloading = true
                            urlError = null
                            scope.launch {
                                try {
                                    val uri = ApkSourceRepository.fetch(context, url) { urlProgress = it }
                                    showUrlDialog = false
                                    urlText = ""
                                    onApkSelected(uri)
                                } catch (e: Exception) {
                                    urlError = e.message ?: "Download failed"
                                } finally {
                                    urlDownloading = false
                                    urlProgress = null
                                }
                            }
                        }
                    ) { Text("Download") }
                }
            },
            dismissButton = {
                if (!urlDownloading) {
                    TextButton(onClick = { showUrlDialog = false }) { Text("Cancel") }
                }
            }
        )
    }
}

/** Formats a byte count as megabytes for display. */
private fun formatMegabytes(bytes: Long): String =
    String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
