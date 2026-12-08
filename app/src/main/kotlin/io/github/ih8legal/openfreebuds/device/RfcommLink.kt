package io.github.ih8legal.openfreebuds.device

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Log
import io.github.ih8legal.openfreebuds.protocol.FrameParser
import io.github.ih8legal.openfreebuds.protocol.HuaweiPacket
import kotlinx.coroutines.CoroutineScope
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

        /**
         * Candidate ways to reach the Huawei channel, most standard first. The caller verifies each
         * connection with a protocol handshake before accepting it.
         */
        @SuppressLint("MissingPermission")
        fun strategies(device: BluetoothDevice, channel: Int): List<Pair<String, () -> BluetoothSocket>> {
            val list = ArrayList<Pair<String, () -> BluetoothSocket>>()
            list += "spp-uuid" to { device.createRfcommSocketToServiceRecord(SPP_UUID) }
            list += "spp-uuid-insecure" to { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) }
            for (ch in listOf(channel, 1, 16).distinct()) {
                list += "channel-$ch" to { reflectSocket(device, "createRfcommSocket", ch) }
                list += "channel-$ch-insecure" to { reflectSocket(device, "createInsecureRfcommSocket", ch) }
            }
            return list
        }

        private fun reflectSocket(device: BluetoothDevice, method: String, channel: Int): BluetoothSocket =
            device.javaClass.getMethod(method, Int::class.javaPrimitiveType).invoke(device, channel) as BluetoothSocket

        /**
         * Connect using the first strategy for which [handshake] succeeds. Returns the open link.
         * Throws [IOException] if none work.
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
            var last: Exception? = null
            if (delayMs > 0) delay(delayMs)
            for ((name, factory) in strategies(device, channel)) {
                var link: RfcommLink? = null
                try {
                    val socket =
                        withContext(Dispatchers.IO) {
                            adapter?.cancelDiscovery()
                            factory().also { it.connect() }
                        }
                    link = RfcommLink(socket)
                    val session = makeSession(link)
                    link.startReading(scope, onPacket = session::receive, onClosed = { session.close() })
                    // Handshake: the device must answer a basic info request on this channel.
                    session.send(HuaweiPacket.read(Cmd.BATTERY_READ, 1, 2, 3), 3000)
                        ?.let { session.receive(it) }
                    Log.i(TAG, "connected via $name")
                    return link to session
                } catch (e: Exception) {
                    Log.d(TAG, "strategy $name failed: ${e.message}")
                    last = e
                    link?.close()
                }
            }
            throw IOException("Could not open the Huawei channel", last)
        }
    }
}
