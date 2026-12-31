package io.github.ih8legal.openfreebuds

import io.github.ih8legal.openfreebuds.device.ActionId
import io.github.ih8legal.openfreebuds.device.Cmd
import io.github.ih8legal.openfreebuds.device.EqualizerHandler
import io.github.ih8legal.openfreebuds.device.GeneratedProfiles
import io.github.ih8legal.openfreebuds.device.HuaweiSession
import io.github.ih8legal.openfreebuds.device.InEarHandler
import io.github.ih8legal.openfreebuds.device.LongTapSplitHandler
import io.github.ih8legal.openfreebuds.device.Profiles
import io.github.ih8legal.openfreebuds.protocol.HuaweiPacket
import io.github.ih8legal.openfreebuds.protocol.hexToBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Changes taken over from upstream after FreeBuds Pro 5: FreeBuds 7i, 6i reject call, wear state with the case, labels. */
class UpstreamSyncTest {
    @Test
    fun freeBuds7iHasItsOwnProfile() {
        assertEquals(GeneratedProfiles.freeBuds7i, Profiles.forBluetoothName("HUAWEI FreeBuds 7i"))
        assertEquals(GeneratedProfiles.freeBuds7, Profiles.forBluetoothName("HUAWEI FreeBuds 7"))
        assertEquals(GeneratedProfiles.freeBudsSe4, Profiles.forBluetoothName("HUAWEI FreeBuds SE 4 ANC"))
    }

    @Test
    fun deferredDevicesAreListedButNotMatched() {
        assertTrue("HONOR Earbuds X10 Pro" in GeneratedProfiles.deferredTitles)
        assertNull(Profiles.forBluetoothName("HONOR Earbuds X10 Pro"))
        assertNull(Profiles.forBluetoothName("HONOR Earbuds 3 Pro"))
    }

    @Test
    fun equalizerLabelsFitTheEarbudsField() {
        assertEquals("short", EqualizerHandler.fitLabel("short"))
        assertEquals("a".repeat(24), EqualizerHandler.fitLabel("a".repeat(40)))
        // Two byte characters are cut whole, never in the middle.
        val cut = EqualizerHandler.fitLabel("é".repeat(20))
        assertEquals(12, cut.length)
        assertTrue(cut.toByteArray(Charsets.UTF_8).size <= 24)
        // Characters outside the BMP (a surrogate pair) are not split either.
        val emoji = EqualizerHandler.fitLabel("a".repeat(22) + "\uD83C\uDFB5")
        assertEquals("a".repeat(22), emoji)
    }

    @Test
    fun longPressInCallCanRejectInsteadOfAnswer() =
        runBlocking {
            val scope = CoroutineScope(Dispatchers.Default)
            lateinit var session: HuaweiSession
            session =
                HuaweiSession(scope, GeneratedProfiles.freeBuds6i) { bytes ->
                    val packet = HuaweiPacket.fromBytes(bytes)!!
                    if (packet.command == Cmd.LONG_TAP_SPLIT_READ_BASE) {
                        session.receive(HuaweiPacket.response(Cmd.LONG_TAP_SPLIT_READ_BASE, 1 to 10, 2 to 10, 4 to 0))
                    }
                }
            session.handler<LongTapSplitHandler>()!!.init()
            val call = session.state.value.actions[ActionId.LONG_CALL]!!
            assertEquals(listOf("tap_action_off", "tap_action_reject"), call.options.map { it.key })
            scope.cancel()
        }

    /** Packets captured from real FreeBuds 7i, from upstream's test_buds7i.py. */
    @Test
    fun freeBuds7iWearStateUsesTheFirstTwoValues() =
        runBlocking {
            val scope = CoroutineScope(Dispatchers.Default)
            val session = HuaweiSession(scope, GeneratedProfiles.freeBuds7i) { }
            val handler = session.handler<InEarHandler>()!!

            suspend fun wear(hex: String): Triple<Int?, Int?, Boolean?> {
                handler.onPackage(HuaweiPacket.fromBytes(hex.hexToBytes())!!)
                return session.state.value.let { Triple(it.earLeft, it.earRight, it.inEar) }
            }
            assertEquals(Triple(0, 0, false), wear("5a000f002b25010100020100030100040100363f"))
            assertEquals(Triple(1, 1, true), wear("5a000f002b25010101020101030100040100e11b"))
            assertEquals(Triple(1, 0, false), wear("5a000f002b25010101020100030100040100597a"))
            scope.cancel()
        }

