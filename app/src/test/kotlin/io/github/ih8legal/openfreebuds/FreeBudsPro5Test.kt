package io.github.ih8legal.openfreebuds

import io.github.ih8legal.openfreebuds.device.ActionId
import io.github.ih8legal.openfreebuds.device.AncHandler
import io.github.ih8legal.openfreebuds.device.AwareLevel
import io.github.ih8legal.openfreebuds.device.Cmd
import io.github.ih8legal.openfreebuds.device.EqualizerHandler
import io.github.ih8legal.openfreebuds.device.GeneratedProfiles
import io.github.ih8legal.openfreebuds.device.HuaweiSession
import io.github.ih8legal.openfreebuds.device.PinchExtHandler
import io.github.ih8legal.openfreebuds.device.Profiles
import io.github.ih8legal.openfreebuds.device.setAction
import io.github.ih8legal.openfreebuds.protocol.HuaweiPacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** HUAWEI FreeBuds Pro 5, translated from upstream's `buds_pro_5.py` by the profile generator. */
class FreeBudsPro5Test {
    @Test
    fun profileIsKnown() {
        assertEquals(GeneratedProfiles.freeBudsPro5, Profiles.forBluetoothName("HUAWEI FreeBuds Pro 5"))
    }

    @Test
    fun awarenessOffersAdaptiveOnlyWhenAsked() {
        assertEquals(
            listOf(AwareLevel.VOICE_BOOST, AwareLevel.NORMAL, AwareLevel.ADAPTIVE),
            AncHandler(voiceBoost = true, adaptiveAwareness = true).awareLevelOptions,
        )
        assertEquals(listOf(AwareLevel.VOICE_BOOST, AwareLevel.NORMAL), AncHandler(voiceBoost = true).awareLevelOptions)
    }

    @Test
    fun pinchInCallAndHoldReadAndWrite() =
        runBlocking {
            val scope = CoroutineScope(Dispatchers.Default)
            val written = ArrayList<HuaweiPacket>()
            lateinit var session: HuaweiSession
            session =
                HuaweiSession(scope, GeneratedProfiles.freeBudsPro5) { bytes ->
                    val packet = HuaweiPacket.fromBytes(bytes)!!
                    written += packet
                    when (packet.command) {
                        Cmd.PINCH_READ -> {
                            val type = packet.find(1).single().toInt()
                            val scene = packet.find(2).single().toInt()
                            val value = if (type == 3) 6 else type
                            session.receive(HuaweiPacket.response(Cmd.PINCH_READ, 1 to type, 2 to scene, 3 to value, 4 to value))
                        }
                        Cmd.PINCH_WRITE ->
                            session.receive(HuaweiPacket.response(Cmd.PINCH_WRITE, 127 to byteArrayOf(0, 1, 0x86.toByte(), 0xA0.toByte())))
                    }
                }
            session.handler<PinchExtHandler>()!!.init()
            val actions = session.state.value.actions
            assertEquals(0, actions[ActionId.PINCH_CALL_ONCE]!!.current)
            assertEquals(1, actions[ActionId.PINCH_CALL_TWICE]!!.current)
            assertEquals(6, actions[ActionId.PINCH_HOLD_LEFT]!!.current)
            assertEquals(6, actions[ActionId.PINCH_HOLD_RIGHT]!!.current)
            assertEquals(
                listOf("tap_action_off", "tap_action_answer"),
                actions[ActionId.PINCH_CALL_ONCE]!!.options.map { it.key },
            )

            // A shared gesture writes both earbud values, like upstream.
            written.clear()
            session.setAction(ActionId.PINCH_CALL_ONCE, -1)
            val off = written.single()
            assertEquals(Cmd.PINCH_WRITE, off.command)
            assertEquals(listOf(0, 1, 0xFF, 0xFF), (1..4).map { off.find(it).single().toInt() and 0xFF })
            assertEquals(-1, session.state.value.actions[ActionId.PINCH_CALL_ONCE]!!.current)

            // A split gesture writes only the earbud that changed.
            written.clear()
            session.setAction(ActionId.PINCH_HOLD_LEFT, 5)
            val hold = written.single()
            assertEquals(listOf(3, 0, 5), (1..3).map { hold.find(it).single().toInt() })
            assertFalse(hold.has(4))
            assertEquals(5, session.state.value.actions[ActionId.PINCH_HOLD_LEFT]!!.current)
            assertEquals(6, session.state.value.actions[ActionId.PINCH_HOLD_RIGHT]!!.current)
            session.close()
            scope.cancel()
        }

    @Test
    fun customPresetsWithHiddenNamesAreNotShown() =
        runBlocking {
            fun custom(id: Int, label: String) = ByteArray(36).also {
                it[0] = id.toByte()
                it[1] = 10
                label.toByteArray().copyInto(it, 12)
            }
            val scope = CoroutineScope(Dispatchers.Default)
            lateinit var session: HuaweiSession
            session =
                HuaweiSession(scope, GeneratedProfiles.freeBudsPro5) { bytes ->
                    if (HuaweiPacket.fromBytes(bytes)!!.command == Cmd.EQ_READ) {
                        session.receive(
                            HuaweiPacket.response(Cmd.EQ_READ, 2 to byteArrayOf(5), 8 to (custom(0x20, "Symphony") + custom(0x21, "My preset"))),
                        )
                    }
                }
            session.handler<EqualizerHandler>()!!.init()
            val labels = session.state.value.equalizer!!.presets.map { it.label }
            assertFalse("Symphony" in labels)
            assertTrue("My preset" in labels)
            // The built-in presets and the Hi-Fi Live template are untouched.
            assertTrue("equalizer_preset_tchaikovsky_concert" in labels)
            assertTrue("equalizer_preset_hi_fi_live" in labels)
            session.close()
            scope.cancel()
        }
}
