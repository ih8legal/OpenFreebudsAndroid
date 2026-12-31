package io.github.ih8legal.openfreebuds.device

import io.github.ih8legal.openfreebuds.protocol.HuaweiPacket
import io.github.ih8legal.openfreebuds.protocol.toHex
import kotlinx.coroutines.delay
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Drops the hardware log spam some models emit. */
class DropLogsHandler : Handler("drop_logs") {
    override val ignored = setOf(Cmd.LOGS)
}

// ---------------------------------------------------------------------------------------------
// Device information
// ---------------------------------------------------------------------------------------------

class InfoHandler : Handler("device_info") {
    override val commands = setOf(Cmd.INFO)

    override suspend fun onInit() {
        // Ask for as many fields as the device is willing to give.
        val reply = send(HuaweiPacket.read(Cmd.INFO, *IntArray(32) { it })) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        val out = LinkedHashMap<String, String>()
        for ((key, value) in packet.params) {
            if (key == 24 && value.size > 2 && value[0] == 'L'.code.toByte() && value[1] == '-'.code.toByte()) {
                parsePerEarphoneSerials(out, decode(value))
                continue
            }
            out[NAMES[key] ?: "field_$key"] = decode(value)
        }
        update { it.copy(info = it.info + out) }
    }

    private fun parsePerEarphoneSerials(out: MutableMap<String, String>, text: String) {
        val parts = text.split(",")
        if (parts.size == 2 && parts[0].length >= 2 && parts[1].length >= 2) {
            out[KEY_LEFT_SERIAL] = parts[0].substring(2)
            out[KEY_RIGHT_SERIAL] = parts[1].substring(2)
        }
    }

    private fun decode(bytes: ByteArray): String {
        for (name in listOf("UTF-8", "GBK", "GB2312", "US-ASCII")) {
            try {
                val decoder =
                    charset(name).newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                return decoder.decode(ByteBuffer.wrap(bytes)).toString()
            } catch (_: Exception) {
                continue
            }
        }
        return bytes.toHex()
    }

    companion object {
        const val KEY_HARDWARE = "hardware_ver"
        const val KEY_SOFTWARE = "software_ver"
        const val KEY_SERIAL = "serial_number"
        const val KEY_SUBMODEL = "device_submodel"
        const val KEY_MODEL = "device_model"
        const val KEY_LEFT_SERIAL = "left_serial_number"
        const val KEY_RIGHT_SERIAL = "right_serial_number"
        private val NAMES =
            mapOf(
                3 to KEY_HARDWARE,
                7 to KEY_SOFTWARE,
                9 to KEY_SERIAL,
                10 to KEY_SUBMODEL,
                15 to KEY_MODEL,
            )
    }
}

// ---------------------------------------------------------------------------------------------
// Battery
// ---------------------------------------------------------------------------------------------

class BatteryHandler(private val tws: Boolean = true) : Handler("battery") {
    override val commands = setOf(Cmd.BATTERY_READ, Cmd.BATTERY_NOTIFY)
    override val core = true

    override suspend fun onInit() {
        val reply = send(HuaweiPacket.read(Cmd.BATTERY_READ, 1, 2, 3)) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        var battery = session.state.value.battery ?: Battery()
        packet.find(1).singleUnsigned()?.let { battery = battery.copy(global = it) }
        val levels = packet.find(2)
        if (levels.size == 3 && tws) {
            battery =
                battery.copy(
                    left = levels[0].toInt() and 0xFF,
                    right = levels[1].toInt() and 0xFF,
                    case = levels[2].toInt() and 0xFF,
                )
        }
        val charging = packet.find(3)
        if (charging.isNotEmpty()) battery = battery.copy(charging = charging.any { it.toInt() == 1 })
        update { it.copy(battery = battery) }
    }
}

// ---------------------------------------------------------------------------------------------
// Noise control
// ---------------------------------------------------------------------------------------------

