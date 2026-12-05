package dev.appforge.manager.ui.screens

import android.net.Uri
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
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.appforge.manager.ui.components.PatchItemCard
import dev.appforge.patcher.patch.Patch
import dev.appforge.patches.youtube.YouTubePatches

@Composable
fun PatchSelectScreen(
    apkUri: Uri,
    onStartPatching: (List<Patch>) -> Unit,
    onCancel: () -> Unit
) {
    val patchList = remember { YouTubePatches.getPatchDescriptions() }
    val selectionMap = remember {
        mutableStateMapOf<String, Boolean>().apply {
            patchList.forEach { put(it.name, it.defaultEnabled) }
        }
    }
    // Per-option switches, keyed by "<patch name>/<option id>".
    val optionMap = remember {
        mutableStateMapOf<String, Boolean>().apply {
            patchList.forEach { patch ->
                patch.options.forEach { option ->
                    put("${patch.name}/${option.id}", option.defaultEnabled)
                }
            }
        }
    }

    // System back returns to the dashboard.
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
            text = "Target: YouTube (${apkUri.lastPathSegment ?: "APK"})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(16.dp))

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
                    onStartPatching(activePatches)
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text("Start Patching")
            }
        }
    }
}

