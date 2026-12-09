package io.github.ih8legal.openfreebuds.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.ih8legal.openfreebuds.R
import io.github.ih8legal.openfreebuds.data.HeaderStyle
import io.github.ih8legal.openfreebuds.data.TileCycle
import io.github.ih8legal.openfreebuds.device.CancelLevel
import io.github.ih8legal.openfreebuds.tile.AncTileService

private enum class TileDialog { CYCLE, LEVEL }

/** Quick Settings tile options. [onMessage] receives a string resource to show as a snackbar. */
@Composable
fun TileSettingsCard(vm: AppViewModel, onMessage: (Int) -> Unit) {
    val context = LocalContext.current
    val version by vm.prefsVersion.collectAsState()
    var dialog by remember { mutableStateOf<TileDialog?>(null) }

    // Re-read preferences whenever one of them changes.
    @Suppress("UNUSED_VARIABLE") val refresh = version
    val cycle = vm.prefs.tileCycle
    val level = vm.prefs.tileCancelLevel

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
                ) { onMessage(R.string.settings_tile_added) }
            }
        } else {
            SettingRow(stringResource(R.string.settings_add_tile), stringResource(R.string.settings_tile_manual))
        }
        SettingRow(stringResource(R.string.settings_tile_cycle), cycleLabel(cycle)) { dialog = TileDialog.CYCLE }
        SettingRow(
            stringResource(R.string.settings_tile_level),
            if (level == null) stringResource(R.string.settings_tile_level_last) else stringResource(cancelLevelLabel(level)),
        ) { dialog = TileDialog.LEVEL }
    }

    when (dialog) {
        TileDialog.CYCLE ->
            ChoiceDialog(
                title = stringResource(R.string.settings_tile_cycle),
                options = TileCycle.entries.map { it to cycleLabel(it) },
                selected = cycle,
                onSelect = { vm.setTileCycle(it) },
                onDismiss = { dialog = null },
            )
        TileDialog.LEVEL ->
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

/** Temporary card for trying the three header behaviours; to be removed once one is chosen. */
@Composable
fun InterfaceCard(vm: AppViewModel) {
    val version by vm.prefsVersion.collectAsState()
    var open by remember { mutableStateOf(false) }

    @Suppress("UNUSED_VARIABLE") val refresh = version
    val style = vm.prefs.headerStyle
    SectionCard(stringResource(R.string.section_interface)) {
        SettingRow(stringResource(R.string.header_style), headerLabel(style)) { open = true }
    }
    if (open) {
        ChoiceDialog(
            title = stringResource(R.string.header_style),
            options = HeaderStyle.entries.map { it to headerLabel(it) },
            selected = style,
            onSelect = { vm.setHeaderStyle(it) },
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun headerLabel(style: HeaderStyle): String =
    stringResource(
        when (style) {
            HeaderStyle.FIXED -> R.string.header_fixed
            HeaderStyle.SCROLLING -> R.string.header_scrolling
            HeaderStyle.LARGE_STATIC -> R.string.header_large
        },
    )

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
