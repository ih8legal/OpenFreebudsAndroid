package io.github.ih8legal.openfreebuds.tile

import io.github.ih8legal.openfreebuds.device.Reason
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.ih8legal.openfreebuds.R
import io.github.ih8legal.openfreebuds.data.AppPrefs
import io.github.ih8legal.openfreebuds.device.AncHandler
import io.github.ih8legal.openfreebuds.device.AncMode
import io.github.ih8legal.openfreebuds.device.Battery
import io.github.ih8legal.openfreebuds.device.ConnectionManager
import io.github.ih8legal.openfreebuds.device.ConnectionState
import io.github.ih8legal.openfreebuds.device.DeviceState
import io.github.ih8legal.openfreebuds.ui.ancModeLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Quick Settings tile that cycles noise control. Connects on demand and lets go when the shade closes. */
class AncTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watchJob: Job? = null
    private var held = false
    private lateinit var manager: ConnectionManager
    private lateinit var prefs: AppPrefs

    override fun onCreate() {
        super.onCreate()
        manager = ConnectionManager.get(this)
        prefs = AppPrefs(this)
    }

    override fun onStartListening() {
        super.onStartListening()
        if (!held) {
            held = true
            manager.hold()
        }
        renderConnecting()
        watchJob?.cancel()
        watchJob =
            scope.launch {
                manager.state.collectLatest { connection ->
                    when (connection) {
                        is ConnectionState.Ready -> connection.session.state.collectLatest { render(it) }
                        is ConnectionState.Connecting, ConnectionState.Idle -> renderConnecting()
                        is ConnectionState.Failed ->
                            when (connection.reason) {
                                // Retryable: the tile stays tappable.
                                Reason.CONNECT_FAILED, Reason.LOST -> renderUnavailable()
                                Reason.NOT_CONNECTED -> renderPlain(getString(R.string.tile_not_connected), Tile.STATE_UNAVAILABLE)
                                Reason.BLUETOOTH_OFF -> renderPlain(getString(R.string.tile_bt_off), Tile.STATE_UNAVAILABLE)
                                else -> renderPlain(getString(R.string.tile_unavailable), Tile.STATE_UNAVAILABLE)
                            }
                    }
                }
            }
    }

    override fun onStopListening() {
        watchJob?.cancel()
        watchJob = null
        if (held) {
            held = false
            manager.release(GRACE_MS)
        }
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val current = manager.state.value
        if (current is ConnectionState.Failed || current is ConnectionState.Idle) {
            manager.reconnect()
            return
        }
        scope.launch {
            val session = manager.awaitSession() ?: return@launch
            val anc = session.state.value.anc ?: return@launch
            val modes = prefs.tileCycle.modes
            val next = modes[(modes.indexOf(anc.mode) + 1) % modes.size]
            // Optimistic update so the tile reacts immediately.
            session.update { it.copy(anc = anc.copy(mode = next)) }
            val level = if (next == AncMode.CANCEL) prefs.tileCancelLevel else null
            try {
                session.handler<AncHandler>()?.setMode(next, level)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                session.handler<AncHandler>()?.let { runCatching { it.onInit() } }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun render(state: DeviceState) {
        val tile = qsTile ?: return
        val anc = state.anc
        if (anc == null) {
            renderUnavailable()
            return
        }
        tile.state = if (anc.mode == AncMode.OFF) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.label = getString(ancModeLabel(anc.mode))
        tile.subtitle = batteryText(state.battery)
        val icon =
            when (anc.mode) {
                AncMode.CANCEL -> R.drawable.ic_anc_on
                AncMode.AWARE -> R.drawable.ic_anc_aware
                else -> R.drawable.ic_anc_off
            }
        tile.icon = Icon.createWithResource(this, icon)
        tile.updateTile()
    }

    private fun renderConnecting() = renderPlain(getString(R.string.tile_connecting), Tile.STATE_INACTIVE)

    // Inactive rather than unavailable, so the tile still receives a tap to try again.
    private fun renderUnavailable() = renderPlain(getString(R.string.tile_retry), Tile.STATE_INACTIVE)

    private fun renderPlain(subtitle: String, state: Int) {
        val tile = qsTile ?: return
        tile.state = state
        tile.label = getString(R.string.tile_label)
        tile.subtitle = subtitle
        tile.icon = Icon.createWithResource(this, R.drawable.ic_anc_off)
        tile.updateTile()
    }

    private fun batteryText(battery: Battery?): String? {
        battery ?: return null
        val parts = ArrayList<String>()
        battery.left?.let { parts += "L $it%" }
        battery.right?.let { parts += "R $it%" }
        battery.case?.let { parts += "C $it%" }
        if (parts.isEmpty()) battery.global?.let { parts += "$it%" }
        return parts.joinToString(" · ").ifEmpty { null }
    }

    private companion object {
        const val GRACE_MS = 2500L
    }
}
