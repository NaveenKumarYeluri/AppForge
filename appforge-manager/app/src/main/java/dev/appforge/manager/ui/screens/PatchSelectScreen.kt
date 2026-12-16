package dev.appforge.manager.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.appforge.manager.patch.PatchRepository
import dev.appforge.manager.source.SourceApkStore
import dev.appforge.manager.ui.components.PatchItemCard
import dev.appforge.manager.util.AppBranding
import dev.appforge.patcher.patch.Patch
import dev.appforge.patches.PatchDescription

/** Suffix used for side-by-side clones. Kept in one place for UI and engine. */
const val STANDALONE_PACKAGE_SUFFIX = ".appforge"

@Composable
fun PatchSelectScreen(
    source: SourceApkStore.SourceApk,
    onStartPatching: (List<Patch>, String?, AppBranding.Options) -> Unit,
    onCancel: () -> Unit
) {
    val supported = remember(source.packageName) {
        PatchRepository.isSupported(source.packageName)
    }
    val patchList: List<PatchDescription> = remember(source.packageName) {
        PatchRepository.descriptionsFor(source.packageName)
    }
    val context = LocalContext.current

    val selectionMap = remember(patchList) {
        mutableStateMapOf<String, Boolean>().apply {
            patchList.forEach { put(it.name, it.defaultEnabled) }
        }
    }
    // Per-option switches, keyed by "<patch name>/<option id>".
    val optionMap = remember(patchList) {
        mutableStateMapOf<String, Boolean>().apply {
            patchList.forEach { patch ->
                patch.options.forEach { option ->
                    put("${patch.name}/${option.id}", option.defaultEnabled)
                }
            }
        }
    }

    var appName by remember { mutableStateOf(AppBranding.NAME_PRESETS.first()) }
    var iconId by remember { mutableStateOf(AppBranding.DEFAULT_ICON) }

    // Stock apps cannot be replaced in place (Google signs them). The clone
    // suffix is only skipped when the source is already an AppForge clone.
    val cloneSuffix = if (source.packageName.endsWith(STANDALONE_PACKAGE_SUFFIX)) {
        null
    } else {
        STANDALONE_PACKAGE_SUFFIX
    }
    val installedPackage = source.packageName + (cloneSuffix ?: "")

    BackHandler(enabled = true) { onCancel() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Select Patches",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        Text(
            text = source.label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "${source.packageName} Â· ${source.versionName ?: "unknown version"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (!supported) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "No patches for this app yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "AppForge currently ships patches for " +
                            PatchRepository.supportedApps().joinToString { it.second } +
                            ". Support for other apps is added as dedicated bundles - " +
                            "generic patches are intentionally not offered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                Text("Back")
            }
            return@Column
        }

        // Everything below scrolls together so the patch list always stays usable
        // on short screens (the identity card used to squeeze it into 200 px).
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                AppIdentityCard(
                    source = source,
                    installedPackage = installedPackage,
                    appName = appName,
                    onAppNameChange = { appName = it },
                    iconId = iconId,
                    onIconChange = { iconId = it }
                )
            }

            item {
                Text(
                    text = "${PatchRepository.displayName(source.packageName)} patches",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            items(patchList) { patchInfo ->
                val singleChoice = patchInfo.name == "Spoof app version"
                PatchItemCard(
                    name = patchInfo.name,
                    description = patchInfo.description,
                    isSelected = selectionMap[patchInfo.name] ?: false,
                    onToggle = { isChecked -> selectionMap[patchInfo.name] = isChecked },
                    options = patchInfo.options,
                    optionSelected = { optionId ->
                        optionMap["${patchInfo.name}/$optionId"] ?: false
                    },
                    onOptionToggle = { optionId, checked ->
                        if (singleChoice) {
                            patchInfo.options.forEach { option ->
                                optionMap["${patchInfo.name}/${option.id}"] =
                                    option.id == optionId
                            }
                        } else {
                            optionMap["${patchInfo.name}/$optionId"] = checked
                        }
                    },
                    singleChoice = singleChoice
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel")
            }

            Button(
                onClick = {
                    val activePatches = patchList
                        .filter { selectionMap[it.name] == true }
                        .map { patchInfo ->
                            val chosenOptions = patchInfo.options
                                .filter { optionMap["${patchInfo.name}/${it.id}"] == true }
                                .map { it.id }
                                .toSet()
                            patchInfo.patchFactory(chosenOptions)
                        }
                        .toMutableList()
                    activePatches += PatchRepository.cloneSupportPatches(source.packageName)
                    onStartPatching(
                        activePatches,
                        cloneSuffix,
                        AppBranding.Options(
                            appName = appName.trim().ifBlank { "AppForge" },
                            iconId = iconId
                        )
                    )
                },
                modifier = Modifier.weight(1f),
                enabled = patchList.any { selectionMap[it.name] == true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text("Start Patching")
            }
        }
    }
}

/** Name and icon chooser shown at the top of the patch list. */
@Composable
private fun AppIdentityCard(
    source: SourceApkStore.SourceApk,
    installedPackage: String,
    appName: String,
    onAppNameChange: (String) -> Unit,
    iconId: String,
    onIconChange: (String) -> Unit
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "App name",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppBranding.NAME_PRESETS.forEach { preset ->
                    val selected = appName == preset
                    if (selected) {
                        Button(onClick = { onAppNameChange(preset) }) { Text(preset) }
                    } else {
                        OutlinedButton(onClick = { onAppNameChange(preset) }) { Text(preset) }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = appName,
                onValueChange = { onAppNameChange(it.take(30)) },
                label = { Text("Shown under the icon") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "App icon",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppBranding.ICON_PRESETS.forEach { preset ->
                    val selected = iconId == preset.id
                    val icon = remember(preset.id) {
                        AppBranding.previewIcon(context, preset.id)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                                    },
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onIconChange(preset.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (icon != null) {
                                Image(
                                    bitmap = icon,
                                    contentDescription = preset.label,
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Installs alongside the original as $installedPackage. " +
                    "The stock app is never modified or removed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}
