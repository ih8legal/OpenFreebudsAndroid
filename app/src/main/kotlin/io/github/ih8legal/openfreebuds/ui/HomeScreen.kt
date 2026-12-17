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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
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
import io.github.ih8legal.openfreebuds.device.CancelLevel
import io.github.ih8legal.openfreebuds.device.LowLatencyHandler
import io.github.ih8legal.openfreebuds.device.Profiles
import io.github.ih8legal.openfreebuds.device.PairedDevice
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
    var languageDialog by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(true) }
    val context = LocalContext.current
    val ready = connection is ConnectionState.Ready
    val paired by vm.paired.collectAsState()
    val version by vm.prefsVersion.collectAsState()
    val scope = rememberCoroutineScope()

    // Re-read preferences whenever one of them changes.
    @Suppress("UNUSED_VARIABLE") val refresh = version
    val selected = vm.selectedDevice()

    // Minimise the earbuds card once connected; open it again whenever the connection is not usable.
    LaunchedEffect(ready) { expanded = !ready }

    ScreenScaffold(
        title = stringResource(R.string.app_name),
        onBack = null,
        snackbar = snackbar,
    ) {
        item { EarbudsCard(vm, connection, selected, paired, expanded, { expanded = !expanded }, requestPermission) }
        item { BatteryCard(state.battery, ready) }
        item { NoiseCard(state.anc, ready, vm) }
        item { TileSettingsCard(vm) { message -> scope.launch { snackbar.showSnackbar(context.getString(message)) } } }
        item { WidgetCard { message -> scope.launch { snackbar.showSnackbar(context.getString(message)) } } }
        item {
            SectionCard(stringResource(R.string.section_settings)) {
                val autoPause = state.autoPause
                SwitchRow(
                    stringResource(R.string.auto_pause),
                    stringResource(R.string.auto_pause_summary),
                    checked = autoPause ?: false,
                    enabled = ready && autoPause != null,
                ) { vm.act { s -> s.handler<AutoPauseHandler>()?.set(it) } }

                val lowLatency = state.lowLatency
                SwitchRow(
                    stringResource(R.string.low_latency),
                    stringResource(R.string.low_latency_summary),
                    checked = lowLatency ?: false,
                    enabled = ready && lowLatency != null,
                ) { vm.act { s -> s.handler<LowLatencyHandler>()?.set(it) } }

                val quality = state.soundQuality
                val qualityEnabled = ready && quality != null
                Column(Modifier.dimmed(qualityEnabled).padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.sound_quality), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.sound_quality_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        val entries = SoundQuality.entries
                        entries.forEachIndexed { index, option ->
                            SegmentedButton(
                                selected = option == quality,
                                enabled = qualityEnabled,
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

                val earLeft = state.earLeft
                val earRight = state.earRight
                SettingRow(
                    stringResource(R.string.in_ear),
                    if (earLeft == null && earRight == null) {
                        stringResource(R.string.in_ear_summary)
                    } else {
                        stringResource(R.string.in_ear_each, earStateLabel(earLeft), earStateLabel(earRight))
                    },
                    enabled = ready,
                )

                HorizontalDivider(Modifier.padding(vertical = 4.dp))

                SettingRow(
                    stringResource(R.string.nav_gestures),
                    stringResource(R.string.nav_gestures_summary),
                    enabled = ready && state.actions.isNotEmpty(),
                ) { navigate(Screen.GESTURES) }
                SettingRow(
                    stringResource(R.string.nav_equalizer),
                    stringResource(R.string.nav_equalizer_summary),
                    enabled = ready && state.equalizer != null,
                ) { navigate(Screen.EQUALIZER) }
                SettingRow(
                    stringResource(R.string.nav_dual_connect),
                    stringResource(R.string.nav_dual_connect_summary),
                    enabled = ready && state.dualConnect != null,
                ) { navigate(Screen.DUAL_CONNECT) }
                SettingRow(
                    stringResource(R.string.nav_voice_language),
                    stringResource(R.string.nav_voice_language_summary),
                    enabled = ready && state.voiceLanguages.isNotEmpty(),
                ) { languageDialog = true }
            }
        }
        item {
            SectionCard {
                SettingRow(
                    stringResource(R.string.nav_info),
                    stringResource(R.string.nav_info_summary),
                    enabled = ready,
                ) { navigate(Screen.INFO) }
            }
        }
        item {
            SectionCard {
                SettingRow(
                    stringResource(R.string.nav_about),
                    stringResource(R.string.nav_about_summary),
                ) { navigate(Screen.ABOUT) }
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

/** Device and model dropdowns, plus the connection status: a compact check mark once connected. */
@Composable
private fun EarbudsCard(
    vm: AppViewModel,
    connection: ConnectionState,
    selected: PairedDevice?,
    paired: List<PairedDevice>,
    expanded: Boolean,
    onToggle: () -> Unit,
    requestPermission: () -> Unit,
) {
    val auto = stringResource(R.string.settings_device_auto)
    val profileAuto = stringResource(R.string.settings_profile_auto)
    val ready = connection is ConnectionState.Ready
    SectionCard(
        stringResource(R.string.section_earbuds),
        headerActions = {
            // Only offered while the card is open (or not connected); hidden when minimised.
            if (expanded || !ready) {
                IconButton(onClick = { vm.retry() }) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.btn_retry))
                }
            }
            if (ready) {
                IconButton(onClick = onToggle) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(if (expanded) R.string.collapse else R.string.expand),
                    )
                }
            }
        },
    ) {
      if (expanded || !ready) {
        DropdownField(
            label = stringResource(R.string.nav_device),
            summary = stringResource(R.string.field_device_summary),
            valueLabel = selected?.name ?: auto,
            options = listOf<Pair<String?, String>>(null to auto) + paired.map { it.address to it.name },
            selected = vm.prefs.deviceAddress,
        ) { vm.chooseDevice(it) }

        val address = selected?.address
        DropdownField(
            label = stringResource(R.string.settings_profile),
            summary = stringResource(R.string.field_profile_summary),
            valueLabel = selected?.profile?.title ?: profileAuto,
            options = listOf<Pair<String?, String>>(null to profileAuto) + Profiles.all.map { it.id to it.title },
            selected = address?.let { vm.prefs.profileOverride(it) },
            enabled = address != null,
        ) { if (address != null) vm.chooseProfile(address, it) }
      }

        Column(Modifier.fillMaxWidth().animateContentSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            ConnectionStatus(connection, vm, requestPermission)
        }
    }
}

