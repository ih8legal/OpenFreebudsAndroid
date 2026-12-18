package io.github.ih8legal.openfreebuds.device

/**
 * Which handlers and RFCOMM channel a given earbud model needs. Ported from OpenFreebuds' `per_model`;
 * most profiles are generated from upstream by `.github/scripts/gen_profiles.py` (see [GeneratedProfiles]).
 */
class DeviceProfile(
    val id: String,
    val title: String,
    /** RFCOMM channel of the Huawei protocol. */
    val channel: Int,
    val connectDelayMs: Long = 0,
    private val factory: () -> List<Handler>,
) {
    fun createHandlers(): List<Handler> = factory()
}

/** Double tap handler as the generated profiles configure it. */
internal fun doubleTap(
    inCall: Boolean = false,
    linked: Boolean = false,
    knownOnly: Boolean = false,
    optionsMap: Map<Int, String>? = null,
) = TapHandler(
    left = ActionId.DOUBLE_LEFT,
    right = ActionId.DOUBLE_RIGHT,
    call = ActionId.DOUBLE_CALL,
    readCommand = Cmd.DUAL_TAP_READ,
    writeCommand = Cmd.DUAL_TAP_WRITE,
    inCall = inCall,
    optionsMap = optionsMap ?: DEFAULT_TAP_OPTIONS,
    linked = linked,
    knownOnly = knownOnly,
)

/** Triple tap handler as the generated profiles configure it. */
internal fun tripleTap(
    inCall: Boolean = false,
    linked: Boolean = false,
    knownOnly: Boolean = false,
    optionsMap: Map<Int, String>? = null,
) = TapHandler(
    left = ActionId.TRIPLE_LEFT,
    right = ActionId.TRIPLE_RIGHT,
    call = ActionId.TRIPLE_CALL,
    readCommand = Cmd.TRIPLE_TAP_READ,
    writeCommand = Cmd.TRIPLE_TAP_WRITE,
    inCall = inCall,
    optionsMap = optionsMap ?: DEFAULT_TAP_OPTIONS,
    linked = linked,
    knownOnly = knownOnly,
)

object Profiles {
    /** Bluetooth device names the original project recognises; hand ported profiles win over generated ones. */
    private val byName: Map<String, DeviceProfile> =
        LinkedHashMap<String, DeviceProfile>().apply {
            putAll(GeneratedProfiles.byName)
            putAll(ManualProfiles.byName)
        }

    /** All distinct profiles, for the manual profile picker. */
    val all: List<DeviceProfile> = byName.values.distinct()

    fun byId(id: String?): DeviceProfile? = all.firstOrNull { it.id == id }

    private fun norm(text: String) = text.lowercase().filter { it.isLetterOrDigit() }

    /** Same names without the vendor prefix, so "FreeBuds Pro 4" and "HUAWEI FreeBuds Pro4" both match. */
    private val byNormalizedName: Map<String, DeviceProfile> =
        buildMap {
            for ((name, profile) in byName) {
                put(norm(name), profile)
                if (name.startsWith("HUAWEI ")) put(norm(name.removePrefix("HUAWEI ")), profile)
            }
        }

    /** True when [name] is a device name we know exactly (no fuzzy matching); used to check the device docs. */
    fun knowsExactly(name: String): Boolean = byNormalizedName.containsKey(norm(name))

    /**
     * Match a Bluetooth name ignoring case, spaces and punctuation: exact first, then the longest known
     * name contained in it (so renamed devices like "Alice's FreeBuds Pro 4" still work).
     */
    fun forBluetoothName(name: String?): DeviceProfile? {
        val n = norm(name.orEmpty())
        if (n.isEmpty()) return null
        byNormalizedName[n]?.let { return it }
        return byNormalizedName.entries
            .filter { n.contains(it.key) }
            .maxByOrNull { it.key.length }
            ?.value
    }
}
