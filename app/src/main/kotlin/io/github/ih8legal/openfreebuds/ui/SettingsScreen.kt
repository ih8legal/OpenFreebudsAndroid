package io.github.ih8legal.openfreebuds.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.ih8legal.openfreebuds.R
import io.github.ih8legal.openfreebuds.data.TileCycle
import io.github.ih8legal.openfreebuds.device.CancelLevel
import io.github.ih8legal.openfreebuds.device.Profiles
import io.github.ih8legal.openfreebuds.tile.AncTileService

private enum class Dialog { DEVICE, PROFILE, CYCLE, LEVEL }

@Composable
fun SettingsScreen(vm: AppViewModel, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val context = LocalContext.current
    val version by vm.prefsVersion.collectAsState()
    val paired by vm.paired.collectAsState()
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var message by remember { mutableStateOf<Int?>(null) }

    // Re-read preferences whenever one of them changes.
    @Suppress("UNUSED_VARIABLE") val refresh = version
    val selected = vm.selectedDevice()
    val cycle = vm.prefs.tileCycle
    val level = vm.prefs.tileCancelLevel

    ScreenScaffold(stringResource(R.string.title_settings), onBack, snackbar) {
        item {
            SectionCard(stringResource(R.string.settings_device)) {
                SettingRow(
                    stringResource(R.string.nav_device),
                    selected?.name ?: stringResource(R.string.settings_device_auto),
                ) { dialog = Dialog.DEVICE }
                if (selected != null) {
                    SettingRow(
                        stringResource(R.string.settings_profile),
                        selected.profile?.title ?: stringResource(R.string.settings_profile_auto),
                    ) { dialog = Dialog.PROFILE }
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.settings_tile)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    SettingRow(
                        stringResource(R.string.settings_add_tile),
                        stringResource(R.string.settings_add_tile_summary),
                    ) {
                        val manager = context.getSystemService(StatusBarManager::class.java)
                        manager.requestAddTileService(
                            ComponentName(context, AncTileService::class.java),
                            context.getString(R.string.tile_label),
                            Icon.createWithResource(context, R.drawable.ic_anc_on),
                            context.mainExecutor,
                        ) { message = R.string.settings_tile_added }
                    }
                } else {
                    SettingRow(stringResource(R.string.settings_add_tile), stringResource(R.string.settings_tile_manual))
                }
                SettingRow(stringResource(R.string.settings_tile_cycle), cycleLabel(cycle)) { dialog = Dialog.CYCLE }
                SettingRow(
                    stringResource(R.string.settings_tile_level),
                    if (level == null) stringResource(R.string.settings_tile_level_last) else stringResource(cancelLevelLabel(level)),
                ) { dialog = Dialog.LEVEL }
            }
        }
    }

    message?.let {
        val text = stringResource(it)
        androidx.compose.runtime.LaunchedEffect(it) {
            snackbar.showSnackbar(text)
            message = null
        }
    }

    when (dialog) {
        Dialog.DEVICE ->
            ChoiceDialog(
                title = stringResource(R.string.nav_device),
                options =
                    listOf<Pair<String?, String>>(null to stringResource(R.string.settings_device_auto)) +
                        paired.map { it.address to it.name },
                selected = vm.prefs.deviceAddress,
                onSelect = { vm.chooseDevice(it) },
                onDismiss = { dialog = null },
            )
        Dialog.PROFILE -> {
            val address = selected?.address
            if (address != null) {
                ChoiceDialog(
                    title = stringResource(R.string.settings_profile),
                    options =
                        listOf<Pair<String?, String>>(null to stringResource(R.string.settings_profile_auto)) +
                            Profiles.all.map { it.id to it.title },
                    selected = vm.prefs.profileOverride(address),
                    onSelect = { vm.chooseProfile(address, it) },
                    onDismiss = { dialog = null },
                )
            }
        }
        Dialog.CYCLE ->
            ChoiceDialog(
                title = stringResource(R.string.settings_tile_cycle),
                options = TileCycle.entries.map { it to cycleLabel(it) },
                selected = cycle,
                onSelect = { vm.setTileCycle(it) },
                onDismiss = { dialog = null },
            )
        Dialog.LEVEL ->
            ChoiceDialog(
                title = stringResource(R.string.settings_tile_level),
                options =
                    listOf<Pair<Int?, String>>(null to stringResource(R.string.settings_tile_level_last)) +
                        listOf(CancelLevel.COMFORT, CancelLevel.NORMAL, CancelLevel.ULTRA, CancelLevel.DYNAMIC)
                            .map { it to stringResource(cancelLevelLabel(it)) },
                selected = level,
                onSelect = { vm.setTileLevel(it) },
                onDismiss = { dialog = null },
            )
        null -> Unit
    }
}

@Composable
private fun cycleLabel(cycle: TileCycle): String =
    stringResource(
        when (cycle) {
            TileCycle.ALL -> R.string.cycle_all
            TileCycle.CANCEL_AWARE -> R.string.cycle_cancel_aware
            TileCycle.CANCEL_OFF -> R.string.cycle_cancel_off
            TileCycle.AWARE_OFF -> R.string.cycle_aware_off
        },
    )