class AncHandler(
    private val cancelLevels: Boolean = false,
    private val dynamic: Boolean = false,
    private val voiceBoost: Boolean = false,
    /** Awareness also offers an adaptive level (FreeBuds Pro 5). */
    adaptiveAwareness: Boolean = false,
) : Handler("anc_global") {
    override val commands = setOf(Cmd.ANC_READ)
    override val ignored = setOf(Cmd.ANC_WRITE)
    override val core = true

    private var activeMode = AncMode.OFF

    val cancelLevelOptions: List<Int> =
        buildList {
            add(CancelLevel.COMFORT)
            add(CancelLevel.NORMAL)
            add(CancelLevel.ULTRA)
            if (dynamic) add(CancelLevel.DYNAMIC)
        }

    val awareLevelOptions: List<Int> =
        buildList {
            add(AwareLevel.VOICE_BOOST)
            add(AwareLevel.NORMAL)
            if (adaptiveAwareness) add(AwareLevel.ADAPTIVE)
        }

    override suspend fun onInit() {
        val reply = send(HuaweiPacket.read(Cmd.ANC_READ, 1, 2)) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        val data = packet.find(1)
        if (data.size != 2) return
        val level = data[0].toInt() and 0xFF
        val mode = data[1].toInt() and 0xFF
        activeMode = mode
        val options =
            when {
                mode == AncMode.CANCEL && cancelLevels -> cancelLevelOptions
                mode == AncMode.AWARE && voiceBoost -> awareLevelOptions
                else -> emptyList()
            }
        update { it.copy(anc = Anc(mode, if (options.isEmpty()) null else level, options)) }
    }

    /**
     * Switch mode. [preferredLevel] is applied together with the mode where the device supports levels,
     * otherwise the device restores the level it last used.
     */
    suspend fun setMode(mode: Int, preferredLevel: Int? = null) {
        val levelByte =
            when {
                mode == AncMode.OFF -> 0x00
                preferredLevel != null && mode == AncMode.CANCEL && cancelLevels -> preferredLevel
                preferredLevel != null && mode == AncMode.AWARE && voiceBoost -> preferredLevel
                else -> 0xFF
            }
        send(HuaweiPacket.change(Cmd.ANC_WRITE, 1 to byteArrayOf(mode.toByte(), levelByte.toByte())))
        onInit()
    }

    suspend fun setLevel(level: Int) {
        if (activeMode == AncMode.OFF) return
        send(HuaweiPacket.change(Cmd.ANC_WRITE, 1 to byteArrayOf(activeMode.toByte(), level.toByte())))
        onInit()
    }
}

/** Some models only notify about on-device ANC changes with a bare event; ask for the real state then. */
class AncLegacyChangeHandler : Handler("anc_change") {
    override val commands = setOf(Cmd.ANC_LEGACY_EVENT)

