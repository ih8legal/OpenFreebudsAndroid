package io.github.ih8legal.openfreebuds.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.ih8legal.openfreebuds.R
import io.github.ih8legal.openfreebuds.data.AppPrefs
import io.github.ih8legal.openfreebuds.data.TileCycle
import io.github.ih8legal.openfreebuds.device.ConnectionManager
import io.github.ih8legal.openfreebuds.device.ConnectionState
import io.github.ih8legal.openfreebuds.device.DeviceState
import io.github.ih8legal.openfreebuds.device.HuaweiSession
import io.github.ih8legal.openfreebuds.device.NotSupportedException
import io.github.ih8legal.openfreebuds.device.PairedDevice
import io.github.ih8legal.openfreebuds.device.TooManyItemsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val manager = ConnectionManager.get(app)
    val prefs = AppPrefs(app)

    val connection: StateFlow<ConnectionState> = manager.state

    val device: StateFlow<DeviceState> =
        connection
            .flatMapLatest { (it as? ConnectionState.Ready)?.session?.state ?: flowOf(DeviceState()) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, DeviceState())

    private val mutableMessages = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val messages: SharedFlow<Int> = mutableMessages.asSharedFlow()

    private val mutablePaired = MutableStateFlow<List<PairedDevice>>(emptyList())
    val paired: StateFlow<List<PairedDevice>> = mutablePaired.asStateFlow()

    private val mutablePrefsVersion = MutableStateFlow(0)
    val prefsVersion: StateFlow<Int> = mutablePrefsVersion.asStateFlow()

    private var held = false

    fun onStart() {
        if (!held) {
            held = true
            manager.hold()
        }
        refreshPaired()
    }

    fun onStop() {
        if (held) {
            held = false
            manager.release()
        }
    }

    fun retry(force: Boolean = false) {
        manager.reconnect(force)
        refreshPaired()
    }

    fun refreshPaired() {
        mutablePaired.value = manager.pairedDevices()
    }

    fun hasPermission() = manager.hasPermission()

    fun selectedDevice(): PairedDevice? = manager.selectedDevice()

    fun chooseDevice(address: String?) {
        prefs.deviceAddress = address
        mutablePrefsVersion.value++
        manager.reconnect()
        refreshPaired()
    }

    fun chooseProfile(address: String, profileId: String?) {
        prefs.setProfileOverride(address, profileId)
        mutablePrefsVersion.value++
        manager.reconnect()
        refreshPaired()
    }

    fun setTileCycle(cycle: TileCycle) {
        prefs.tileCycle = cycle
        mutablePrefsVersion.value++
    }

    fun setHeaderStyle(style: io.github.ih8legal.openfreebuds.data.HeaderStyle) {
        prefs.headerStyle = style
        mutablePrefsVersion.value++
    }

    fun setTileLevel(level: Int?) {
        prefs.tileCancelLevel = level
        mutablePrefsVersion.value++
    }

    /** Run a device command, reporting failures as a snackbar message. */
    fun act(block: suspend (HuaweiSession) -> Unit) {
        val session = (connection.value as? ConnectionState.Ready)?.session ?: return
        viewModelScope.launch {
            try {
                block(session)
            } catch (e: CancellationException) {
                throw e
            } catch (e: TooManyItemsException) {
                mutableMessages.tryEmit(R.string.eq_too_many)
            } catch (e: NotSupportedException) {
                mutableMessages.tryEmit(R.string.err_command)
            } catch (e: Exception) {
                mutableMessages.tryEmit(R.string.err_command)
            }
        }
    }

    override fun onCleared() {
        onStop()
    }
}
