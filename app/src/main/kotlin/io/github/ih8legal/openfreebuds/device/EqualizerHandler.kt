package io.github.ih8legal.openfreebuds.device

import io.github.ih8legal.openfreebuds.protocol.HuaweiPacket
import io.github.ih8legal.openfreebuds.protocol.hexToBytes
import kotlinx.coroutines.delay

private class PresetRow(val id: Int?, val label: String, val data: ByteArray?)

/**
 * Built-in and custom equalizer presets. Port of `OfbHuaweiEqualizerPresetHandler`.
 *
 * @param presets predefined built-in presets (id to name), or null to ask the device which exist
 * @param custom whether the device stores custom presets
 * @param fakeBuiltIn expose Symphony / Hi-Fi Live as device built-ins
 * @param noRead the device never answers read requests (legacy)
 */
class EqualizerHandler(
    presets: Map<Int, String>? = null,
    private val custom: Boolean = false,
    private val fakeBuiltIn: Boolean = false,
    private val noRead: Boolean = false,
    private val customRows: Int = 10,
    private val customMax: Int = 3,
    /**
     * Presets the device only takes as one exact frame captured from the official app (preset id to the
     * frame as hex). Like upstream, the frame is sent as it is and no reply is awaited.
     */
    private val rawPresets: Map<Int, String> = emptyMap(),
    /** Custom presets the earbuds report whose name contains one of these (any case) are not shown. */
    private val hideLabels: List<String> = emptyList(),
) : Handler("config_eq") {
    override val commands = setOf(Cmd.EQ_READ)
    override val ignored = setOf(Cmd.EQ_WRITE)

    private val predefined = presets != null
    private val defaults = ArrayList<PresetRow>()
    private val overrides = HashMap<Int, ByteArray>()
    private var rows: MutableList<PresetRow>
    private var changesSaved = true
    private var rollback: ByteArray? = null
    private var currentLabel: String? = null

    init {
        presets?.forEach { (id, name) -> defaults += PresetRow(id, "equalizer_preset_$name", null) }
        if (fakeBuiltIn) {
            FAKE.forEach { defaults += PresetRow(it.id, it.label, null) }
            FAKE.forEach { overrides[it.id] = it.hex.hexToBytes() }
        } else if (custom) {
            FAKE.forEach { defaults += PresetRow(null, it.label, it.hex.hexToBytes()) }
        }
        rows = ArrayList(defaults)
    }

    override suspend fun onInit() {
        if (noRead) {
            publish(current = "", bands = null)
            return
        }
        val reply = send(HuaweiPacket.read(Cmd.EQ_READ, 1, 2, 3, 4, 5, 6, 7, 8)) ?: return
        onPackage(reply)
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        val available = packet.find(3)
        rows = ArrayList()
        if (!predefined && available.isNotEmpty()) {
            for (b in available) {
                val id = b.toInt() and 0xFF
                rows += PresetRow(id, KNOWN[id] ?: "preset_$id", null)
            }
        }
        rows.addAll(defaults)

        val customModes = packet.find(8)
        if (custom && customModes.isNotEmpty()) {
            var offset = 0
            while (offset < customModes.size) {
                parseCustom(customModes.copyOfRange(offset, minOf(offset + 36, customModes.size)))?.let { row ->
                    if (hideLabels.none { row.label.contains(it, ignoreCase = true) }) rows += row
                }
                offset += 36
            }
        }

        var current: String? = currentLabel
        var bands: List<Int>? = null
        packet.find(2).singleSigned()?.let { id ->
            current = "unknown_$id"
            rows.firstOrNull { it.id == id }?.let { row ->
                current = row.label
                bands = row.data?.toBands()
            }
        }
        publish(current, bands)
    }

    private fun parseCustom(chunk: ByteArray): PresetRow? {
        if (chunk.size < 2) return null
        val count = chunk[1].toInt() and 0xFF
        if (chunk.size < 2 + count) return null
        val data = chunk.copyOfRange(2, 2 + count)
        val labelBytes = chunk.copyOfRange(2 + count, chunk.size)
        val end = labelBytes.indexOf(0.toByte()).let { if (it < 0) labelBytes.size else it }
        return PresetRow(chunk[0].toInt() and 0xFF, String(labelBytes, 0, end, Charsets.UTF_8), data)
    }

    private fun publish(current: String?, bands: List<Int>?) {
        currentLabel = current
        val currentRow = rows.firstOrNull { it.label == current }
        val eq =
            Equalizer(
                presets = rows.map { row -> EqPreset(row.id, row.label, row.data?.toBands()) },
                current = current,
                bands = bands ?: currentRow?.data?.toBands(),
                saved = changesSaved,
                maxCustom = if (custom) customMax else 0,
                templates = if (custom && !fakeBuiltIn) FAKE.map { it.label } else emptyList(),
                canEditCurrent = custom && currentRow?.data != null && currentRow.id != null,
            )
        update { it.copy(equalizer = eq) }
    }

    private fun payload(id: Int, label: String, data: ByteArray, action: Int): Array<Pair<Int, Any>> =
        arrayOf(
            1 to id,
            2 to data.size,
            3 to data,
            // The built-in Symphony / Hi-Fi presets are labelled with their id, like HUAWEI AI Life does.
            4 to (if (FAKE.any { it.id == id }) (id and 0xFF).toString() else fitLabel(label)),
            5 to action,
        )

    /**
     * Select a preset by label. An unknown label creates a new custom preset with that name, shortened to what the
     * earbuds can store; if a preset with the shortened name already exists, that one is selected instead.
     */
    suspend fun selectPreset(requested: String) {
        val label = if (rows.any { it.label == requested }) requested else fitLabel(requested)
        val candidates = rows.filter { it.label == label }
        val customIds = rows.filter { it.data != null && it.id != null }.map { it.id!! }
        var modeId = 0
        var modeLabel = label
        var modeData: ByteArray?
        val create: Boolean
        if (candidates.isEmpty()) {
            modeData = rows.firstOrNull { it.label == currentLabel }?.data ?: ByteArray(customRows)
            create = true
        } else if (candidates[0].id == null) {
            modeId = 0
            modeData = candidates[0].data
            modeLabel = COPY_NAME[label] ?: label
            create = true
        } else {
            modeId = candidates[0].id!!
            modeData = overrides[modeId] ?: candidates[0].data
            create = false
        }

        if (create) {
            if (!custom) throw NotSupportedException("Device does not support custom equalizer presets")
            if (customIds.size >= customMax) throw TooManyItemsException()
            modeId = 100
            while (modeId in customIds) modeId++
            rows += PresetRow(modeId, modeLabel, modeData)
        }

        val finalData = modeData
        val raw =
            if (create) {
                null
            } else {
                rawPresets[modeId]?.let { hex ->
                    HuaweiPacket.fromBytes(hex.hexToBytes()) ?: throw IllegalStateException("Invalid raw equalizer frame for preset $modeId")
                }
            }
        var packet =
            if (raw != null) {
                HuaweiPacket.changeNoWait(Cmd.EQ_WRITE, *raw.params.map { it.key to it.value }.toTypedArray())
            } else if (finalData != null) {
                HuaweiPacket.change(Cmd.EQ_WRITE, *payload(modeId, modeLabel, finalData, 1))
            } else {
                HuaweiPacket.change(Cmd.EQ_WRITE, 1 to modeId)
            }
        changesSaved = true
        if (noRead) packet = HuaweiPacket(packet.command, packet.params.map { it.key to it.value })
        send(packet)
        if (noRead) publish(modeLabel, null) else onInit()
    }

    /** Apply new band gains to the current custom preset (not persisted until [save]). */
    suspend fun changeBands(bands: List<Int>) {
        val row = rows.firstOrNull { it.label == currentLabel } ?: return
        val id = row.id ?: return
        if (row.data == null) return
        val data = ByteArray(bands.size) { bands[it].toByte() }
        if (changesSaved) rollback = row.data
        send(HuaweiPacket.change(Cmd.EQ_WRITE, *payload(id, row.label, data, 1)))
        val index = rows.indexOf(row)
        rows[index] = PresetRow(id, row.label, data)
        changesSaved = false
        publish(currentLabel, bands)
    }

    /** Persist the edited bands (save = true) or restore the stored ones. */
    suspend fun save(save: Boolean) {
        val row = rows.firstOrNull { it.label == currentLabel } ?: return
        val id = row.id ?: return
        val data = (if (save) row.data else rollback) ?: return
        send(HuaweiPacket.change(Cmd.EQ_WRITE, *payload(id, row.label, data, 1)))
        rows[rows.indexOf(row)] = PresetRow(id, row.label, data)
        changesSaved = true
        publish(currentLabel, data.toBands())
    }

    suspend fun deleteCurrent() {
        val row = rows.firstOrNull { it.label == currentLabel } ?: return
        val id = row.id ?: return
        val data = row.data ?: return
        send(HuaweiPacket.change(Cmd.EQ_WRITE, *payload(id, row.label, data, 2)))
        delay(300)
        onInit()
    }

    private fun ByteArray.toBands(): List<Int> = map { it.toInt() }

    private class Fake(val id: Int, val label: String, val hex: String)

    companion object {
        internal const val MAX_LABEL_BYTES = 24

        /** The earbuds keep labels in a 24 byte field and silently drop writes with a longer one. */
        internal fun fitLabel(label: String): String {
            var text = label
            while (text.toByteArray(Charsets.UTF_8).size > MAX_LABEL_BYTES) {
                text = text.substring(0, text.offsetByCodePoints(text.length, -1))
            }
            return text
        }

        private val KNOWN =
            mapOf(
                1 to "equalizer_preset_default",
                2 to "equalizer_preset_hardbass",
                3 to "equalizer_preset_treble",
                5 to "equalizer_preset_default",
                9 to "equalizer_preset_voices",
            )
        private val FAKE =
            listOf(
                Fake(-56, "equalizer_preset_symphony", "0f0f0afb0f190ffb322d"),
                Fake(-55, "equalizer_preset_hi_fi_live", "fb141e0a0000e7f60a00"),
            )
        private val COPY_NAME =
            mapOf(
                "equalizer_preset_symphony" to "Symphony (copy)",
                "equalizer_preset_hi_fi_live" to "Hi-Fi Live (copy)",
            )
    }
}
