package io.github.ih8legal.openfreebuds.device

/** Everything the app knows about the connected earbuds. A null section means "not supported / not read yet". */
data class DeviceState(
    val info: Map<String, String> = emptyMap(),
    val battery: Battery? = null,
    val anc: Anc? = null,
    val inEar: Boolean? = null,
    /** Raw per-earbud wear state as reported (1 = in ear); null until the earbuds report it. */
    val earLeft: Int? = null,
    val earRight: Int? = null,
    val actions: Map<ActionId, ActionSetting> = emptyMap(),
    val autoPause: Boolean? = null,
    val lowLatency: Boolean? = null,
    val soundQuality: SoundQuality? = null,
    val equalizer: Equalizer? = null,
    val dualConnect: DualConnect? = null,
    val voiceLanguages: List<String> = emptyList(),
)

data class Battery(
    val global: Int? = null,
    val left: Int? = null,
    val right: Int? = null,
    val case: Int? = null,
    val charging: Boolean? = null,
)

object AncMode {
    const val OFF = 0
    const val CANCEL = 1
    const val AWARE = 2
}

/** Level codes for noise cancellation (mode 1). */
object CancelLevel {
    const val NORMAL = 0
    const val COMFORT = 1
    const val ULTRA = 2
    const val DYNAMIC = 3
}

/** Level codes for awareness (mode 2). */
object AwareLevel {
    const val VOICE_BOOST = 1
    const val NORMAL = 2
    const val ADAPTIVE = 4
}

data class Anc(
    val mode: Int,
    /** Raw level reported by the device for the active mode. */
    val level: Int?,
    /** Level codes the active mode lets the user choose from (empty when the mode has no levels). */
    val levelOptions: List<Int>,
)

enum class ActionId {
    DOUBLE_LEFT,
    DOUBLE_RIGHT,
    DOUBLE_CALL,
    TRIPLE_LEFT,
    TRIPLE_RIGHT,
    TRIPLE_CALL,
    LONG_LEFT,
    LONG_RIGHT,
    LONG_CALL,
    NOISE_CYCLE_LEFT,
    NOISE_CYCLE_RIGHT,
    LONG_LEGACY,
    SWIPE,
    POWER,
    PINCH_PLAY_PAUSE,
    PINCH_NEXT,
    PINCH_PREV,
    PINCH_CALL_ONCE,
    PINCH_CALL_TWICE,
    PINCH_HOLD_LEFT,
    PINCH_HOLD_RIGHT,
}

data class ActionOption(val code: Int, val key: String)

data class ActionSetting(val id: ActionId, val current: Int?, val options: List<ActionOption>)

enum class SoundQuality(val code: Int) {
    CONNECTIVITY(0),
    QUALITY(1),
    ;

    companion object {
        fun fromCode(code: Int) = entries.firstOrNull { it.code == code }
    }
}

data class EqPreset(
    /** Device preset id; null for a template that has to be copied into a custom slot first. */
    val id: Int?,
    /** Either a `equalizer_preset_*` key for built-ins or the user-visible name of a custom preset. */
    val label: String,
    /** Band gains for custom presets, null for built-ins. */
    val bands: List<Int>?,
)

data class Equalizer(
    val presets: List<EqPreset>,
    val current: String?,
    val bands: List<Int>?,
    val saved: Boolean,
    val maxCustom: Int,
    val templates: List<String>,
    val canEditCurrent: Boolean,
)

data class DualConnectDevice(
    val mac: String,
    val name: String,
    val autoConnect: Boolean?,
    val preferred: Boolean,
    val connected: Boolean,
    val playing: Boolean,
)

data class DualConnect(
    val enabled: Boolean?,
    val devices: List<DualConnectDevice>,
    val supportsAutoConnect: Boolean,
)