    override suspend fun onPackage(packet: HuaweiPacket) {
        val data = packet.find(1)
        if (data.size == 1 && data[0].toInt() in 0..2) {
            send(HuaweiPacket(Cmd.ANC_READ, listOf(1 to HuaweiPacket.EMPTY)))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Gestures
// ---------------------------------------------------------------------------------------------

internal val DEFAULT_TAP_OPTIONS =
    linkedMapOf(
        -1 to "tap_action_off",
        1 to "tap_action_pause",
        2 to "tap_action_next",
        7 to "tap_action_prev",
        0 to "tap_action_assistant",
    )

private val CALL_OPTIONS = linkedMapOf(-1 to "tap_action_off", 0 to "tap_action_answer")

private fun Map<Int, String>.toOptions() = map { ActionOption(it.key, it.value) }

/** Shared storage for gesture settings published to the UI. */
private fun Handler.publishAction(setting: ActionSetting) {
    session.update { it.copy(actions = it.actions + (setting.id to setting)) }
}

private fun Handler.currentAction(id: ActionId, fallbackOptions: List<ActionOption>) =
    session.state.value.actions[id] ?: ActionSetting(id, null, fallbackOptions)

/** Double / triple tap configuration, per earbud (plus an optional in-call action). */
class TapHandler(
    private val left: ActionId,
    private val right: ActionId,
    private val call: ActionId,
    private val readCommand: Int,
    private val writeCommand: Int,
    private val inCall: Boolean = false,
    private val optionsMap: Map<Int, String> = DEFAULT_TAP_OPTIONS,
    /** One setting shared by both earbuds: a write sets left and right together (FreeBuds 7). */
    private val linked: Boolean = false,
    /** Only offer actions we know, and don't wait for an ACK on writes (FreeBuds 7 often sends none). */
    private val knownOnly: Boolean = false,
) : Handler("gesture_${left.name.lowercase()}") {
    override val commands = setOf(readCommand, writeCommand)

    fun handles(id: ActionId) = id == left || id == right || (inCall && id == call)

    override suspend fun onInit() {
        val reply = send(HuaweiPacket.read(readCommand, 1, 2)) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        if (packet.command != readCommand) return
        val available = packet.find(3)
        val options =
            if (available.isNotEmpty()) {
                val seen = HashSet<String>()
                available.map { it.toInt() }
                    .filter { !knownOnly || it in optionsMap }
                    .map { ActionOption(it, optionsMap[it] ?: "code_$it") }
                    .filter { seen.add(it.key) }
                    .ifEmpty { optionsMap.toOptions() }
            } else {
                optionsMap.toOptions()
            }
        packet.find(1).singleSigned()?.let { publishAction(ActionSetting(left, it, options)) }
        // A linked setting is one value for both earbuds; like upstream, ignore the right earbud's own value.
        packet.find(if (linked) 1 else 2).singleSigned()?.let { publishAction(ActionSetting(right, it, options)) }
        if (inCall) {
            packet.find(4).singleSigned()?.let { publishAction(ActionSetting(call, it, CALL_OPTIONS.toOptions())) }
        }
    }

    suspend fun set(id: ActionId, code: Int) {
        val type =
            when (id) {
                left -> 1
                right -> 2
                call -> 4
                else -> return
            }
        val params = if (linked && id != call) arrayOf(1 to code, 2 to code) else arrayOf(type to code)
        send(
            if (knownOnly) {
                HuaweiPacket.changeNoWait(writeCommand, *params)
            } else {
                HuaweiPacket.change(writeCommand, *params)
            },
        )
        val targets = if (linked && id != call) listOf(left, right) else listOf(id)
        for (target in targets) {
            publishAction(currentAction(target, optionsMap.toOptions()).copy(current = code))
        }
    }
}

/** Long tap: action plus which noise control modes it cycles through, for models that split both. */
class LongTapSplitHandler(
    private val left: Boolean = true,
    private val right: Boolean = false,
    private val inCall: Boolean = false,
    private val anc: Boolean = true,
    extraOptions: Boolean = false,
    /** Offer "assistant" for the long press without the volume options (FreeBuds Pro 5). */
    assistant: Boolean = false,
    /** The in-call long press can reject the call instead of "answer" (FreeBuds 6i). */
    rejectCall: Boolean = false,
) : Handler("gesture_long_split") {
    override val commands =
        setOf(
            Cmd.LONG_TAP_SPLIT_READ_BASE,
            Cmd.LONG_TAP_SPLIT_READ_ANC,
            Cmd.LONG_TAP_SPLIT_WRITE_BASE,
            Cmd.LONG_TAP_SPLIT_WRITE_ANC,
        )

    private val longTapOptions =
        linkedMapOf(-1 to "tap_action_off", 10 to "tap_action_switch_anc").apply {
            if (assistant || extraOptions) put(0, "tap_action_assistant")
            if (extraOptions) {
                put(18, "tap_action_vol_up")
                put(19, "tap_action_vol_down")
            }
        }
    private val callOptions =
        linkedMapOf(-1 to "tap_action_off", 0 to (if (rejectCall) "tap_action_reject" else "tap_action_answer"))
    private val ancOptions =
        linkedMapOf(
            1 to "noise_control_off_on",
            2 to "noise_control_off_on_aw",
            3 to "noise_control_on_aw",
            4 to "noise_control_off_aw",
        )

    override suspend fun onInit() {
        send(HuaweiPacket.read(Cmd.LONG_TAP_SPLIT_READ_BASE, 1, 2))?.let { onPackage(it) }
        if (anc) send(HuaweiPacket.read(Cmd.LONG_TAP_SPLIT_READ_ANC, 1, 2))?.let { onPackage(it) }
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        val leftValue = packet.find(1).singleSigned()
        val rightValue = packet.find(2).singleSigned()
        val callValue = packet.find(4).singleSigned()
        when (packet.command) {
            Cmd.LONG_TAP_SPLIT_READ_BASE -> {
                if (leftValue != null && left) {
                    publishAction(ActionSetting(ActionId.LONG_LEFT, leftValue, longTapOptions.toOptions()))
                }
                if (rightValue != null && right) {
                    publishAction(ActionSetting(ActionId.LONG_RIGHT, rightValue, longTapOptions.toOptions()))
                }
                if (callValue != null && inCall) {
                    publishAction(ActionSetting(ActionId.LONG_CALL, callValue, callOptions.toOptions()))
                }
            }
            Cmd.LONG_TAP_SPLIT_READ_ANC -> {
                if (leftValue != null) {
                    publishAction(ActionSetting(ActionId.NOISE_CYCLE_LEFT, leftValue, ancOptions.toOptions()))
                }
                if (rightValue != null && right) {
                    publishAction(ActionSetting(ActionId.NOISE_CYCLE_RIGHT, rightValue, ancOptions.toOptions()))
                }
            }
        }
    }

    suspend fun set(id: ActionId, code: Int) {
        val packet =
            when (id) {
                ActionId.LONG_LEFT -> HuaweiPacket(Cmd.LONG_TAP_SPLIT_WRITE_BASE, listOf(1 to byteArrayOf(code.toByte())))
                ActionId.LONG_RIGHT -> HuaweiPacket(Cmd.LONG_TAP_SPLIT_WRITE_BASE, listOf(2 to byteArrayOf(code.toByte())))
                ActionId.LONG_CALL -> HuaweiPacket(Cmd.LONG_TAP_SPLIT_WRITE_BASE, listOf(4 to byteArrayOf(code.toByte())))
                ActionId.NOISE_CYCLE_LEFT -> HuaweiPacket(Cmd.LONG_TAP_SPLIT_WRITE_ANC, listOf(1 to byteArrayOf(code.toByte())))
                ActionId.NOISE_CYCLE_RIGHT -> HuaweiPacket(Cmd.LONG_TAP_SPLIT_WRITE_ANC, listOf(2 to byteArrayOf(code.toByte())))
                else -> return
            }
        send(packet)
        val options =
            when (id) {
                ActionId.LONG_CALL -> callOptions
                ActionId.NOISE_CYCLE_LEFT, ActionId.NOISE_CYCLE_RIGHT -> ancOptions
                else -> longTapOptions
            }.toOptions()
        publishAction(currentAction(id, options).copy(current = code))
    }
}

/** Single long tap setting shared by both earbuds (FreeLace Pro). */
class LongTapLegacyHandler : Handler("gesture_long") {
    override val commands = setOf(Cmd.LONG_TAP_LEGACY_READ)
    override val ignored = setOf(Cmd.LONG_TAP_LEGACY_WRITE)

    private val options =
        linkedMapOf(
            -1 to "noise_control_disabled",
            3 to "noise_control_off_on",
            5 to "noise_control_off_on_aw",
            6 to "noise_control_on_aw",
            9 to "noise_control_off_an",
        )

    override suspend fun onInit() {
        val reply = send(HuaweiPacket.read(Cmd.LONG_TAP_LEGACY_READ, 1, 2)) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        packet.find(1).singleSigned()?.let { publishAction(ActionSetting(ActionId.LONG_LEGACY, it, options.toOptions())) }
    }

    suspend fun set(code: Int) {
        val reply = send(HuaweiPacket.change(Cmd.LONG_TAP_LEGACY_WRITE, 1 to code, 2 to code))
        if (reply == null || reply.find(2).firstOrNull()?.toInt() == 0) {
            publishAction(currentAction(ActionId.LONG_LEGACY, options.toOptions()).copy(current = code))
        }
    }
}

/** Swipe gesture on the stem (volume control). */
class SwipeHandler : Handler("gesture_swipe") {
    override val commands = setOf(Cmd.SWIPE_READ, Cmd.SWIPE_WRITE)

    private val options = linkedMapOf(-1 to "tap_action_off", 0 to "tap_action_change_volume")

    override suspend fun onInit() {
        val reply = send(HuaweiPacket.read(Cmd.SWIPE_READ, 1, 2)) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        if (packet.command != Cmd.SWIPE_READ) return
        val value = packet.find(1).singleSigned()
        publishAction(ActionSetting(ActionId.SWIPE, value, options.toOptions()))
    }

    suspend fun set(code: Int) {
        send(HuaweiPacket.change(Cmd.SWIPE_WRITE, 1 to code, 2 to code))
        publishAction(currentAction(ActionId.SWIPE, options.toOptions()).copy(current = code))
    }
}

/**
 * Pinch gestures on the stem (FreeBuds 7): once = play / pause, twice = next, three times = previous.
 * The earbuds do not report these toggles, so the app shows the assumed state and only writes changes.
 */
class PinchHandler : Handler("gesture_pinch") {
    override val commands = setOf(Cmd.PINCH_READ)
    override val ignored = setOf(Cmd.PINCH_WRITE)

    private class Slot(val index: Int, val enabledCode: Int, val key: String)

    private val slots =
        linkedMapOf(
            ActionId.PINCH_PLAY_PAUSE to Slot(0, 2, "tap_action_pause"),
            ActionId.PINCH_NEXT to Slot(1, 4, "tap_action_next"),
            ActionId.PINCH_PREV to Slot(2, 3, "tap_action_prev"),
        )

    private fun options(slot: Slot) = listOf(ActionOption(slot.enabledCode, slot.key), ActionOption(-1, "tap_action_off"))

    override suspend fun onInit() {
        for ((id, slot) in slots) publishAction(ActionSetting(id, slot.enabledCode, options(slot)))
    }

    suspend fun set(id: ActionId, code: Int) {
        val slot = slots[id] ?: return
        val action = if (code == -1) 0xFF else slot.enabledCode
        send(HuaweiPacket.changeNoWait(Cmd.PINCH_WRITE, 1 to slot.index, 2 to PINCH_CONTEXT_MEDIA, 3 to action, 4 to action))
        publishAction(ActionSetting(id, if (code == -1) -1 else slot.enabledCode, options(slot)))
    }

    private companion object {
        const val PINCH_CONTEXT_MEDIA = 0x02
    }
}

/** One configurable pinch gesture of [PinchExtHandler]. [right] is null when only one earbud is shown. */
class PinchSpec(
    val left: ActionId,
    val right: ActionId?,
    val gestureType: Int,
    val scene: Int,
    val options: Map<Int, String>,
    /** One setting for both earbuds. */
    val shared: Boolean = false,
)

/**
 * Pinch-in-call and pinch-and-hold gestures (FreeBuds Pro 5). Every gesture is addressed by its type and
 * scene; the earbuds answer reads with the current action in parameter 3 (left) and 4 (right).
 */
class PinchExtHandler(private val specs: List<PinchSpec>) : Handler("gesture_pinch_ext") {
    override val commands = setOf(Cmd.PINCH_READ)
    override val ignored = setOf(Cmd.PINCH_WRITE)

    fun handles(id: ActionId) = specs.any { it.left == id || it.right == id }

    override suspend fun onInit() {
        for (spec in specs) {
            send(HuaweiPacket.change(Cmd.PINCH_READ, 1 to spec.gestureType, 2 to spec.scene))?.let { onPackage(it) }
        }
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        if (packet.command != Cmd.PINCH_READ) return
        val spec =
            specs.firstOrNull {
                packet.find(1).singleSigned() == it.gestureType && packet.find(2).singleSigned() == it.scene
            } ?: return
        val leftValue = packet.find(3).singleSigned()
        val rightValue = packet.find(4).singleSigned()
        val options = spec.options.toOptions()
        if (spec.shared) {
            (leftValue ?: rightValue)?.let { publishAction(ActionSetting(spec.left, it, options)) }
        } else {
            leftValue?.let { publishAction(ActionSetting(spec.left, it, options)) }
            if (spec.right != null) rightValue?.let { publishAction(ActionSetting(spec.right, it, options)) }
        }
    }

    suspend fun set(id: ActionId, code: Int) {
        val spec = specs.firstOrNull { it.left == id || it.right == id } ?: return
        val params =
            when {
                spec.shared -> arrayOf(1 to spec.gestureType, 2 to spec.scene, 3 to code, 4 to code)
                id == spec.left -> arrayOf(1 to spec.gestureType, 2 to spec.scene, 3 to code)
                else -> arrayOf(1 to spec.gestureType, 2 to spec.scene, 4 to code)
            }
        send(HuaweiPacket.change(Cmd.PINCH_WRITE, *params))
        publishAction(ActionSetting(id, code, spec.options.toOptions()))
    }
}

/** Double press of the power button (FreeLace Pro). */
class PowerButtonHandler : Handler("gesture_power") {
    override val commands = setOf(Cmd.DUAL_TAP_READ, Cmd.DUAL_TAP_WRITE)

    private val options = linkedMapOf(-1 to "tap_action_off", 12 to "tap_action_switch_device")

    override suspend fun onInit() {
        val reply = send(HuaweiPacket.read(Cmd.DUAL_TAP_READ, 1, 2)) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        if (packet.command != Cmd.DUAL_TAP_READ) return
        publishAction(ActionSetting(ActionId.POWER, packet.find(1).singleSigned(), options.toOptions()))
    }

    suspend fun set(code: Int) {
        send(HuaweiPacket.change(Cmd.DUAL_TAP_WRITE, 1 to code, 2 to code))
        publishAction(currentAction(ActionId.POWER, options.toOptions()).copy(current = code))
    }
}

// ---------------------------------------------------------------------------------------------
// Simple settings
// ---------------------------------------------------------------------------------------------

/** Pause playback when an earbud is taken out (wear detection). */
class AutoPauseHandler : Handler("tws_auto_pause") {
    override val commands = setOf(Cmd.AUTO_PAUSE_READ, Cmd.AUTO_PAUSE_WRITE)

    override suspend fun onInit() {
        val reply = send(HuaweiPacket.read(Cmd.AUTO_PAUSE_READ, 1)) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        if (packet.command != Cmd.AUTO_PAUSE_READ) return
        packet.find(1).singleSigned()?.let { value -> update { it.copy(autoPause = value == 1) } }
    }

    suspend fun set(enabled: Boolean) {
        send(HuaweiPacket.change(Cmd.AUTO_PAUSE_WRITE, 1 to if (enabled) 1 else 0))
        update { it.copy(autoPause = enabled) }
    }
}

class LowLatencyHandler : Handler("low_latency") {
    override val commands = setOf(Cmd.LOW_LATENCY)

    override suspend fun onInit() {
        val reply = send(HuaweiPacket.read(Cmd.LOW_LATENCY, 2)) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        val value = packet.find(2).singleSigned() ?: return
        update { it.copy(lowLatency = value == 1) }
    }

    suspend fun set(enabled: Boolean) {
        send(HuaweiPacket.change(Cmd.LOW_LATENCY, 1 to if (enabled) 1 else 0))
        delay(1000)
        onInit()
    }
}

class SoundQualityHandler : Handler("config_sound_quality") {
    override val commands = setOf(Cmd.SOUND_QUALITY_READ)
    override val ignored = setOf(Cmd.SOUND_QUALITY_WRITE)

    override suspend fun onInit() {
        val reply = send(HuaweiPacket.read(Cmd.SOUND_QUALITY_READ, 1)) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        val value = packet.find(2).singleSigned() ?: return
        update { it.copy(soundQuality = SoundQuality.fromCode(value)) }
    }

    suspend fun set(quality: SoundQuality) {
        send(HuaweiPacket.change(Cmd.SOUND_QUALITY_WRITE, 1 to quality.code))
        onInit()
    }
}

/** Last known wear state per device address, so a reconnect does not forget it (the earbuds only push changes). */
object InEarCache {
    private val states = java.util.concurrent.ConcurrentHashMap<String, Pair<Int?, Int?>>()

    fun get(address: String?): Pair<Int?, Int?>? = address?.let { states[it] }

    fun put(address: String?, left: Int?, right: Int?) {
        if (address != null) states[address] = left to right
    }

    fun clear(address: String) {
        states.remove(address)
    }
}

/**
 * In-ear detection, pushed by the device when it changes. Tracks each earbud separately.
 *
 * Newer models (seen on the FreeBuds Pro 4) send four values where the first is the left earbud and the
 * third the right one; older models send just two (left, right). 1 means in ear.
 */
class InEarHandler(
    /**
     * Upstream reads the wear state of this model (FreeBuds 7i, Pro 5), which tells its layout: parameters 1 and 2
     * are the worn flags of left and right, 3 and 4 say whether each one is in the case. Other models keep the
     * layout seen on the Pro 4. The app itself asks every model; those that do not answer stay silent.
     */
    private val read: Boolean = false,
    /** Upstream also asks this model for parameters 3 and 4. The app always does, so it means the same as [read]. */
    private val inCase: Boolean = false,
) : Handler("tws_in_ear") {
    override val commands = setOf(Cmd.IN_EAR_EVENT, Cmd.IN_EAR_EVENT_2)

    // Not every model answers a read: do not hold up the other handlers waiting for it.
    override val initTimeoutMs = 1500L
    override val initAttempts = 1

    override suspend fun onInit() {
        // Start from what we knew before this connection, if anything: the earbuds only push changes.
        InEarCache.get(session.deviceAddress)?.let { (left, right) -> publish(left, right) }
        // Ask for the current state; models that do not support it simply stay silent.
        try {
            session.send(HuaweiPacket.read(Cmd.IN_EAR_EVENT_2, 1, 2, 3, 4))?.let { apply(it) }
        } catch (_: ProtocolTimeoutException) {
        }
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        // Keep the raw message so what the earbuds really send can be inspected in Device information.
        session.recordMessage("in-ear $packet")
        apply(packet)
    }

    private fun apply(packet: HuaweiPacket) {
        if (packet.command == Cmd.IN_EAR_EVENT_2 && (read || inCase)) {
            applyWithCase(packet)
            return
        }
        if (packet.command == Cmd.IN_EAR_EVENT_2) {
            val modern = packet.params.containsKey(3)
            val first = packet.find(1)
            val second = packet.find(if (modern) 3 else 2)
            // Either value may arrive on its own; keep the other earbud's last known value.
            val current = session.state.value
            val left = if (first.size == 1) first[0].toInt() else current.earLeft
            val right = if (second.size == 1) second[0].toInt() else current.earRight
            publish(left, right)
            return
        }
        val value = packet.find(8, 9)
        if (value.size == 1) {
            val worn = if (value[0].toInt() == 1) 1 else 0
            publish(worn, worn)
        }
    }

    /** Upstream's rule: at least one earbud worn, and every earbud that is not worn is in its case. */
    private fun applyWithCase(packet: HuaweiPacket) {
        val worn = listOf(packet.find(1), packet.find(2))
        val cased = listOf(packet.find(3), packet.find(4))
        val current = session.state.value
        val left = if (worn[0].size == 1) worn[0][0].toInt() else current.earLeft
        val right = if (worn[1].size == 1) worn[1][0].toInt() else current.earRight
        val caseKnown = cased.all { it.size == 1 }
        val inEar =
            if (caseKnown) {
                val wornNow = listOf(left == 1, right == 1)
                val casedNow = cased.map { it[0].toInt() == 1 }
                wornNow.any { it } && wornNow.indices.all { wornNow[it] || casedNow[it] }
            } else {
                null
            }
        publish(left, right, inEar)
    }

    private fun publish(left: Int?, right: Int?, inEarOverride: Boolean? = null) {
        InEarCache.put(session.deviceAddress, left, right)
        update {
            it.copy(
                earLeft = left,
                earRight = right,
                inEar = inEarOverride ?: if (left == null && right == null) null else left == 1 && right == 1,
            )
        }
    }
}

/** Language of the voice prompts played by the earbuds. */
class VoiceLanguageHandler : Handler("voice_language") {
    override val commands = setOf(Cmd.VOICE_LANGUAGE_READ)
    override val ignored = setOf(Cmd.VOICE_LANGUAGE_SET)

    override suspend fun onInit() {
        val reply = send(HuaweiPacket.read(Cmd.VOICE_LANGUAGE_READ, 1, 2)) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        val locales = packet.find(3)
        if (locales.size > 1) {
            val list = locales.toString(Charsets.UTF_8).split(",").filter { it.isNotBlank() }
            update { it.copy(voiceLanguages = list) }
        }
    }

    suspend fun set(language: String) {
        send(HuaweiPacket.change(Cmd.VOICE_LANGUAGE_SET, 1 to language, 2 to 1))
    }
}
