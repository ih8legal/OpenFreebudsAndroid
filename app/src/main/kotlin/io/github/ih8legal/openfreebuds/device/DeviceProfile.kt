package io.github.ih8legal.openfreebuds.device

/** Which handlers and RFCOMM channel a given earbud model needs. Ported from OpenFreebuds' `per_model`. */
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

private val EQ_BASIC = mapOf(1 to "default", 2 to "hardbass", 3 to "treble")
private val EQ_VOICES = mapOf(1 to "default", 2 to "hardbass", 3 to "treble", 9 to "voices")

object Profiles {
    private fun anc(levels: Boolean = false, dynamic: Boolean = false, voice: Boolean = false) = AncHandler(levels, dynamic, voice)

    private fun double(inCall: Boolean = false) =
        TapHandler(ActionId.DOUBLE_LEFT, ActionId.DOUBLE_RIGHT, ActionId.DOUBLE_CALL, Cmd.DUAL_TAP_READ, Cmd.DUAL_TAP_WRITE, inCall)

    private fun triple() =
        TapHandler(ActionId.TRIPLE_LEFT, ActionId.TRIPLE_RIGHT, ActionId.TRIPLE_CALL, Cmd.TRIPLE_TAP_READ, Cmd.TRIPLE_TAP_WRITE)

    val freeBuds3 =
        DeviceProfile("freebuds_3", "HUAWEI FreeBuds 3", 1) {
            listOf(
                DropLogsHandler(),
                InfoHandler(),
                InEarHandler(),
                BatteryHandler(),
                TapHandler(
                    ActionId.DOUBLE_LEFT, ActionId.DOUBLE_RIGHT, ActionId.DOUBLE_CALL,
                    Cmd.DUAL_TAP_READ, Cmd.DUAL_TAP_WRITE, false, FREEBUDS_3_TAP_OPTIONS,
                ),
                VoiceLanguageHandler(),
            )
        }

    val freeBuds4i =
        DeviceProfile("freebuds_4i", "HUAWEI FreeBuds 4i / HONOR Earbuds 2", 16) {
            listOf(
                DropLogsHandler(), InfoHandler(), InEarHandler(), anc(), BatteryHandler(), double(),
                LongTapSplitHandler(), AutoPauseHandler(), VoiceLanguageHandler(),
            )
        }

    val freeBuds5i =
        DeviceProfile("freebuds_5i", "HUAWEI FreeBuds 5i", 16) {
            listOf(
                InfoHandler(), InEarHandler(), BatteryHandler(), anc(levels = true, dynamic = true),
                double(inCall = true), triple(), LongTapSplitHandler(right = true), SwipeHandler(),
                AutoPauseHandler(), SoundQualityHandler(), LowLatencyHandler(),
                EqualizerHandler(presets = EQ_VOICES), VoiceLanguageHandler(), DualConnectHandler(),
            )
        }

    val freeBuds6i =
        DeviceProfile("freebuds_6i", "HUAWEI FreeBuds 6i", 1) {
            listOf(
                InfoHandler(), InEarHandler(), BatteryHandler(), anc(levels = true, dynamic = true),
                double(inCall = true), triple(), LongTapSplitHandler(right = true), SwipeHandler(),
                AutoPauseHandler(), SoundQualityHandler(), LowLatencyHandler(),
                EqualizerHandler(presets = EQ_VOICES, fakeBuiltIn = true, custom = true),
                VoiceLanguageHandler(), DualConnectHandler(autoConnect = false),
            )
        }

    val freeBudsPro =
        DeviceProfile("freebuds_pro", "HUAWEI FreeBuds Pro", 1) {
            listOf(
                InfoHandler(), InEarHandler(), BatteryHandler(), anc(levels = true, dynamic = true, voice = true),
                SwipeHandler(), LongTapSplitHandler(right = true), VoiceLanguageHandler(), DualConnectHandler(),
            )
        }

    val freeBudsPro2 =
        DeviceProfile("freebuds_pro_2", "HUAWEI FreeBuds Pro 2", 1) {
            listOf(
                InfoHandler(), InEarHandler(), BatteryHandler(), anc(levels = true),
                LongTapSplitHandler(right = true), SwipeHandler(), AutoPauseHandler(), SoundQualityHandler(),
                EqualizerHandler(presets = EQ_BASIC), DualConnectHandler(), VoiceLanguageHandler(),
            )
        }

    /** Also used for FreeBuds Pro 4 and FreeClip. */
    val freeBudsPro3 =
        DeviceProfile("freebuds_pro_3", "HUAWEI FreeBuds Pro 3 / Pro 4", 1) {
            listOf(
                InfoHandler(), anc(levels = true, dynamic = true, voice = true), BatteryHandler(),
                SoundQualityHandler(), AutoPauseHandler(), DualConnectHandler(), InEarHandler(),
                VoiceLanguageHandler(), double(), LongTapSplitHandler(right = true), SwipeHandler(),
                LowLatencyHandler(), EqualizerHandler(custom = true),
            )
        }

