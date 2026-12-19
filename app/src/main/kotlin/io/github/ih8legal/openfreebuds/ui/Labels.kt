package io.github.ih8legal.openfreebuds.ui

import android.content.Context
import androidx.annotation.StringRes
import io.github.ih8legal.openfreebuds.R
import io.github.ih8legal.openfreebuds.device.ActionId
import io.github.ih8legal.openfreebuds.device.ActionOption
import io.github.ih8legal.openfreebuds.device.AncMode
import io.github.ih8legal.openfreebuds.device.AwareLevel
import io.github.ih8legal.openfreebuds.device.CancelLevel

@StringRes
fun ancModeLabel(mode: Int): Int =
    when (mode) {
        AncMode.CANCEL -> R.string.anc_cancel
        AncMode.AWARE -> R.string.anc_aware
        else -> R.string.anc_off
    }

@StringRes
fun cancelLevelLabel(level: Int): Int =
    when (level) {
        CancelLevel.COMFORT -> R.string.level_comfort
        CancelLevel.ULTRA -> R.string.level_ultra
        CancelLevel.DYNAMIC -> R.string.level_dynamic
        else -> R.string.level_normal
    }

@StringRes
fun awareLevelLabel(level: Int): Int =
    when (level) {
        AwareLevel.VOICE_BOOST -> R.string.level_voice_boost
        AwareLevel.ADAPTIVE -> R.string.level_adaptive
        else -> R.string.level_normal
    }

@StringRes
fun actionTitle(id: ActionId): Int =
    when (id) {
        ActionId.DOUBLE_LEFT, ActionId.TRIPLE_LEFT -> R.string.action_double_left
        ActionId.DOUBLE_RIGHT, ActionId.TRIPLE_RIGHT -> R.string.action_double_right
        ActionId.DOUBLE_CALL, ActionId.TRIPLE_CALL, ActionId.LONG_CALL -> R.string.action_in_call
        ActionId.LONG_LEFT -> R.string.action_long_left
        ActionId.LONG_RIGHT -> R.string.action_long_right
        ActionId.NOISE_CYCLE_LEFT -> R.string.action_cycle_left
        ActionId.NOISE_CYCLE_RIGHT -> R.string.action_cycle_right
        ActionId.LONG_LEGACY -> R.string.action_long_legacy
        ActionId.SWIPE -> R.string.action_swipe
        ActionId.POWER -> R.string.action_power
        ActionId.PINCH_PLAY_PAUSE -> R.string.action_pinch_once
        ActionId.PINCH_NEXT -> R.string.action_pinch_twice
        ActionId.PINCH_PREV -> R.string.action_pinch_three
        ActionId.PINCH_CALL_ONCE -> R.string.action_pinch_call_once
        ActionId.PINCH_CALL_TWICE -> R.string.action_pinch_call_twice
        ActionId.PINCH_HOLD_LEFT -> R.string.action_pinch_hold_left
        ActionId.PINCH_HOLD_RIGHT -> R.string.action_pinch_hold_right
    }

@StringRes
private fun optionRes(key: String): Int? =
    when (key) {
        "tap_action_off" -> R.string.tap_action_off
        "tap_action_pause" -> R.string.tap_action_pause
        "tap_action_next" -> R.string.tap_action_next
        "tap_action_prev" -> R.string.tap_action_prev
        "tap_action_assistant" -> R.string.tap_action_assistant
        "tap_action_switch_anc" -> R.string.tap_action_switch_anc
        "tap_action_answer" -> R.string.tap_action_answer
        "tap_action_reject" -> R.string.tap_action_reject
        "tap_action_vol_up" -> R.string.tap_action_vol_up
        "tap_action_vol_down" -> R.string.tap_action_vol_down
        "tap_action_change_volume" -> R.string.tap_action_change_volume
        "tap_action_switch_device" -> R.string.tap_action_switch_device
        "noise_control_disabled" -> R.string.noise_control_disabled
        "noise_control_off_on" -> R.string.noise_control_off_on
        "noise_control_off_on_aw" -> R.string.noise_control_off_on_aw
        "noise_control_on_aw" -> R.string.noise_control_on_aw
        "noise_control_off_aw" -> R.string.noise_control_off_aw
        "noise_control_off_an" -> R.string.noise_control_off_an
        else -> null
    }

fun optionLabel(context: Context, option: ActionOption): String =
    optionRes(option.key)?.let { context.getString(it) }
        ?: context.getString(R.string.action_unknown, option.code.toString())

fun currentLabel(context: Context, current: Int?, options: List<ActionOption>): String {
    if (current == null) return "…"
    val option = options.firstOrNull { it.code == current }
    return if (option != null) optionLabel(context, option) else context.getString(R.string.unknown_value, current.toString())
}

fun presetLabel(context: Context, label: String): String =
    when (label) {
        "equalizer_preset_default" -> context.getString(R.string.eq_preset_default)
        "equalizer_preset_hardbass" -> context.getString(R.string.eq_preset_hardbass)
        "equalizer_preset_treble" -> context.getString(R.string.eq_preset_treble)
        "equalizer_preset_voices", "equalizer_preset_voice" -> context.getString(R.string.eq_preset_voices)
        "equalizer_preset_symphony" -> context.getString(R.string.eq_preset_symphony)
        "equalizer_preset_hi_fi_live" -> context.getString(R.string.eq_preset_hi_fi_live)
        "equalizer_preset_movie" -> context.getString(R.string.eq_preset_movie)
        "equalizer_preset_podcast" -> context.getString(R.string.eq_preset_podcast)
        "equalizer_preset_game" -> context.getString(R.string.eq_preset_game)
        "equalizer_preset_sport" -> context.getString(R.string.eq_preset_sport)
        "equalizer_preset_tchaikovsky_balance" -> context.getString(R.string.eq_preset_tchaikovsky_balance)
        "equalizer_preset_tchaikovsky_concert" -> context.getString(R.string.eq_preset_tchaikovsky_concert)
        "equalizer_preset_adaptive_eq" -> context.getString(R.string.eq_preset_adaptive_eq)
        else ->
            if (label.startsWith("preset_") || label.startsWith("unknown_")) {
                context.getString(R.string.eq_unknown_preset, label.substringAfter('_'))
            } else {
                label
            }
    }
