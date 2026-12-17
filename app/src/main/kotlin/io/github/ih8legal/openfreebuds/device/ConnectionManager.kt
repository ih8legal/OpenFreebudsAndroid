package io.github.ih8legal.openfreebuds.device

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import kotlin.coroutines.resume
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

enum class Reason { NO_PERMISSION, BLUETOOTH_OFF, NO_DEVICE, UNSUPPORTED_DEVICE, NOT_CONNECTED, CONNECT_FAILED, LOST }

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
    private var lastFailureAt = 0L

    /** Addresses Android has told us are connected to this phone (from broadcasts, since we started listening). */
    private val connectedAddresses: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private var receiverRegistered = false

    private val mutablePhoneLink = MutableStateFlow<Boolean?>(null)

    /**
     * Whether Android says the chosen earbuds are connected to this phone (audio link), independent of
     * our own control connection. Null until a Bluetooth event or [earbudsConnectedToPhone] has told us.
     */
    val phoneLink: StateFlow<Boolean?> = mutablePhoneLink.asStateFlow()

    private val linkReceiver =
        object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: android.content.Intent) {
                val device: BluetoothDevice? =
                    if (android.os.Build.VERSION.SDK_INT >= 33) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                when (intent.action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> device?.address?.let { markConnected(it, true) }
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> device?.address?.let { markConnected(it, false) }
                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_OFF) {
                            connectedAddresses.clear()
                            mutablePhoneLink.value = false
                            selectedDevice()?.address?.let { onLinkEvent(it, false) }
                        }
                    }
                    else -> {
                        // A2DP / headset profile state: only "connected" is useful, a disconnect arrives as an ACL event.
                        if (intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED) {
                            device?.address?.let { markConnected(it, true) }
                        }
                    }
                }
            }
        }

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
        registerReceiver()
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

    /**
     * Drop the current connection and connect again (e.g. after choosing another device).
     * [force] skips the "is it connected to this phone" check, in case Android's answer is wrong.
     */
    fun reconnect(force: Boolean = false) {
        disconnect()
        if (holders.get() > 0) ensureConnected(force)
    }

    /** Listen for Bluetooth connect/disconnect events instead of polling; safe to call repeatedly. */
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private fun registerReceiver() {
        if (receiverRegistered || !hasPermission()) return
        val filter =
            android.content.IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            }
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            appContext.registerReceiver(linkReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            appContext.registerReceiver(linkReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun markConnected(address: String, connected: Boolean) {
        if (connected) {
            connectedAddresses += address
        } else {
            connectedAddresses -= address
            // The earbuds left (or went into the case): whatever we knew about wearing them is out of date.
            InEarCache.clear(address)
        }
        if (address == selectedDevice()?.address) mutablePhoneLink.value = connected
        onLinkEvent(address, connected)
    }

    /** Start tracking Bluetooth connect/disconnect events without opening a connection. */
    fun startListening() = registerReceiver()

    /** Ask Android whether the chosen earbuds are connected to this phone; null if that cannot be told. */
    suspend fun earbudsConnectedToPhone(): Boolean? {
        if (!hasPermission()) return null
        val bt = adapter ?: return null
        if (!bt.isEnabled) return false.also { mutablePhoneLink.value = false }
        val target = selectedDevice() ?: return null
        return isDeviceConnected(target.address).also { mutablePhoneLink.value = it }
    }

    /** React to the selected earbuds appearing or disappearing: connect when they show up, stop when they leave. */
    private fun onLinkEvent(address: String, connected: Boolean) {
        if (address != selectedDevice()?.address) return
        val name = selectedDevice()?.name
        if (connected) {
            if (holders.get() == 0) return
            scope.launch {
                // Give the audio profile a moment to finish connecting before opening the control channel.
                delay(1500)
                val current = mutableState.value
                if (holders.get() > 0 && current !is ConnectionState.Ready && current !is ConnectionState.Connecting) {
                    ensureConnected(force = true)
                }
            }
        } else {
            val current = mutableState.value
            if (current is ConnectionState.Ready || current is ConnectionState.Connecting) {
                connectJob?.cancel()
                connectJob = null
                (current as? ConnectionState.Ready)?.session?.close()
                link?.close()
                link = null
                fail(Reason.NOT_CONNECTED, name)
            }
        }
    }

    /**
     * Whether Android reports the earbuds as connected to this phone. Uses what the broadcasts told us,
     * the platform's own connection flag, and finally the audio profiles' list of connected devices.
     */
    @SuppressLint("MissingPermission")
    private suspend fun isDeviceConnected(address: String): Boolean {
        if (address in connectedAddresses) return true
        val device = try { adapter?.getRemoteDevice(address) } catch (_: Exception) { null } ?: return false
        try {
            val method = BluetoothDevice::class.java.getMethod("isConnected")
            if (method.invoke(device) == true) return true
        } catch (_: Exception) {
            // Hidden API; fall through to the profile query.
        }
        val bt = adapter ?: return false
        return kotlinx.coroutines.withTimeoutOrNull(1500) {
            for (profile in listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)) {
                val proxy = profileProxy(bt, profile) ?: continue
                try {
                    if (proxy.connectedDevices.any { it.address == address }) return@withTimeoutOrNull true
                } catch (_: SecurityException) {
                } finally {
                    bt.closeProfileProxy(profile, proxy)
                }
            }
            false
        } ?: false
    }

    private suspend fun profileProxy(bt: BluetoothAdapter, profile: Int): BluetoothProfile? =
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            val listener =
                object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                        if (cont.isActive) cont.resume(proxy) else bt.closeProfileProxy(p, proxy)
                    }

                    override fun onServiceDisconnected(p: Int) {}
                }
            if (!bt.getProfileProxy(appContext, listener, profile) && cont.isActive) cont.resume(null)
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

    private fun ensureConnected(force: Boolean = false) {
        val current = mutableState.value
        if (current is ConnectionState.Connecting) return
        if (current is ConnectionState.Ready && link?.closed == false) return
        // The earbuds were reachable but refused us a moment ago: do not repeat the whole attempt every time the
        // shade or the app is opened. An explicit retry (reconnect) resets the state first and is not affected.
        if (!force && current is ConnectionState.Failed && current.reason == Reason.CONNECT_FAILED &&
            android.os.SystemClock.elapsedRealtime() - lastFailureAt < RETRY_COOLDOWN_MS
        ) {
            return
        }
        connectJob?.cancel()
        mutableState.value = ConnectionState.Connecting("")
        connectJob = scope.launch { connectNow(force) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectNow(force: Boolean) {
        if (!hasPermission()) return fail(Reason.NO_PERMISSION)
        val bt = adapter
        if (bt == null || !bt.isEnabled) return fail(Reason.BLUETOOTH_OFF)
        val target = selectedDevice() ?: return fail(Reason.NO_DEVICE)
        val profile = target.profile ?: return fail(Reason.UNSUPPORTED_DEVICE, target.name)
        // Do not go looking for earbuds that Android says are not connected to this phone.
        if (!force && !isDeviceConnected(target.address)) return fail(Reason.NOT_CONNECTED, target.name)
        mutableState.value = ConnectionState.Connecting(target.name)
        try {
            val device: BluetoothDevice = bt.getRemoteDevice(target.address)
            val (newLink, session) =
                RfcommLink.connect(bt, device, profile.channel, profile.connectDelayMs, scope) { l ->
                    HuaweiSession(scope, profile) { bytes -> l.write(bytes) }.also { it.deviceAddress = target.address }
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
        lastFailureAt = android.os.SystemClock.elapsedRealtime()
        mutableState.value = ConnectionState.Failed(reason, detail)
    }

    companion object {
        private const val TAG = "OfbConnection"
        private const val START_TIMEOUT_MS = 25_000L
        private const val RETRY_COOLDOWN_MS = 60_000L

        @Volatile
        private var instance: ConnectionManager? = null

        fun get(context: Context): ConnectionManager =
            instance ?: synchronized(this) {
                instance ?: ConnectionManager(context).also {
                    instance = it
                    io.github.ih8legal.openfreebuds.widget.WidgetSync.start(context, it)
                }
            }
    }
}