    val freeBudsPro5 =
        DeviceProfile("freebuds_pro_5", "HUAWEI FreeBuds Pro 5", 1) {
            listOf(
                InfoHandler(), anc(levels = true, dynamic = true, voice = true), BatteryHandler(),
                SoundQualityHandler(), AutoPauseHandler(), DualConnectHandler(), InEarHandler(),
                VoiceLanguageHandler(), double(), LongTapSplitHandler(right = true), SwipeHandler(),
                LowLatencyHandler(), EqualizerHandler(custom = true),
            )
        }

    val freeBudsSe =
        DeviceProfile("freebuds_se", "HUAWEI FreeBuds SE", 16) {
            listOf(DropLogsHandler(), InfoHandler(), BatteryHandler(), double())
        }

    val freeBudsSe2 =
        DeviceProfile("freebuds_se_2", "HUAWEI FreeBuds SE 2", 1) {
            listOf(
                DropLogsHandler(), InfoHandler(), BatteryHandler(), double(inCall = true), triple(),
                LongTapSplitHandler(left = false, anc = false, inCall = true),
                EqualizerHandler(presets = EQ_VOICES), LowLatencyHandler(),
            )
        }

    val freeBudsSe4 =
        DeviceProfile("freebuds_se_4", "HUAWEI FreeBuds SE 4 ANC", 1) {
            listOf(
                DropLogsHandler(), InfoHandler(), BatteryHandler(), anc(levels = true, dynamic = true),
                double(inCall = true), triple(), LongTapSplitHandler(right = true, extraOptions = true),
                EqualizerHandler(presets = EQ_VOICES), LowLatencyHandler(),
            )
        }

    val freeBudsStudio =
        DeviceProfile("freebuds_studio", "HUAWEI FreeBuds Studio", 1) {
            listOf(
                InfoHandler(), BatteryHandler(tws = false), anc(levels = true, dynamic = true, voice = true),
                AutoPauseHandler(), EqualizerHandler(presets = EQ_BASIC, noRead = true),
            )
        }

    val freeClip2 =
        DeviceProfile("freeclip_2", "HUAWEI FreeClip 2", 1) {
            listOf(
                InfoHandler(), BatteryHandler(), AutoPauseHandler(), double(), triple(),
                LongTapSplitHandler(extraOptions = true), SwipeHandler(),
                EqualizerHandler(presets = mapOf(1 to "default", 2 to "hardbass", 3 to "treble", 9 to "voice")),
                SoundQualityHandler(), LowLatencyHandler(), InEarHandler(), VoiceLanguageHandler(), DualConnectHandler(),
            )
        }

    val honorEarbudsS2 =
        DeviceProfile("honor_earbuds_s2", "HONOR Earbuds S2", 1) {
            listOf(DropLogsHandler(), InfoHandler(), InEarHandler(), anc(levels = true), BatteryHandler(), VoiceLanguageHandler())
        }

    val freeLacePro =
        DeviceProfile("freelace_pro", "HUAWEI FreeLace Pro", 16, connectDelayMs = 2000) {
            listOf(
                InfoHandler(), BatteryHandler(), anc(levels = true), AncLegacyChangeHandler(),
                PowerButtonHandler(), LongTapLegacyHandler(), VoiceLanguageHandler(),
            )
        }

    val freeLacePro2 =
        DeviceProfile("freelace_pro_2", "HUAWEI FreeLace Pro 2", 1) {
            listOf(
                InfoHandler(), BatteryHandler(tws = false), anc(levels = true, dynamic = true, voice = true),
                LongTapSplitHandler(), VoiceLanguageHandler(), EqualizerHandler(custom = true),
                SoundQualityHandler(), LowLatencyHandler(), DualConnectHandler(autoConnect = false),
            )
        }

    /** Bluetooth device names the original project recognises. */
    private val byName: Map<String, DeviceProfile> =
        linkedMapOf(
            "HONOR Earbuds 2" to freeBuds4i,
            "HONOR Earbuds 2 SE" to freeBuds4i,
            "HONOR Earbuds 2 Lite" to freeBuds4i,
            "HONOR Earbuds S2" to honorEarbudsS2,
            "荣耀Earbuds S2" to honorEarbudsS2,
            "HUAWEI FreeBuds 3" to freeBuds3,
            "FreeBuds 3" to freeBuds3,
            "HUAWEI FreeBuds 4i" to freeBuds4i,
            "HUAWEI FreeBuds 5i" to freeBuds5i,
            "HUAWEI FreeBuds 6i" to freeBuds6i,
            "HUAWEI FreeBuds Pro" to freeBudsPro,
            "HUAWEI FreeBuds Pro 2" to freeBudsPro2,
            "HUAWEI FreeBuds Pro 3" to freeBudsPro3,
            "HUAWEI FreeBuds Pro 4" to freeBudsPro3,
            "HUAWEI FreeBuds Pro 5" to freeBudsPro5,
            "HUAWEI FreeClip" to freeBudsPro3,
            "HUAWEI FreeClip 2" to freeClip2,
            "HUAWEI FreeBuds SE" to freeBudsSe,
            "HUAWEI FreeBuds SE 2" to freeBudsSe2,
            "HUAWEI FreeBuds SE 4 ANC" to freeBudsSe4,
            "HUAWEI FreeBuds Studio" to freeBudsStudio,
            "HUAWEI FreeLace Pro" to freeLacePro,
            "HUAWEI FreeLace Pro 2" to freeLacePro2,
        )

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
