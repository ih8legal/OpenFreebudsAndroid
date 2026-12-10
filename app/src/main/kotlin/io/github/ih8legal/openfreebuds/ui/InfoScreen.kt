package io.github.ih8legal.openfreebuds.ui

import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.ih8legal.openfreebuds.R
import io.github.ih8legal.openfreebuds.device.ConnectionState
import io.github.ih8legal.openfreebuds.device.DeviceState
import io.github.ih8legal.openfreebuds.device.InfoHandler

@Composable
fun InfoScreen(vm: AppViewModel, connection: ConnectionState, state: DeviceState, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val rows =
        buildList {
            val info = state.info
            info[InfoHandler.KEY_MODEL]?.let { add(R.string.info_model to it) }
            info[InfoHandler.KEY_SUBMODEL]?.let { add(R.string.info_submodel to it) }
            info[InfoHandler.KEY_SOFTWARE]?.let { add(R.string.info_software to it) }
            info[InfoHandler.KEY_HARDWARE]?.let { add(R.string.info_hardware to it) }
            info[InfoHandler.KEY_SERIAL]?.let { add(R.string.info_serial to it) }
            info[InfoHandler.KEY_LEFT_SERIAL]?.let { add(R.string.info_serial_left to it) }
            info[InfoHandler.KEY_RIGHT_SERIAL]?.let { add(R.string.info_serial_right to it) }
            (connection as? ConnectionState.Ready)?.session?.profile?.let { add(R.string.info_profile to it.title) }
            vm.selectedDevice()?.let { add(R.string.info_address to it.address) }
        }
    val session = (connection as? ConnectionState.Ready)?.session
    val unhandled by (session?.unhandled ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList<String>())).collectAsState()
    ScreenScaffold(stringResource(R.string.title_info), onBack, snackbar) {
        item {
            SectionCard {
                rows.forEach { (label, value) -> SettingRow(stringResource(label), value) }
            }
        }
        item {
            SectionCard(stringResource(R.string.info_unrecognised)) {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.info_unrecognised_summary), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(
                            if (unhandled.isEmpty()) stringResource(R.string.info_unrecognised_none) else unhandled.joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}