@Composable
private fun ConnectionStatus(
    connection: ConnectionState,
    vm: AppViewModel,
    requestPermission: () -> Unit,
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (connection) {
            is ConnectionState.Ready ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(R.string.status_connected, connection.deviceName),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            is ConnectionState.Connecting, ConnectionState.Idle -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator()
                    val name = (connection as? ConnectionState.Connecting)?.deviceName.orEmpty()
                    Text(
                        if (name.isEmpty()) stringResource(R.string.status_waiting) else stringResource(R.string.status_connecting, name),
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
                        Reason.NOT_CONNECTED -> stringResource(R.string.err_not_connected)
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
                        }
                        // The model dropdown above is the way out here.
                        Reason.NOT_CONNECTED -> {
                            FilledTonalButton(onClick = {
                                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }) { Text(stringResource(R.string.btn_bluetooth_settings)) }
                            TextButton(onClick = { vm.retry(force = true) }) { Text(stringResource(R.string.btn_try_anyway)) }
                        }
                        Reason.UNSUPPORTED_DEVICE -> Unit
                        else -> FilledTonalButton(onClick = { vm.retry() }) { Text(stringResource(R.string.btn_retry)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryCard(battery: Battery?, enabled: Boolean) {
    SectionCard(stringResource(R.string.section_battery)) {
        Column(
            Modifier.dimmed(enabled && battery != null).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val rows: List<Pair<Int, Int?>> =
                if (battery == null) {
                    listOf(R.string.battery_left to null, R.string.battery_right to null, R.string.battery_case to null)
                } else {
                    buildList {
                        battery.left?.let { add(R.string.battery_left to it) }
                        battery.right?.let { add(R.string.battery_right to it) }
                        battery.case?.let { add(R.string.battery_case to it) }
                        if (isEmpty()) battery.global?.let { add(R.string.battery_overall to it) }
                    }
                }
            rows.forEach { (label, level) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(label), Modifier.weight(0.25f), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { (level ?: 0).coerceIn(0, 100) / 100f }, modifier = Modifier.weight(0.6f))
                    Text(if (level == null) "–" else "$level%", Modifier.weight(0.15f), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (battery?.charging == true) {
                Text(stringResource(R.string.battery_charging), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun NoiseCard(anc: Anc?, ready: Boolean, vm: AppViewModel) {
    val enabled = ready && anc != null
    SectionCard(stringResource(R.string.section_noise)) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.section_noise_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val modes = listOf(AncMode.CANCEL, AncMode.AWARE, AncMode.OFF)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                modes.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = anc?.mode == mode,
                        enabled = enabled,
                        onClick = { vm.act { s -> s.handler<AncHandler>()?.setMode(mode) } },
                        shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                    ) { Text(stringResource(ancModeLabel(mode)), maxLines = 1) }
                }
            }
            // While disconnected, show the usual cancellation levels greyed out instead of nothing.
            val levels =
                when {
                    anc != null -> anc.levelOptions
                    else -> listOf(CancelLevel.COMFORT, CancelLevel.NORMAL, CancelLevel.ULTRA, CancelLevel.DYNAMIC)
                }
            if (levels.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    levels.forEach { level ->
                        FilterChip(
                            selected = anc?.level == level,
                            enabled = enabled,
                            onClick = { vm.act { s -> s.handler<AncHandler>()?.setLevel(level) } },
                            label = {
                                Text(
                                    stringResource(
                                        if (anc?.mode == AncMode.AWARE) awareLevelLabel(level) else cancelLevelLabel(level),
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

@Composable
private fun earStateLabel(value: Int?): String =
    when (value) {
        null -> stringResource(R.string.ear_unknown)
        1 -> stringResource(R.string.ear_in)
        0 -> stringResource(R.string.ear_out)
        else -> stringResource(R.string.ear_other, value)
    }
