package io.github.ih8legal.openfreebuds.device

import io.github.ih8legal.openfreebuds.protocol.HuaweiPacket
import io.github.ih8legal.openfreebuds.protocol.hexToBytes
import io.github.ih8legal.openfreebuds.protocol.toHex
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Multipoint ("dual connect") management. Port of `OfbHuaweiDualConnectHandler`. */
class DualConnectHandler(private val autoConnect: Boolean = true) : Handler("dual_connect") {
    override val commands = setOf(Cmd.DUAL_CONNECT_ENUMERATE, Cmd.DUAL_CONNECT_CHANGE_EVENT, Cmd.DUAL_CONNECT_ENABLED_READ)
    override val ignored = setOf(Cmd.DUAL_CONNECT_PREFERRED_WRITE, Cmd.DUAL_CONNECT_EXECUTE, Cmd.DUAL_CONNECT_ENABLED_WRITE)
    override val initTimeoutMs = 4000L
    override val initAttempts = 2

    private val pendingDevices = LinkedHashMap<Int, DualConnectDevice>()
    private var expected = Int.MAX_VALUE
    private var ready: CompletableDeferred<Unit>? = null
    private var enabled: Boolean? = null

    override suspend fun onInit() {
        send(HuaweiPacket.read(Cmd.DUAL_CONNECT_ENABLED_READ, 1))?.let { onPackage(it) }
        pendingDevices.clear()
        expected = Int.MAX_VALUE
        val signal = CompletableDeferred<Unit>()
        ready = signal
        try {
            send(HuaweiPacket(Cmd.DUAL_CONNECT_ENUMERATE, listOf(1 to HuaweiPacket.EMPTY)))
            try {
                withTimeout(2500) { signal.await() }
            } catch (e: TimeoutCancellationException) {
                if (pendingDevices.isEmpty()) throw ProtocolTimeoutException("No dual connect list")
            }
        } finally {
            ready = null
        }
        publish()
    }

    override suspend fun onPackage(packet: HuaweiPacket) {
        when (packet.command) {
            Cmd.DUAL_CONNECT_CHANGE_EVENT -> session.scope.launch { init() }
            Cmd.DUAL_CONNECT_ENABLED_READ -> {
                packet.find(1).singleSigned()?.let {
                    enabled = it == 1
                    publish()
                }
            }
            else -> {
                val mac = packet.find(4).toHex()
                if (mac.length < 12) return
                val index = packet.find(3).singleSigned() ?: return
                expected = packet.find(2).singleSigned() ?: return
                val state = packet.find(5).firstOrNull()?.toInt() ?: 0
                pendingDevices[index] =
                    DualConnectDevice(
                        mac = mac,
                        name = packet.find(9).toString(Charsets.UTF_8),
                        autoConnect = if (autoConnect) packet.find(8).firstOrNull()?.toInt() == 1 else null,
                        preferred = packet.find(7).firstOrNull()?.toInt() == 1,
                        connected = state > 0,
                        playing = state == 9,
                    )
                if (pendingDevices.size >= expected) ready?.complete(Unit)
            }
        }
    }

    private fun publish() {
        val list = pendingDevices.toSortedMap().values.toList()
        update { it.copy(dualConnect = DualConnect(enabled, list, autoConnect)) }
    }

    suspend fun setEnabled(value: Boolean) {
        send(HuaweiPacket.change(Cmd.DUAL_CONNECT_ENABLED_WRITE, 1 to if (value) 1 else 0))
        send(HuaweiPacket.read(Cmd.DUAL_CONNECT_ENABLED_READ, 1))?.let { onPackage(it) }
    }

    suspend fun setPreferred(mac: String) {
        send(HuaweiPacket.changeNoWait(Cmd.DUAL_CONNECT_PREFERRED_WRITE, 1 to mac.hexToBytes()))
        refreshSoon()
    }

    suspend fun setConnected(mac: String, connect: Boolean) = execute(if (connect) CONNECT else DISCONNECT, mac)

    suspend fun setAutoConnect(mac: String, value: Boolean) = execute(if (value) ENABLE_AUTO else DISABLE_AUTO, mac)

    suspend fun unpair(mac: String) = execute(UNPAIR, mac)

    private suspend fun execute(command: Int, mac: String) {
        send(HuaweiPacket.changeNoWait(Cmd.DUAL_CONNECT_EXECUTE, command to mac.hexToBytes()))
        refreshSoon()
    }

    suspend fun refresh() = init()

    private fun refreshSoon() {
        session.scope.launch {
            delay(800)
            init()
        }
    }

    private companion object {
        const val CONNECT = 1
        const val DISCONNECT = 2
        const val UNPAIR = 3
        const val ENABLE_AUTO = 4
        const val DISABLE_AUTO = 5
    }
}
