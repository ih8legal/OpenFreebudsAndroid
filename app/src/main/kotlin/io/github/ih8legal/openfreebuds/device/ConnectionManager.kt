package io.github.ih8legal.openfreebuds.device

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.util.Log
import io.github.ih8legal.openfreebuds.data.AppPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

sealed interface ConnectionState {
    data object Idle : ConnectionState

    data class Connecting(val deviceName: String) : ConnectionState

    data class Ready(val deviceName: String, val session: HuaweiSession) : ConnectionState

    data class Failed(val reason: Reason, val detail: String? = null) : ConnectionState
}

enum class Reason { NO_PERMISSION, BLUETOOTH_OFF, NO_DEVICE, UNSUPPORTED_DEVICE, CONNECT_FAILED, LOST }

/** A bonded Bluetooth device and the profile we would use for it. */
data class PairedDevice(val address: String, val name: String, val profile: DeviceProfile?)

/**
 * Process wide owner of the single RFCOMM connection. The app screen and the Quick Settings tile
 * both [hold] it while visible; it is closed shortly after the last holder lets go.
 */
class ConnectionManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = AppPrefs(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val mutableState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val state: StateFlow<ConnectionState> = mutableState.asStateFlow()

    private val holders = AtomicInteger(0)
    private var link: RfcommLink? = null
    private var connectJob: Job? = null
    private var closeJob: Job? = null

    private val adapter: BluetoothAdapter? get() = appContext.getSystemService(BluetoothManager::class.java)?.adapter

    fun hasPermission(): Boolean =
        android.os.Build.VERSION.SDK_INT < 31 ||
            appContext.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun pairedDevices(): List<PairedDevice> {
        if (!hasPermission()) return emptyList()
        val devices = try { adapter?.bondedDevices.orEmpty() } catch (_: SecurityException) { emptySet() }
        return devices.map { device ->
            val name = device.name ?: device.address
            val profile = Profiles.byId(prefs.profileOverride(device.address)) ?: Profiles.forBluetoothName(name)
            PairedDevice(device.address, name, profile)
        }.sortedWith(compareByDescending<PairedDevice> { it.profile != null }.thenBy { it.name.lowercase() })
    }

    /** The device to talk to: the saved one, otherwise the first bonded device with a known profile. */
    fun selectedDevice(): PairedDevice? {
        val all = pairedDevices()
        val saved = prefs.deviceAddress
        return all.firstOrNull { it.address == saved } ?: all.firstOrNull { it.profile != null }
    }

    /** Take a reference to the connection, connecting if necessary. */
    fun hold() {
        holders.incrementAndGet()
        closeJob?.cancel()
        closeJob = null
        ensureConnected()
    }

    /** Release a reference; the connection is closed after [graceMs] if nobody holds it again. */
    fun release(graceMs: Long = 2500) {
        if (holders.decrementAndGet() > 0) return
        holders.set(0)
        closeJob?.cancel()
        closeJob =
            scope.launch {
                delay(graceMs)
                if (holders.get() == 0) disconnect()
            }
    }

    /** Drop the current connection and connect again (e.g. after choosing another device). */
    fun reconnect() {
        disconnect()
        if (holders.get() > 0) ensureConnected()
    }

    fun disconnect() {
        connectJob?.cancel()
        connectJob = null
        (mutableState.value as? ConnectionState.Ready)?.session?.close()
        link?.close()
        link = null
        mutableState.value = ConnectionState.Idle
    }

    /** Suspend until the session is usable or the attempt failed; null on failure. */
    suspend fun awaitSession(): HuaweiSession? {
        val finished = mutableState.first { it is ConnectionState.Ready || it is ConnectionState.Failed || it is ConnectionState.Idle }
        return (finished as? ConnectionState.Ready)?.session
    }

    private fun ensureConnected() {
        val current = mutableState.value
        if (current is ConnectionState.Connecting) return
        if (current is ConnectionState.Ready && link?.closed == false) return
        connectJob?.cancel()
        mutableState.value = ConnectionState.Connecting("")
        connectJob = scope.launch { connectNow() }
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectNow() {
        if (!hasPermission()) return fail(Reason.NO_PERMISSION)
        val bt = adapter
        if (bt == null || !bt.isEnabled) return fail(Reason.BLUETOOTH_OFF)
        val target = selectedDevice() ?: return fail(Reason.NO_DEVICE)
        val profile = target.profile ?: return fail(Reason.UNSUPPORTED_DEVICE, target.name)
        mutableState.value = ConnectionState.Connecting(target.name)
        try {
            val device: BluetoothDevice = bt.getRemoteDevice(target.address)
            val (newLink, session) =
                RfcommLink.connect(bt, device, profile.channel, profile.connectDelayMs, scope) { l ->
                    HuaweiSession(scope, profile) { bytes -> l.write(bytes) }
                }
            link = newLink
            try {
                // The socket is up; give the earbuds a bounded time to answer, then fail instead of spinning.
                kotlinx.coroutines.withTimeout(START_TIMEOUT_MS) { session.start() }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                newLink.close()
                link = null
                throw java.io.IOException("Connected, but the earbuds did not answer within ${START_TIMEOUT_MS / 1000}s")
            }
            // Watch for the link dying underneath us.
            scope.launch {
                while (!newLink.closed) delay(500)
                if (link === newLink) {
                    link = null
                    mutableState.value = ConnectionState.Failed(Reason.LOST)
                }
            }
            mutableState.value = ConnectionState.Ready(target.name, session)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "connect failed", e)
            fail(Reason.CONNECT_FAILED, e.message)
        }
    }

    private fun fail(reason: Reason, detail: String? = null) {
        mutableState.value = ConnectionState.Failed(reason, detail)
    }

    companion object {
        private const val TAG = "OfbConnection"
        private const val START_TIMEOUT_MS = 25_000L

        @Volatile
        private var instance: ConnectionManager? = null

        fun get(context: Context): ConnectionManager =
            instance ?: synchronized(this) {
                instance ?: ConnectionManager(context).also { instance = it }
            }
    }
}
