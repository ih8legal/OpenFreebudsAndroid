package io.github.ih8legal.openfreebuds.device

import android.os.SystemClock
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Log
import io.github.ih8legal.openfreebuds.protocol.FrameParser
import io.github.ih8legal.openfreebuds.protocol.HuaweiPacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/** Bluetooth Classic RFCOMM transport for the Huawei protocol. */
class RfcommLink(private val socket: BluetoothSocket) {
    private val writeLock = Mutex()
    private val parser = FrameParser()

    @Volatile
    var closed = false
        private set

    suspend fun write(bytes: ByteArray) =
        writeLock.withLock {
            withContext(Dispatchers.IO) {
                socket.outputStream.write(bytes)
                socket.outputStream.flush()
            }
        }

    /** Start the read loop; [onPacket] gets every parsed packet, [onClosed] fires once when the link dies. */
    fun startReading(scope: CoroutineScope, onPacket: (HuaweiPacket) -> Unit, onClosed: () -> Unit) {
        scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(1024)
            try {
                while (true) {
                    val read = socket.inputStream.read(buffer)
                    if (read < 0) break
                    parser.feed(buffer, read).forEach(onPacket)
                }
            } catch (_: IOException) {
                // Socket closed or connection lost.
            } finally {
                close()
                onClosed()
            }
        }
    }

    fun close() {
        closed = true
        try {
            socket.close()
        } catch (_: IOException) {
        }
    }

    companion object {
        private const val TAG = "OfbRfcomm"
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")

        /** Short ids of standard Bluetooth profiles (audio, headset, phonebook...) that are never the Huawei channel. */
        private fun isStandardProfile(uuid: UUID): Boolean {
            val text = uuid.toString().lowercase()
            if (!text.endsWith("-0000-1000-8000-00805f9b34fb")) return false
            val short = text.substring(0, 8).toLongOrNull(16) ?: return false
            return short in 0x1100..0x12FF && short != 0x1101L
        }

        /**
         * Candidate ways to reach the Huawei channel, most standard first: the standard serial UUID,
         * any vendor specific service UUID the device advertises, then raw RFCOMM channels.
         * The caller verifies each connection with a protocol handshake before accepting it.
         */
        @SuppressLint("MissingPermission")
        fun strategies(
            device: BluetoothDevice,
            channel: Int,
            advertised: List<UUID>,
        ): List<Pair<String, () -> BluetoothSocket>> {
            val list = ArrayList<Pair<String, () -> BluetoothSocket>>()
            list += "spp-uuid" to { device.createRfcommSocketToServiceRecord(SPP_UUID) }
            list += "spp-uuid-insecure" to { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) }
            for (uuid in advertised.filter { it != SPP_UUID && !isStandardProfile(it) }) {
                list += "uuid-$uuid-insecure" to { device.createInsecureRfcommSocketToServiceRecord(uuid) }
                list += "uuid-$uuid" to { device.createRfcommSocketToServiceRecord(uuid) }
            }
            for (ch in (listOf(channel, 1, 16) + (1..30)).distinct()) {
                list += "channel-$ch-insecure" to { reflectSocket(device, "createInsecureRfcommSocket", ch) }
                list += "channel-$ch" to { reflectSocket(device, "createRfcommSocket", ch) }
            }
            return list
        }

        private fun reflectSocket(device: BluetoothDevice, method: String, channel: Int): BluetoothSocket =
            device.javaClass.getMethod(method, Int::class.javaPrimitiveType).invoke(device, channel) as BluetoothSocket

        /**
         * Connect using the first strategy for which a protocol handshake succeeds. Returns the open link.
         * Throws [IOException] carrying a per-attempt report if none work.
         */
        @SuppressLint("MissingPermission")
        suspend fun connect(
            adapter: BluetoothAdapter?,
            device: BluetoothDevice,
            channel: Int,
            delayMs: Long,
            scope: CoroutineScope,
            makeSession: (RfcommLink) -> HuaweiSession,
        ): Pair<RfcommLink, HuaweiSession> {
            val report = ArrayList<String>()
            val advertised =
                try {
                    device.uuids?.map { it.uuid }.orEmpty()
                } catch (e: Exception) {
                    emptyList()
                }
            report += "bond=${device.bondState} uuids=${advertised.joinToString(",") { it.toString().substring(0, 8) }}"
            if (delayMs > 0) delay(delayMs)
            var failures = 0
            val started = SystemClock.elapsedRealtime()
            for ((name, factory) in strategies(device, channel, advertised)) {
                // Never keep the tile (or the app) spinning for ever: stop trying after a fixed budget.
                if (SystemClock.elapsedRealtime() - started > CONNECT_BUDGET_MS) {
                    report += "gave up after ${CONNECT_BUDGET_MS / 1000}s ($failures attempts)"
                    break
                }
                var link: RfcommLink? = null
                var watchdog: Job? = null
                try {
                    val socket =
                        withContext(Dispatchers.IO) {
                            // Needs BLUETOOTH_SCAN on Android 12+, which we do not request; we never scan, so skip on failure.
                            try {
                                adapter?.cancelDiscovery()
                            } catch (_: SecurityException) {
                            }
                            val created = factory()
                            // connect() can block for a long time on a wrong service; closing the socket aborts it.
                            watchdog = scope.launch { delay(if (name in TRUSTED) CONNECT_TIMEOUT_MS else SCAN_TIMEOUT_MS); try { created.close() } catch (_: IOException) {} }
                            try {
                                created.connect()
                            } finally {
                                watchdog?.cancel()
                            }
                            created
                        }
                    link = RfcommLink(socket)
                    val session = makeSession(link)
                    link.startReading(scope, onPacket = session::receive, onClosed = { session.close() })
                    // Same as the reference ANC tile app: a socket that connects on the standard serial UUID
                    // (or channel 1) is accepted as is. Only speculative channel/UUID scans must prove themselves
                    // by answering a request, otherwise a random service could be mistaken for the earbuds.
                    if (name !in TRUSTED) {
                        val reply = session.send(HuaweiPacket.read(Cmd.BATTERY_READ, 1, 2, 3), 3000)
                        reply?.let { session.receive(it) }
                    }
                    Log.i(TAG, "connected via $name")
                    return link to session
                } catch (e: Exception) {
                    Log.d(TAG, "strategy $name failed: ${e.message}")
                    failures++
                    // Keep the report short: only attempts that got past socket creation are interesting.
                    if (report.size < 14) report += "$name: ${e.javaClass.simpleName} ${e.message?.take(60)}"
                    link?.close()
                } finally {
                    watchdog?.cancel()
                }
            }
            throw IOException(report.joinToString("\n"))
        }

        private const val CONNECT_TIMEOUT_MS = 8000L
        private const val SCAN_TIMEOUT_MS = 3000L
        private const val CONNECT_BUDGET_MS = 20_000L
        private val TRUSTED = setOf("spp-uuid", "spp-uuid-insecure", "channel-1", "channel-1-insecure")
    }
}
