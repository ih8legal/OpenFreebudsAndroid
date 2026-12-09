package io.github.ih8legal.openfreebuds.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import io.github.ih8legal.openfreebuds.device.Anc
import io.github.ih8legal.openfreebuds.device.AncHandler
import io.github.ih8legal.openfreebuds.device.AncMode
import io.github.ih8legal.openfreebuds.device.AutoPauseHandler
import io.github.ih8legal.openfreebuds.device.Battery
import io.github.ih8legal.openfreebuds.device.ConnectionState
import io.github.ih8legal.openfreebuds.device.DeviceState
import io.github.ih8legal.openfreebuds.device.LowLatencyHandler
import io.github.ih8legal.openfreebuds.device.Reason
import io.github.ih8legal.openfreebuds.device.SoundQuality
import io.github.ih8legal.openfreebuds.device.SoundQualityHandler
import io.github.ih8legal.openfreebuds.device.VoiceLanguageHandler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: AppViewModel,
    connection: ConnectionState,
    state: DeviceState,
    snackbar: SnackbarHostState,
    requestPermission: () -> Unit,
    navigate: (Screen) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var languageDialog by remember { mutableStateOf(false) }
    val title = (connection as? ConnectionState.Ready)?.deviceName ?: stringResource(R.string.app_name)

    ScreenScaffold(
        title = title,
        onBack = null,
        snackbar = snackbar,
        actions = {
            IconButton(onClick = { vm.retry() }) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.btn_retry))
            }
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.nav_settings)) },
                    onClick = { menu = false; navigate(Screen.SETTINGS) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.nav_about)) },
                    onClick = { menu = false; navigate(Screen.ABOUT) },
                )
            }
        },
    ) {
        if (connection !is ConnectionState.Ready) {
            item { StatusCard(connection, vm, requestPermission, navigate) }
            return@ScreenScaffold
        }

        state.battery?.let { battery -> item { BatteryCard(battery) } }
        state.anc?.let { anc -> item { NoiseCard(anc, vm) } }

        val hasFeatures = state.autoPause != null || state.lowLatency != null || state.soundQuality != null || state.inEar != null
        if (hasFeatures) {
            item {
                SectionCard(stringResource(R.string.section_features)) {
                    state.autoPause?.let { value ->
                        SwitchRow(
                            stringResource(R.string.auto_pause),
                            stringResource(R.string.auto_pause_summary),
                            value,
                        ) { vm.act { s -> s.handler<AutoPauseHandler>()?.set(it) } }
                    }
                    state.lowLatency?.let { value ->
                        SwitchRow(
                            stringResource(R.string.low_latency),
                            stringResource(R.string.low_latency_summary),
                            value,
                        ) { vm.act { s -> s.handler<LowLatencyHandler>()?.set(it) } }
                    }
                    state.soundQuality?.let { quality ->
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(stringResource(R.string.sound_quality), style = MaterialTheme.typography.bodyLarge)
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                val entries = SoundQuality.entries
                                entries.forEachIndexed { index, option ->
                                    SegmentedButton(
                                        selected = option == quality,
                                        onClick = { vm.act { s -> s.handler<SoundQualityHandler>()?.set(option) } },
                                        shape = SegmentedButtonDefaults.itemShape(index, entries.size),
                                    ) {
                                        Text(
                                            stringResource(
                                                if (option == SoundQuality.QUALITY) R.string.sq_quality else R.string.sq_connectivity,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    state.inEar?.let { inEar ->
                        SettingRow(
                            stringResource(R.string.in_ear),
                            stringResource(if (inEar) R.string.in_ear_yes else R.string.in_ear_no),
                        )
                    }
                }
            }
        }

        item {
            SectionCard {
                if (state.actions.isNotEmpty()) {
                    SettingRow(
                        stringResource(R.string.nav_gestures),
                        stringResource(R.string.nav_gestures_summary),
                    ) { navigate(Screen.GESTURES) }
                }
                if (state.equalizer != null) {
                    SettingRow(
                        stringResource(R.string.nav_equalizer),
                        stringResource(R.string.nav_equalizer_summary),
                    ) { navigate(Screen.EQUALIZER) }
                }
                if (state.dualConnect != null) {
                    SettingRow(
                        stringResource(R.string.nav_dual_connect),
                        stringResource(R.string.nav_dual_connect_summary),
                    ) { navigate(Screen.DUAL_CONNECT) }
                }
                if (state.voiceLanguages.isNotEmpty()) {
                    SettingRow(stringResource(R.string.nav_voice_language)) { languageDialog = true }
                }
                SettingRow(stringResource(R.string.nav_info)) { navigate(Screen.INFO) }
            }
        }
    }

    if (languageDialog) {
        ChoiceDialog(
            title = stringResource(R.string.voice_language_title),
            options = state.voiceLanguages.map { it to it },
            selected = null,
            onSelect = { language -> vm.act { s -> s.handler<VoiceLanguageHandler>()?.set(language) } },
            onDismiss = { languageDialog = false },
        )
    }
}

@Composable
private fun StatusCard(
    connection: ConnectionState,
    vm: AppViewModel,
    requestPermission: () -> Unit,
    navigate: (Screen) -> Unit,
) {
    val context = LocalContext.current
    SectionCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (connection) {
                is ConnectionState.Connecting, ConnectionState.Idle -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        CircularProgressIndicator()
                        val name = (connection as? ConnectionState.Connecting)?.deviceName.orEmpty()
                        Text(
                            if (name.isEmpty()) stringResource(R.string.app_name) else stringResource(R.string.status_connecting, name),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    if (connection == ConnectionState.Idle) {
                        TextButton(onClick = { vm.retry() }) { Text(stringResource(R.string.btn_retry)) }
                    }
                }
                is ConnectionState.Failed -> {
                    val message =
                        when (connection.reason) {
                            Reason.NO_PERMISSION -> stringResource(R.string.err_permission)
                            Reason.BLUETOOTH_OFF -> stringResource(R.string.err_bt_off)
                            Reason.NO_DEVICE -> stringResource(R.string.err_no_device)
                            Reason.UNSUPPORTED_DEVICE -> stringResource(R.string.err_unsupported, connection.detail.orEmpty())
                            Reason.CONNECT_FAILED -> stringResource(R.string.err_connect)
                            Reason.LOST -> stringResource(R.string.err_lost)
                        }
                    Text(message, style = MaterialTheme.typography.bodyLarge)
                    if (connection.reason == Reason.CONNECT_FAILED && !connection.detail.isNullOrBlank()) {
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(
                                connection.detail,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            )
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (connection.reason) {
                            Reason.NO_PERMISSION ->
                                FilledTonalButton(onClick = requestPermission) { Text(stringResource(R.string.btn_grant)) }
                            Reason.BLUETOOTH_OFF, Reason.NO_DEVICE -> {
                                FilledTonalButton(onClick = {
                                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }) { Text(stringResource(R.string.btn_bluetooth_settings)) }
                                TextButton(onClick = { vm.retry() }) { Text(stringResource(R.string.btn_retry)) }
                                TextButton(onClick = { navigate(Screen.SETTINGS) }) {
                                    Text(stringResource(R.string.btn_choose_device))
                                }
                            }
                            Reason.UNSUPPORTED_DEVICE ->
                                FilledTonalButton(onClick = { navigate(Screen.SETTINGS) }) {
                                    Text(stringResource(R.string.btn_choose_device))
                                }
                            else -> {
                                FilledTonalButton(onClick = { vm.retry() }) { Text(stringResource(R.string.btn_retry)) }
                                TextButton(onClick = { navigate(Screen.SETTINGS) }) { Text(stringResource(R.string.btn_choose_device)) }
                            }
                        }
                    }
                }
                is ConnectionState.Ready -> Unit
            }
        }
    }
}

@Composable
private fun BatteryCard(battery: Battery) {
    SectionCard(stringResource(R.string.section_battery)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val rows =
                buildList {
                    battery.left?.let { add(R.string.battery_left to it) }
                    battery.right?.let { add(R.string.battery_right to it) }
                    battery.case?.let { add(R.string.battery_case to it) }
                    if (isEmpty()) battery.global?.let { add(R.string.battery_overall to it) }
                }
            rows.forEach { (label, level) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(label), Modifier.weight(0.25f), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { level.coerceIn(0, 100) / 100f }, modifier = Modifier.weight(0.6f))
                    Text("$level%", Modifier.weight(0.15f), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (battery.charging == true) {
                Text(stringResource(R.string.battery_charging), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun NoiseCard(anc: Anc, vm: AppViewModel) {
    SectionCard(stringResource(R.string.section_noise)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val modes = listOf(AncMode.CANCEL, AncMode.AWARE, AncMode.OFF)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                modes.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = anc.mode == mode,
                        onClick = { vm.act { s -> s.handler<AncHandler>()?.setMode(mode) } },
                        shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                    ) { Text(stringResource(ancModeLabel(mode)), maxLines = 1) }
                }
            }
            if (anc.levelOptions.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    anc.levelOptions.forEach { level ->
                        FilterChip(
                            selected = anc.level == level,
                            onClick = { vm.act { s -> s.handler<AncHandler>()?.setLevel(level) } },
                            label = {
                                Text(
                                    stringResource(
                                        if (anc.mode == AncMode.AWARE) awareLevelLabel(level) else cancelLevelLabel(level),
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
