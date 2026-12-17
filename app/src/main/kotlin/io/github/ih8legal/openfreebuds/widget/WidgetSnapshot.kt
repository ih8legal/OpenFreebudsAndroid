package io.github.ih8legal.openfreebuds.widget

import android.content.Context
import io.github.ih8legal.openfreebuds.device.Battery
import io.github.ih8legal.openfreebuds.device.DeviceState

/**
 * CONNECTED: our control connection is open and the values are live.
 * ONLINE: the earbuds are connected to the phone but our control connection is closed (it is only open
 * for a short while after the app, tile or widget used it); the values are the last ones read.
 * OFFLINE: the earbuds are not connected to the phone.
 */
enum class WidgetLink { CONNECTED, ONLINE, CONNECTING, DISCONNECTED }

/**
 * What the home screen widget shows. It is persisted so the widget keeps showing the last known values
 * (dimmed) while the earbuds are not connected or the app process is not running.
 */
data class WidgetSnapshot(
    val deviceName: String? = null,
    val link: WidgetLink = WidgetLink.DISCONNECTED,
    val left: Int? = null,
    val right: Int? = null,
    val case: Int? = null,
    val global: Int? = null,
    val charging: Boolean = false,
    val ancMode: Int? = null,
    /** Wall clock time (ms) the values were last read from the earbuds, 0 if never. */
    val seenAt: Long = 0L,
) {
    /** Fold fresh device data in, keeping the last known value for anything the earbuds did not report. */
    fun withDeviceState(name: String?, state: DeviceState, now: Long): WidgetSnapshot {
        val battery: Battery? = state.battery
        return copy(
            deviceName = name ?: deviceName,
            link = WidgetLink.CONNECTED,
            left = battery?.left ?: left,
            right = battery?.right ?: right,
            case = battery?.case ?: case,
            global = battery?.global ?: global,
            charging = battery?.charging ?: charging,
            ancMode = state.anc?.mode ?: ancMode,
            seenAt = now,
        )
    }
}

class WidgetStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("widget_snapshot", Context.MODE_PRIVATE)

    fun load(): WidgetSnapshot =
        WidgetSnapshot(
            deviceName = prefs.getString("name", null),
            link = WidgetLink.entries.firstOrNull { it.name == prefs.getString("link", null) } ?: WidgetLink.DISCONNECTED,
            left = int("left"),
            right = int("right"),
            case = int("case"),
            global = int("global"),
            charging = prefs.getBoolean("charging", false),
            ancMode = int("anc"),
            seenAt = prefs.getLong("seen", 0L),
        )

    fun save(s: WidgetSnapshot) {
        prefs.edit()
            .putString("name", s.deviceName)
            .putString("link", s.link.name)
            .putInt("left", s.left ?: -1)
            .putInt("right", s.right ?: -1)
            .putInt("case", s.case ?: -1)
            .putInt("global", s.global ?: -1)
            .putBoolean("charging", s.charging)
            .putInt("anc", s.ancMode ?: -1)
            .putLong("seen", s.seenAt)
            .apply()
    }

    private fun int(key: String): Int? = prefs.getInt(key, -1).takeIf { it >= 0 }
}
