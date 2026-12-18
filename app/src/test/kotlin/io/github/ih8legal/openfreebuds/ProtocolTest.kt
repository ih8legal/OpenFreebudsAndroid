package io.github.ih8legal.openfreebuds

import io.github.ih8legal.openfreebuds.device.AncHandler
import io.github.ih8legal.openfreebuds.device.AncMode
import io.github.ih8legal.openfreebuds.device.CancelLevel
import io.github.ih8legal.openfreebuds.device.Cmd
import io.github.ih8legal.openfreebuds.device.GeneratedProfiles
import io.github.ih8legal.openfreebuds.device.HuaweiSession
import io.github.ih8legal.openfreebuds.device.InEarCache
import io.github.ih8legal.openfreebuds.device.InEarHandler
import io.github.ih8legal.openfreebuds.device.Profiles
import io.github.ih8legal.openfreebuds.protocol.Crc16
import io.github.ih8legal.openfreebuds.protocol.FrameParser
import io.github.ih8legal.openfreebuds.protocol.HuaweiPacket
import io.github.ih8legal.openfreebuds.protocol.hexToBytes
import io.github.ih8legal.openfreebuds.protocol.toHex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Golden vectors were produced by the original OpenFreebuds Python implementation. */
class ProtocolTest {
    @Test
    fun crcMatchesXmodemCheckValue() {
        // Standard CRC-16/XMODEM check value for "123456789".
        assertEquals(0x31C3, Crc16.xmodem("123456789".toByteArray()))
    }

    @Test
    fun buildsRequestsLikeUpstream() {
        assertEquals("5a0009000108010002000300fbb9", HuaweiPacket.read(Cmd.BATTERY_READ, 1, 2, 3).toBytes().toHex())
        assertEquals("5a0007002b2a010002001d33", HuaweiPacket.read(Cmd.ANC_READ, 1, 2).toBytes().toHex())
        assertEquals(
            "5a0007002b04010201ffffec",
            HuaweiPacket.change(Cmd.ANC_WRITE, 1 to byteArrayOf(1, 0xFF.toByte())).toBytes().toHex(),
        )
        assertEquals(
            "5a0007002b0401020000d22d",
            HuaweiPacket.change(Cmd.ANC_WRITE, 1 to byteArrayOf(0, 0)).toBytes().toHex(),
        )
        assertEquals(
            "5a0007002b0401020102c15e",
            HuaweiPacket.change(Cmd.ANC_WRITE, 1 to byteArrayOf(1, 2)).toBytes().toHex(),
        )
        assertEquals("5a0006002b10010101a956", HuaweiPacket.change(Cmd.AUTO_PAUSE_WRITE, 1 to 1).toBytes().toHex())
        assertEquals("5a000600011f01010203c1", HuaweiPacket.change(Cmd.DUAL_TAP_WRITE, 1 to 2).toBytes().toHex())
        assertEquals("5a000600011f0101ff3d73", HuaweiPacket.change(Cmd.DUAL_TAP_WRITE, 1 to -1).toBytes().toHex())
        assertEquals(
            "5a0018002b4901016402010303030102fb04054d7920455105010134d6",
            HuaweiPacket.change(
                Cmd.EQ_WRITE,
                1 to 100,
                2 to 3,
                3 to byteArrayOf(1, 2, 0xFB.toByte()),
                4 to "My EQ",
                5 to 1,
            ).toBytes().toHex(),
        )
    }

    @Test
    fun parsesBatteryResponse() {
        val packet = HuaweiPacket.fromBytes("5a0014000108010140020310203003030001000402140a1461".hexToBytes())
        assertNotNull(packet)
        assertEquals(Cmd.BATTERY_READ, packet!!.command)
        assertEquals("102030", packet.find(2).toHex())
        assertEquals(0x40, packet.find(1)[0].toInt())
        assertEquals("000100", packet.find(3).toHex())
    }

    @Test
    fun rejectsBadChecksum() {
        assertNull(HuaweiPacket.fromBytes("5a0014000108010140020310203003030001000402140a1462".hexToBytes()))
    }

    @Test
    fun streamParserHandlesChunksAndGarbage() {
        val one = "5a0007002b2a010202016372".hexToBytes()
        val two = "5a0014000108010140020310203003030001000402140a1461".hexToBytes()
        val parser = FrameParser()
        val stream = byteArrayOf(0x00, 0x13, 0x5A, 0x00, 0x01) + one + two
        val out = ArrayList<HuaweiPacket>()
        // Feed one byte at a time to exercise reassembly.
        for (b in stream) out += parser.feed(byteArrayOf(b))
        assertEquals(listOf(Cmd.ANC_READ, Cmd.BATTERY_READ), out.map { it.command })
    }

