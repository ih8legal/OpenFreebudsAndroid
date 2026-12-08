package io.github.ih8legal.openfreebuds.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ih8legal.openfreebuds.R
import io.github.ih8legal.openfreebuds.device.DeviceState
import io.github.ih8legal.openfreebuds.device.EqualizerHandler

private const val NEW_PRESET = "\u0000new"

@Composable
fun EqualizerScreen(vm: AppViewModel, state: DeviceState, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val context = LocalContext.current
    val eq = state.equalizer
    var presetDialog by remember { mutableStateOf(false) }
    var nameDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }

    ScreenScaffold(stringResource(R.string.title_equalizer), onBack, snackbar) {
        if (eq == null) return@ScreenScaffold
        item {
            SectionCard {
                SettingRow(
                    stringResource(R.string.eq_preset),
                    eq.current?.let { presetLabel(context, it) } ?: "…",
                ) { presetDialog = true }
            }
        }
        if (!eq.saved) {
            item {
                SectionCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.eq_unsaved), style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.act { s -> s.handler<EqualizerHandler>()?.save(true) } }) {
                                Text(stringResource(R.string.eq_save))
                            }
                            OutlinedButton(onClick = { vm.act { s -> s.handler<EqualizerHandler>()?.save(false) } }) {
                                Text(stringResource(R.string.eq_discard))
                            }
                        }
                    }
                }
            }
        }
        eq.bands?.let { bands ->
            item {
                SectionCard(stringResource(R.string.eq_bands)) {
                    BandSliders(bands, eq.canEditCurrent) { updated ->
                        vm.act { s -> s.handler<EqualizerHandler>()?.changeBands(updated) }
                    }
                    if (eq.canEditCurrent) {
                        TextButton(
                            onClick = { deleteDialog = true },
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) { Text(stringResource(R.string.eq_delete)) }
                    }
                }
            }
        }
    }

    if (eq != null && presetDialog) {
        val options =
            buildList {
                eq.presets.forEach { add(it.label to presetLabel(context, it.label)) }
                eq.templates.filter { t -> eq.presets.none { it.label == t } }.forEach { add(it to presetLabel(context, it)) }
                if (eq.maxCustom > 0) add(NEW_PRESET to stringResource(R.string.eq_new))
            }
        ChoiceDialog(
            title = stringResource(R.string.eq_preset),
            options = options,
            selected = eq.current,
            onSelect = { label ->
                if (label == NEW_PRESET) {
                    nameDialog = true
                } else {
                    vm.act { s -> s.handler<EqualizerHandler>()?.selectPreset(label) }
                }
            },
            onDismiss = { presetDialog = false },
        )
    }

    if (nameDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { nameDialog = false },
            title = { Text(stringResource(R.string.eq_new)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    label = { Text(stringResource(R.string.eq_new_name)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val created = name.trim()
                        nameDialog = false
                        vm.act { s -> s.handler<EqualizerHandler>()?.selectPreset(created) }
                    },
                ) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { nameDialog = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (deleteDialog && eq != null) {
        AlertDialog(
            onDismissRequest = { deleteDialog = false },
            title = { Text(stringResource(R.string.eq_delete)) },
            text = { Text(stringResource(R.string.eq_delete_confirm, eq.current?.let { presetLabel(context, it) }.orEmpty())) },
            confirmButton = {
                TextButton(onClick = {
                    deleteDialog = false
                    vm.act { s -> s.handler<EqualizerHandler>()?.deleteCurrent() }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleteDialog = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun BandSliders(bands: List<Int>, editable: Boolean, onChange: (List<Int>) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        bands.forEachIndexed { index, value ->
            var local by remember(bands, index) { mutableStateOf(value.toFloat()) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.eq_band, index + 1),
                    Modifier.weight(0.25f),
                    style = MaterialTheme.typography.bodySmall,
                )
                Slider(
                    value = local,
                    onValueChange = { local = it },
                    onValueChangeFinished = {
                        val updated = bands.toMutableList()
                        updated[index] = local.toInt()
                        onChange(updated)
                    },
                    valueRange = -60f..60f,
                    enabled = editable,
                    modifier = Modifier.weight(0.6f),
                )
                Text(local.toInt().toString(), Modifier.weight(0.15f), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
