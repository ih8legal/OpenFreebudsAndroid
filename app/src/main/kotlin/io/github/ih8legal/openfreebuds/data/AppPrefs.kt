package io.github.ih8legal.openfreebuds.data

import android.content.Context
import android.content.SharedPreferences
import io.github.ih8legal.openfreebuds.device.AncMode

/** Cycle the Quick Settings tile goes through on each tap. */
enum class TileCycle(val modes: List<Int>) {
    ALL(listOf(AncMode.CANCEL, AncMode.AWARE, AncMode.OFF)),
    CANCEL_AWARE(listOf(AncMode.CANCEL, AncMode.AWARE)),
    CANCEL_OFF(listOf(AncMode.CANCEL, AncMode.OFF)),
    AWARE_OFF(listOf(AncMode.AWARE, AncMode.OFF)),
}

/** How the top app bar behaves. Temporary option while the layout is being decided. */
enum class HeaderStyle { FIXED, SCROLLING, LARGE_STATIC }

class AppPrefs(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("openfreebuds", Context.MODE_PRIVATE)

    /** MAC address of the chosen earbuds, or null for automatic detection. */
    var deviceAddress: String?
        get() = prefs.getString(KEY_DEVICE, null)
        set(value) = prefs.edit().putString(KEY_DEVICE, value).apply()

    var tileCycle: TileCycle
        get() = TileCycle.entries.firstOrNull { it.name == prefs.getString(KEY_CYCLE, null) } ?: TileCycle.ALL
        set(value) = prefs.edit().putString(KEY_CYCLE, value.name).apply()

    /** Level to apply when the tile switches to noise cancellation, or null to keep the last used one. */
    var tileCancelLevel: Int?
        get() = prefs.getInt(KEY_LEVEL, -1).takeIf { it >= 0 }
        set(value) = prefs.edit().putInt(KEY_LEVEL, value ?: -1).apply()

    var headerStyle: HeaderStyle
        get() = HeaderStyle.entries.firstOrNull { it.name == prefs.getString(KEY_HEADER, null) } ?: HeaderStyle.FIXED
        set(value) = prefs.edit().putString(KEY_HEADER, value.name).apply()

    fun profileOverride(address: String): String? = prefs.getString("$KEY_PROFILE$address", null)

    fun setProfileOverride(address: String, profileId: String?) {
        prefs.edit().putString("$KEY_PROFILE$address", profileId).apply()
    }

    private companion object {
        const val KEY_DEVICE = "device_address"
        const val KEY_CYCLE = "tile_cycle"
        const val KEY_LEVEL = "tile_cancel_level"
        const val KEY_PROFILE = "profile_"
        const val KEY_HEADER = "header_style"
    }
}