    @Test
    fun ancHandlerReadsAndWrites() =
        runBlocking {
            val scope = CoroutineScope(Dispatchers.Default)
            val written = ArrayList<String>()
            lateinit var session: HuaweiSession
            session =
                HuaweiSession(scope, GeneratedProfiles.freeBudsPro3) { bytes ->
                    val hex = bytes.toHex()
                    written += hex
                    when (hex) {
                        // ANC read request -> level ultra (2), mode cancellation (1)
                        "5a0007002b2a010002001d33" -> session.receive(HuaweiPacket.fromBytes("5a0007002b2a010202016372".hexToBytes())!!)
                        // Mode write -> acknowledge with the same command
                        "5a0007002b0401020102c15e" -> session.receive(HuaweiPacket.response(Cmd.ANC_WRITE, 1 to byteArrayOf(0)))
                    }
                }
            val anc = session.handler<AncHandler>()!!
            anc.init()
            val state = session.state.value.anc
            assertNotNull(state)
            assertEquals(AncMode.CANCEL, state!!.mode)
            assertEquals(CancelLevel.ULTRA, state.level)
            assertTrue(CancelLevel.DYNAMIC in state.levelOptions)

            anc.setLevel(CancelLevel.ULTRA)
            assertTrue("level write sent", written.contains("5a0007002b0401020102c15e"))
            session.close()
            scope.cancel()
        }

    @Test
    fun profilesMatchBluetoothNames() {
        assertEquals(GeneratedProfiles.freeBudsPro3, Profiles.forBluetoothName("HUAWEI FreeBuds Pro 3"))
        assertEquals(GeneratedProfiles.freeBudsPro3, Profiles.forBluetoothName("huawei freebuds pro 3"))
        assertEquals(GeneratedProfiles.freeBudsPro2, Profiles.forBluetoothName("HUAWEI FreeBuds Pro 2"))
        assertEquals(GeneratedProfiles.freeBudsPro, Profiles.forBluetoothName("HUAWEI FreeBuds Pro"))
        assertEquals(GeneratedProfiles.freeBudsPro3, Profiles.forBluetoothName("HUAWEI FreeBuds Pro 3 (Alice)"))
        assertEquals(GeneratedProfiles.freeBudsPro3, Profiles.forBluetoothName("HUAWEI FreeBuds Pro 4"))
        assertEquals(GeneratedProfiles.freeBudsPro3, Profiles.forBluetoothName("HUAWEI FreeBuds Pro4"))
        assertEquals(GeneratedProfiles.freeBudsPro3, Profiles.forBluetoothName("FreeBuds Pro 4"))
        assertEquals(GeneratedProfiles.freeBudsPro3, Profiles.forBluetoothName("Alice's HUAWEI FreeBuds Pro 4"))
        assertNull(Profiles.forBluetoothName("Some Speaker"))
    }

    /** Packets as captured from a FreeBuds Pro 4: p1 = left, p3 = right, p2 and p4 constant. */
    @Test
    fun inEarHandlerReadsFourValuePackets() =
        runBlocking {
            val scope = CoroutineScope(Dispatchers.Default)
            val session = HuaweiSession(scope, GeneratedProfiles.freeBudsPro3) { }
            session.deviceAddress = "AA:BB:CC:DD:EE:FF"
            InEarCache.clear("AA:BB:CC:DD:EE:FF")
            val handler = session.handler<InEarHandler>()!!
            fun push(p1: Int, p2: Int, p3: Int, p4: Int) =
                runBlocking {
                    handler.onPackage(
                        HuaweiPacket.response(Cmd.IN_EAR_EVENT_2, 1 to byteArrayOf(p1.toByte()), 2 to byteArrayOf(p2.toByte()), 3 to byteArrayOf(p3.toByte()), 4 to byteArrayOf(p4.toByte())),
                    )
                }

            push(0, 0, 0, 1)
            assertEquals(0, session.state.value.earLeft)
            assertEquals(0, session.state.value.earRight)
            assertEquals(false, session.state.value.inEar)

            push(1, 0, 0, 1)
            assertEquals(1, session.state.value.earLeft)
            assertEquals(0, session.state.value.earRight)

            push(0, 0, 1, 1)
            assertEquals(0, session.state.value.earLeft)
            assertEquals(1, session.state.value.earRight)

            push(1, 0, 1, 1)
            assertEquals(true, session.state.value.inEar)

            // A new session for the same device starts from the last known state instead of unknown.
            val next = HuaweiSession(scope, GeneratedProfiles.freeBudsPro3) { }
            next.deviceAddress = "AA:BB:CC:DD:EE:FF"
            next.handler<InEarHandler>()!!.init()
            assertEquals(1, next.state.value.earLeft)
            assertEquals(1, next.state.value.earRight)
            session.close()
            next.close()
            scope.cancel()
        }
}
