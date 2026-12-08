package io.github.ih8legal.openfreebuds.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ih8legal.openfreebuds.R
import io.github.ih8legal.openfreebuds.device.DeviceState
import io.github.ih8legal.openfreebuds.device.DualConnectHandler

@Composable
fun DualConnectScreen(vm: AppViewModel, state: DeviceState, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val dc = state.dualConnect
    ScreenScaffold(
        title = stringResource(R.string.title_dual_connect),
        onBack = onBack,
        snackbar = snackbar,
        actions = {
            IconButton(onClick = { vm.act { s -> s.handler<DualConnectHandler>()?.refresh() } }) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.dc_refresh))
            }
        },
    ) {
        if (dc == null) return@ScreenScaffold
        dc.enabled?.let { enabled ->
            item {
                SectionCard {
                    SwitchRow(stringResource(R.string.dc_enabled), checked = enabled) { value ->
                        vm.act { s -> s.handler<DualConnectHandler>()?.setEnabled(value) }
                    }
                }
            }
        }
        item {
            Text(
                stringResource(R.string.dc_devices),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        if (dc.devices.isEmpty()) {
            item { Text(stringResource(R.string.dc_none), Modifier.padding(horizontal = 8.dp)) }
        }
        dc.devices.forEach { device ->
            item(key = device.mac) {
                SectionCard {
                    val status =
                        when {
                            device.playing -> R.string.dc_playing
                            device.connected -> R.string.dc_connected
                            else -> R.string.dc_disconnected
                        }
                    SettingRow(
                        title = device.name.ifBlank { device.mac },
                        summary =
                            stringResource(status) +
                                if (device.preferred) " · " + stringResource(R.string.dc_preferred) else "",
                    )
                    device.autoConnect?.let { auto ->
                        SwitchRow(stringResource(R.string.dc_auto_connect), checked = auto) { value ->
                            vm.act { s -> s.handler<DualConnectHandler>()?.setAutoConnect(device.mac, value) }
                        }
                    }
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TextButton(onClick = {
                            vm.act { s -> s.handler<DualConnectHandler>()?.setConnected(device.mac, !device.connected) }
                        }) { Text(stringResource(if (device.connected) R.string.dc_disconnect else R.string.dc_connect)) }
                        if (!device.preferred) {
                            TextButton(onClick = { vm.act { s -> s.handler<DualConnectHandler>()?.setPreferred(device.mac) } }) {
                                Text(stringResource(R.string.dc_make_preferred))
                            }
                        }
                        TextButton(onClick = { vm.act { s -> s.handler<DualConnectHandler>()?.unpair(device.mac) } }) {
                            Text(stringResource(R.string.dc_unpair))
                        }
                    }
                }
            }
        }
    }
}
