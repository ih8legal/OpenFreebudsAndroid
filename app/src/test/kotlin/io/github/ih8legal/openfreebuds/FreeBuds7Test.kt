package io.github.ih8legal.openfreebuds

import io.github.ih8legal.openfreebuds.device.ActionId
import io.github.ih8legal.openfreebuds.device.Cmd
import io.github.ih8legal.openfreebuds.device.EqualizerHandler
import io.github.ih8legal.openfreebuds.device.GeneratedProfiles
import io.github.ih8legal.openfreebuds.device.HuaweiSession
import io.github.ih8legal.openfreebuds.device.PinchHandler
import io.github.ih8legal.openfreebuds.device.Profiles
import io.github.ih8legal.openfreebuds.device.setAction
import io.github.ih8legal.openfreebuds.protocol.HuaweiPacket
import io.github.ih8legal.openfreebuds.protocol.toHex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** HUAWEI FreeBuds 7, ported from upstream's `buds_7.py`. */
class FreeBuds7Test {
    @Test
    fun matchesBluetoothNames() {
        assertEquals(GeneratedProfiles.freeBuds7, Profiles.forBluetoothName("HUAWEI FreeBuds 7"))
        assertEquals(GeneratedProfiles.freeBuds7, Profiles.forBluetoothName("FreeBuds 7"))
        assertEquals(GeneratedProfiles.freeBuds7, Profiles.forBluetoothName("Alice's HUAWEI FreeBuds 7"))
        assertTrue(GeneratedProfiles.freeBuds7 in Profiles.all)
        // The neighbours keep their own profiles.
        assertEquals(GeneratedProfiles.freeBuds6i, Profiles.forBluetoothName("HUAWEI FreeBuds 6i"))
    }

    @Test
    fun pinchWritesLikeUpstream() =
        runBlocking {
            val scope = CoroutineScope(Dispatchers.Default)
            val written = ArrayList<HuaweiPacket>()
            val session = HuaweiSession(scope, GeneratedProfiles.freeBuds7) { written += HuaweiPacket.fromBytes(it)!! }
            session.handler<PinchHandler>()!!.init()
            assertEquals(2, session.state.value.actions[ActionId.PINCH_PLAY_PAUSE]!!.current)
            assertEquals(4, session.state.value.actions[ActionId.PINCH_NEXT]!!.current)
            assertEquals(3, session.state.value.actions[ActionId.PINCH_PREV]!!.current)

            session.setAction(ActionId.PINCH_NEXT, -1)
            val packet = written.single()
            assertEquals(Cmd.PINCH_WRITE, packet.command)
            assertEquals(1, packet.find(1).single().toInt())
            assertEquals(2, packet.find(2).single().toInt())
            assertEquals(0xFF, packet.find(3).single().toInt() and 0xFF)
            assertEquals(0xFF, packet.find(4).single().toInt() and 0xFF)
            assertEquals(-1, session.state.value.actions[ActionId.PINCH_NEXT]!!.current)
            session.close()
            scope.cancel()
        }

    @Test
    fun doubleTapIsLinkedAndDoesNotWait() =
        runBlocking {
            val scope = CoroutineScope(Dispatchers.Default)
            val written = ArrayList<HuaweiPacket>()
            lateinit var session: HuaweiSession
            session =
                HuaweiSession(scope, GeneratedProfiles.freeBuds7) { bytes ->
                    val packet = HuaweiPacket.fromBytes(bytes)!!
                    written += packet
                    if (packet.command == Cmd.DUAL_TAP_READ) {
                        // left = pause, right = pause, available: pause, next, prev and one code upstream's app hides
                        session.receive(
                            HuaweiPacket.response(
                                Cmd.DUAL_TAP_READ,
                                1 to byteArrayOf(1), 2 to byteArrayOf(2), 3 to byteArrayOf(1, 2, 7, 33),
                            ),
                        )
                    }
                }
            val tap = session.handlers.filterIsInstance<io.github.ih8legal.openfreebuds.device.TapHandler>().first { it.handles(ActionId.DOUBLE_LEFT) }
            tap.init()
            val options = session.state.value.actions[ActionId.DOUBLE_LEFT]!!.options.map { it.code }
            assertEquals(listOf(1, 2, 7), options)
            // Linked: the right earbud shows the shared (left) value, whatever it reports itself.
            assertEquals(1, session.state.value.actions[ActionId.DOUBLE_RIGHT]!!.current)

            written.clear()
            session.setAction(ActionId.DOUBLE_RIGHT, 2) // must return without any ACK
            val packet = written.single()
            assertEquals(Cmd.DUAL_TAP_WRITE, packet.command)
            assertEquals(2, packet.find(1).single().toInt())
            assertEquals(2, packet.find(2).single().toInt())
            assertEquals(2, session.state.value.actions[ActionId.DOUBLE_LEFT]!!.current)
            assertEquals(2, session.state.value.actions[ActionId.DOUBLE_RIGHT]!!.current)
            session.close()
            scope.cancel()
        }

    @Test
    fun symphonyIsSentAsTheCapturedPacket() =
        runBlocking {
            val scope = CoroutineScope(Dispatchers.Default)
            val written = ArrayList<String>()
            lateinit var session: HuaweiSession
            session =
                HuaweiSession(scope, GeneratedProfiles.freeBuds7) { bytes ->
                    written += bytes.toHex()
                    when (HuaweiPacket.fromBytes(bytes)!!.command) {
                        Cmd.EQ_READ -> session.receive(HuaweiPacket.response(Cmd.EQ_READ, 2 to byteArrayOf(5)))
                        Cmd.EQ_WRITE -> session.receive(HuaweiPacket.response(Cmd.EQ_WRITE, 1 to byteArrayOf(0)))
                    }
                }
            val eq = session.handler<EqualizerHandler>()!!
            eq.init()
            val state = session.state.value.equalizer
            assertNotNull(state)
            assertEquals("equalizer_preset_default", state!!.current)
            val labels = state.presets.map { it.label }
            assertTrue("equalizer_preset_symphony" in labels)
            assertTrue("equalizer_preset_movie" in labels)
            assertTrue("equalizer_preset_sport" in labels)
            assertEquals(listOf("equalizer_preset_symphony", "equalizer_preset_hi_fi_live"), state.templates)

            written.clear()
            eq.selectPreset("equalizer_preset_symphony")
            assertEquals(
                "5a001d002b490101c902010a050101030afb141e0a0000e7f60a000403323031c367",
                written.first(),
            )
            assertFalse(written.isEmpty())
            session.close()
            scope.cancel()
        }
}

/** Keeps the imported upstream device documents and the device profiles in step. */
class DeviceDocsTest {
    @Test
    fun everyDocumentedDeviceHasAProfile() {
        val dir = listOf(java.io.File("../docs/devices"), java.io.File("docs/devices")).first { it.isDirectory }
        val titles = dir.listFiles { f -> f.extension == "md" }!!.map { it.useLines { lines -> lines.first() }.removePrefix("# ").trim() }
        assertTrue("no device documents found", titles.isNotEmpty())
        val deferred = GeneratedProfiles.deferredTitles.map { t -> t.lowercase().filter { it.isLetterOrDigit() } }.toSet()
        val missing = titles.filter { !Profiles.knowsExactly(it) && it.lowercase().filter { c -> c.isLetterOrDigit() } !in deferred }
        assertTrue("Device documents without a profile (port it, or list it in .github/scripts/deferred_upstream.txt): $missing", missing.isEmpty())
    }
}
