package dev.appforge.manager.ui.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.appforge.manager.service.PatcherExecutionEngine
import dev.appforge.manager.util.ApkInstaller
import dev.appforge.manager.util.ApkSignatures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PatchExecutionScreen(
    context: Context,
    patchState: PatcherExecutionEngine.PatchState,
    appLabel: String,
    targetPackage: String,
    onDone: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var saveStatus by remember { mutableStateOf<String?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var signatureMismatch by remember { mutableStateOf(false) }

    // Keep the screen awake while patching so a long run (large APKs can take
    // several minutes) does not get interrupted by the screen turning off.
    val view = LocalView.current
    DisposableEffect(patchState) {
        val running = patchState is PatcherExecutionEngine.PatchState.Idle ||
            patchState is PatcherExecutionEngine.PatchState.Progress
        view.keepScreenOn = running
        onDispose {
            if (running) view.keepScreenOn = false
        }
    }

    // An installed build signed with another key cannot be updated in place.
    // Detect that before the user hits Install so the failure is explainable,
    // and re-check when they return from the system uninstaller.
    LaunchedEffect(patchState) {
        val completed = patchState as? PatcherExecutionEngine.PatchState.Completed
        if (completed != null) {
            signatureMismatch = withContext(Dispatchers.IO) {
                ApkSignatures.mismatch(context, targetPackage, completed.outputFile) == true
            }
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, patchState) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val completed = patchState as? PatcherExecutionEngine.PatchState.Completed
                if (completed != null) {
                    scope.launch {
                        signatureMismatch = withContext(Dispatchers.IO) {
                            ApkSignatures.mismatch(
                                context,
                                targetPackage,
                                completed.outputFile
                            ) == true
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // SAF picker: the user chooses any writable location (Downloads, Drive, …).
    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.android.package-archive"
        )
    ) { destination ->
        val output = (patchState as? PatcherExecutionEngine.PatchState.Completed)?.outputFile
        if (destination == null || output == null) return@rememberLauncherForActivityResult

        saving = true
        saveStatus = null
        saveError = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(destination)?.use { stream ->
                        output.inputStream().use { input -> input.copyTo(stream) }
                    } ?: error("Unable to open the selected location")
                }
            }.onSuccess {
                saveStatus = "Saved a copy of the patched APK."
            }.onFailure {
                saveError = it.message ?: "Could not save the APK"
            }
            saving = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        when (patchState) {
            is PatcherExecutionEngine.PatchState.Idle -> {
                Text("Initializing engine...")
            }

            is PatcherExecutionEngine.PatchState.Progress -> {
                Text(
                    text = "Patching $appLabel",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(24.dp))

                LinearProgressIndicator(
                    progress = patchState.percent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = patchState.stepName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = patchState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
            }

            is PatcherExecutionEngine.PatchState.Completed -> {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Success",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Patching Succeeded!",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Applied ${patchState.appliedCount} patches successfully.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                )

                if (patchState.failedPatches.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Not applied: ${patchState.failedPatches.joinToString()}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Those patches did not match this app build. " +
                            "The APK is still usable with the patches above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                    )
                }

                if (signatureMismatch) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Installed build uses a different signing key",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Android cannot update across signing keys. " +
                                    "Uninstall the existing $appLabel build, then install this APK.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    ApkInstaller.uninstallApk(context, targetPackage)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Uninstall existing build")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = {
                        ApkInstaller.installApk(context, patchState.outputFile, targetPackage)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text("Install Patched App")
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        saveError = null
                        saveStatus = null
                        saveLauncher.launch(patchState.outputFile.name)
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (saving) "Saving…" else "Save Patched APK")
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = saveStatus ?: saveError
                        ?: "Save a copy anywhere — Downloads, Drive, or another folder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        saveError != null -> MaterialTheme.colorScheme.error
                        saveStatus != null -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Return to Dashboard")
                }
            }

            is PatcherExecutionEngine.PatchState.Error -> {
                Icon(
                    imageVector = Icons.Default.Error,
                    contentDescription = "Error",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(64.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Patching Failed",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )

                Spacer(modifier = Modifier.height(12.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Text(
                        text = patchState.message,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Back to Dashboard")
                }
            }
        }
    }
}