    @Test
    fun longPresetNamesDoNotCreateTwins() =
        runBlocking {
            val scope = CoroutineScope(Dispatchers.Default)
            // Earbuds that store custom presets like the real ones: 36 byte rows with a 24 byte label field.
            val stored = LinkedHashMap<Int, ByteArray>()
            var current = 1
            lateinit var session: HuaweiSession
            session =
                HuaweiSession(scope, GeneratedProfiles.freeBuds7i) { bytes ->
                    val packet = HuaweiPacket.fromBytes(bytes)!!
                    when (packet.command) {
                        Cmd.EQ_WRITE -> {
                            current = packet.find(1).single().toInt() and 0xFF
                            val data = packet.find(3)
                            if (data.isNotEmpty()) {
                                stored[current] = byteArrayOf(current.toByte(), data.size.toByte()) + data + packet.find(4).copyOf(24)
                            }
                            session.receive(HuaweiPacket.response(Cmd.EQ_WRITE, 127 to byteArrayOf(0, 1, 0x86.toByte(), 0xA0.toByte())))
                        }
                        Cmd.EQ_READ -> {
                            val rows = stored.values.fold(ByteArray(0)) { all, row -> all + row }
                            session.receive(HuaweiPacket.response(Cmd.EQ_READ, 2 to current, 8 to rows))
                        }
                    }
                }
            val eq = session.handler<EqualizerHandler>()!!
            eq.init()
            val name = "\u00e9".repeat(12) // 24 bytes
            eq.selectPreset(name + "A")
            assertEquals(name, session.state.value.equalizer!!.current)
            // Cut to the same 24 bytes: selects the preset above instead of adding a second one with its name.
            eq.selectPreset(name + "B")
            assertEquals(1, session.state.value.equalizer!!.presets.count { it.label == name })
            assertEquals(setOf(100), stored.keys)
            scope.cancel()
        }

    @Test
    fun wearStateWithCaseCountsOneWornEarbudWhenTheOtherIsInTheCase() =
        runBlocking {
            val scope = CoroutineScope(Dispatchers.Default)
            lateinit var session: HuaweiSession
            var reply: HuaweiPacket? = null
            session =
                HuaweiSession(scope, GeneratedProfiles.freeBudsPro5) { bytes ->
                    val packet = HuaweiPacket.fromBytes(bytes)!!
                    if (packet.command == Cmd.IN_EAR_EVENT_2) reply?.let { session.receive(it) }
                }
            val handler = session.handler<InEarHandler>()!!

            // Left worn, right in the case: in ear.
            reply = HuaweiPacket.response(Cmd.IN_EAR_EVENT_2, 1 to 1, 2 to 0, 3 to 0, 4 to 1)
            handler.init()
            assertEquals(true, session.state.value.inEar)
            assertEquals(1, session.state.value.earLeft)
            assertEquals(0, session.state.value.earRight)

            // Pushed packets go through an async inbox, so hand them to the handler directly.
            // Left worn, right out of the case and not worn: not in ear.
            handler.onPackage(HuaweiPacket.response(Cmd.IN_EAR_EVENT_2, 1 to 1, 2 to 0, 3 to 0, 4 to 0))
            assertEquals(false, session.state.value.inEar)

            // Nothing worn, both in the case: not in ear.
            handler.onPackage(HuaweiPacket.response(Cmd.IN_EAR_EVENT_2, 1 to 0, 2 to 0, 3 to 1, 4 to 1))
            assertEquals(false, session.state.value.inEar)

            // Both worn.
            handler.onPackage(HuaweiPacket.response(Cmd.IN_EAR_EVENT_2, 1 to 1, 2 to 1, 3 to 0, 4 to 0))
            assertEquals(true, session.state.value.inEar)
            scope.cancel()
        }
}
