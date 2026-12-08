package dev.appforge.manager.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.appforge.manager.patch.PatchRepository
import dev.appforge.manager.source.SourceApkStore
import dev.appforge.manager.ui.components.PatchItemCard
import dev.appforge.patcher.patch.Patch
import dev.appforge.patches.PatchDescription

/** Suffix used for side-by-side clones. Kept in one place for UI and engine. */
const val STANDALONE_PACKAGE_SUFFIX = ".appforge"

@Composable
fun PatchSelectScreen(
    source: SourceApkStore.SourceApk,
    onStartPatching: (List<Patch>, String?) -> Unit,
    onCancel: () -> Unit
) {
    val supported = remember(source.packageName) {
        PatchRepository.isSupported(source.packageName)
    }
    val patchList: List<PatchDescription> = remember(source.packageName) {
        PatchRepository.descriptionsFor(source.packageName)
    }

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

    // Cloning is experimental for Google apps: it needs microG and can still be
    // rejected by Play Services, so in-place patching stays the safe default.
    var standalone by remember(source.packageName) { mutableStateOf(false) }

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
            text = "${source.packageName} · ${source.versionName ?: "unknown version"}",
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

        // ── Installation mode ────────────────────────────────────────────
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Install alongside the original (experimental)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (standalone) {
                            "Keeps ${source.label} installed. Requires microG/GmsCore; " +
                                "the clone is ${source.packageName}$STANDALONE_PACKAGE_SUFFIX."
                        } else {
                            "Replaces the existing app. This only works if it was " +
                                "previously installed from AppForge."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
                Switch(
                    checked = standalone,
                    onCheckedChange = { standalone = it }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "${PatchRepository.displayName(source.packageName)} patches",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(patchList) { patchInfo ->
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
                        optionMap["${patchInfo.name}/$optionId"] = checked
                    }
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
                    if (standalone) {
                        activePatches += PatchRepository.cloneSupportPatches(source.packageName)
                    }
                    onStartPatching(
                        activePatches,
                        if (standalone) STANDALONE_PACKAGE_SUFFIX else null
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
