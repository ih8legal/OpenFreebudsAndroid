package io.github.ih8legal.openfreebuds.device

import android.util.Log
import io.github.ih8legal.openfreebuds.protocol.HuaweiPacket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

class ProtocolTimeoutException(message: String) : Exception(message)

/** Raised when the device (or its profile) does not support the requested change. */
class NotSupportedException(message: String) : Exception(message)

/** Raised when the device has no free custom equalizer slot left. */
class TooManyItemsException : Exception("Too many custom presets")

/**
 * A live protocol session with one pair of earbuds. Owns the request/response matching and routes
 * unsolicited packets to the handlers of the device profile. Transport independent: bytes go out
 * through [writer], parsed packets come in through [receive].
 */
class HuaweiSession(
    internal val scope: CoroutineScope,
    val profile: DeviceProfile,
    private val writer: suspend (ByteArray) -> Unit,
) {
    private val mutableState = MutableStateFlow(DeviceState())
    val state: StateFlow<DeviceState> = mutableState.asStateFlow()

    private val mutableReady = MutableStateFlow(false)

    /** True once every handler finished (or gave up) its initial read. */
    val fullyInitialised: StateFlow<Boolean> = mutableReady.asStateFlow()

    val handlers: List<Handler> = profile.createHandlers()

    private val mutableUnhandled = MutableStateFlow<List<String>>(emptyList())

    /** Most recent packets no handler understood, newest last; shown in Device information for diagnosis. */
    val unhandled: StateFlow<List<String>> = mutableUnhandled.asStateFlow()

    /** Bluetooth address of the device this session talks to; used to remember per device state. */
    @Volatile
    var deviceAddress: String? = null

    /** Add a line to the diagnostics list shown in Device information. */
    fun recordMessage(line: String) {
        mutableUnhandled.update { (it + line).takeLast(40) }
    }

    private val pending = ConcurrentHashMap<Int, CompletableDeferred<HuaweiPacket>>()
    private val locks = ConcurrentHashMap<Int, Mutex>()
    private val inbox = Channel<HuaweiPacket>(Channel.UNLIMITED)
    private val dispatch = HashMap<Int, Handler>()
    private val ignored = HashSet<Int>()

    init {
        for (handler in handlers) {
            handler.session = this
            handler.commands.forEach { dispatch[it] = handler }
            handler.ignored.forEach { ignored += it }
        }
        scope.launch {
            for (packet in inbox) {
                val handler = dispatch[packet.command]
                if (handler != null) {
                    try {
                        handler.onPackage(packet)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "handler ${handler.id} failed on $packet", e)
                    }
                } else if (packet.command !in ignored) {
                    Log.d(TAG, "unhandled packet $packet")
                    recordMessage(packet.toString())
                }
            }
        }
    }

    inline fun <reified T : Handler> handler(): T? = handlers.filterIsInstance<T>().firstOrNull()

    fun update(block: (DeviceState) -> DeviceState) = mutableState.update(block)

    /** Feed one parsed packet from the transport. Never blocks. */
    fun receive(packet: HuaweiPacket) {
        Log.d(TAG, "RX $packet")
        val waiter = pending[packet.command]
        if (waiter != null) {
            waiter.complete(packet)
        } else {
            inbox.trySend(packet)
        }
    }

    /**
     * Send [packet]. When it expects a reply, suspends until that reply arrives and returns it;
     * throws [ProtocolTimeoutException] if it does not within [timeoutMs].
     */
    suspend fun send(packet: HuaweiPacket, timeoutMs: Long = DEFAULT_TIMEOUT_MS): HuaweiPacket? {
        val responseId = packet.expectedResponse
        if (responseId == null) {
            Log.d(TAG, "TX $packet")
            writer(packet.toBytes())
            return null
        }
        return locks.getOrPut(responseId) { Mutex() }.withLock {
            val waiter = CompletableDeferred<HuaweiPacket>()
            pending[responseId] = waiter
            try {
                Log.d(TAG, "TX $packet")
                writer(packet.toBytes())
                withTimeout(timeoutMs) { waiter.await() }
            } catch (e: TimeoutCancellationException) {
                throw ProtocolTimeoutException("No reply to ${"%04x".format(packet.command)}")
            } finally {
                pending.remove(responseId)
            }
        }
    }

    /** Initialise core handlers first so callers can use ANC/battery quickly, then the rest. */
    suspend fun start() {
        // A handler the earbuds do not answer must not take the whole connection down (the reference
        // ANC tile app also tolerates a failed battery read); only fail if no core handler works.
        var lastError: Exception? = null
        var worked = 0
        val core = handlers.filter { it.core }
        for (handler in core) {
            try {
                handler.init()
                if (handler.initSucceeded) worked++
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "core handler ${handler::class.simpleName} failed: ${e.message}")
                lastError = e
            }
        }
        if (core.isNotEmpty() && worked == 0) throw lastError ?: ProtocolTimeoutException("Connected, but the earbuds did not answer any request")
        scope.launch {
            try {
                for (handler in handlers.filter { !it.core }) {
                    try {
                        handler.init()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "handler ${handler::class.simpleName} failed: ${e.message}")
                    }
                }
            } finally {
                mutableReady.value = true
            }
        }
    }

    fun close() {
        inbox.close()
        pending.values.forEach { it.cancel() }
    }

    companion object {
        private const val TAG = "OfbSession"
        const val DEFAULT_TIMEOUT_MS = 5000L
    }
}
