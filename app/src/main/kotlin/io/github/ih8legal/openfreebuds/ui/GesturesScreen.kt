package io.github.ih8legal.openfreebuds.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.ih8legal.openfreebuds.R
import io.github.ih8legal.openfreebuds.device.ActionId
import io.github.ih8legal.openfreebuds.device.ActionSetting
import io.github.ih8legal.openfreebuds.device.DeviceState
import io.github.ih8legal.openfreebuds.device.setAction

private val GROUPS: List<Pair<Int, List<ActionId>>> =
    listOf(
        R.string.group_double_tap to listOf(ActionId.DOUBLE_LEFT, ActionId.DOUBLE_RIGHT, ActionId.DOUBLE_CALL),
        R.string.group_triple_tap to listOf(ActionId.TRIPLE_LEFT, ActionId.TRIPLE_RIGHT, ActionId.TRIPLE_CALL),
        R.string.group_long_press to
            listOf(
                ActionId.LONG_LEFT,
                ActionId.LONG_RIGHT,
                ActionId.LONG_CALL,
                ActionId.NOISE_CYCLE_LEFT,
                ActionId.NOISE_CYCLE_RIGHT,
                ActionId.LONG_LEGACY,
            ),
        R.string.group_pinch to
            listOf(
                ActionId.PINCH_PLAY_PAUSE,
                ActionId.PINCH_NEXT,
                ActionId.PINCH_PREV,
                ActionId.PINCH_CALL_ONCE,
                ActionId.PINCH_CALL_TWICE,
                ActionId.PINCH_HOLD_LEFT,
                ActionId.PINCH_HOLD_RIGHT,
            ),
        R.string.group_other to listOf(ActionId.SWIPE, ActionId.POWER),
    )

@Composable
fun GesturesScreen(vm: AppViewModel, state: DeviceState, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<ActionSetting?>(null) }

    ScreenScaffold(stringResource(R.string.title_gestures), onBack, snackbar) {
        for ((titleRes, ids) in GROUPS) {
            val settings = ids.mapNotNull { state.actions[it] }
            if (settings.isEmpty()) continue
            item {
                SectionCard(stringResource(titleRes)) {
                    settings.forEach { setting ->
                        SettingRow(
                            title = stringResource(actionTitle(setting.id)),
                            summary = currentLabel(context, setting.current, setting.options),
                        ) { editing = setting }
                    }
                }
            }
        }
    }

    editing?.let { setting ->
        // Re-read from state so the dialog reflects the latest selection.
        val live = state.actions[setting.id] ?: setting
        ChoiceDialog(
            title = stringResource(actionTitle(live.id)),
            options = live.options.map { it.code to optionLabel(context, it) },
            selected = live.current,
            onSelect = { code -> vm.act { s -> s.setAction(live.id, code) } },
            onDismiss = { editing = null },
        )
    }
}
