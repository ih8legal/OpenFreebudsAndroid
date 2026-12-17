package io.github.ih8legal.openfreebuds

import android.widget.FrameLayout
import android.widget.TextView
import io.github.ih8legal.openfreebuds.device.AncMode
import io.github.ih8legal.openfreebuds.device.DeviceState
import io.github.ih8legal.openfreebuds.device.Anc
import io.github.ih8legal.openfreebuds.device.Battery
import io.github.ih8legal.openfreebuds.widget.WidgetLink
import io.github.ih8legal.openfreebuds.widget.WidgetSnapshot
import io.github.ih8legal.openfreebuds.widget.WidgetStore
import io.github.ih8legal.openfreebuds.widget.WidgetViews
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetTest {
    private val context get() = RuntimeEnvironment.getApplication()

    private fun text(root: android.view.View, id: Int) = root.findViewById<TextView>(id).text.toString()

    @Test
    fun rendersBatteryAndMode() {
        val snap = WidgetSnapshot("Buds", WidgetLink.CONNECTED, left = 85, right = 84, case = 62, ancMode = AncMode.AWARE, seenAt = 1)
        val root = WidgetViews.build(context, snap).apply(context, FrameLayout(context))
        assertEquals("85%", text(root, R.id.widget_left))
        assertEquals("84%", text(root, R.id.widget_right))
        assertEquals("62%", text(root, R.id.widget_case))
        assertEquals("Buds", text(root, R.id.widget_title))
        assertEquals("Connected", text(root, R.id.widget_status))
        // The ring follows the percentage, and only the active mode shows its highlighted chip.
        assertEquals(85, root.findViewById<android.widget.ImageView>(R.id.widget_left_ring).drawable.level)
        assertEquals(62, root.findViewById<android.widget.ImageView>(R.id.widget_case_ring).drawable.level)
        assertEquals(android.view.View.VISIBLE, root.findViewById<android.view.View>(R.id.widget_mode_aware_sel).visibility)
        assertEquals(android.view.View.GONE, root.findViewById<android.view.View>(R.id.widget_mode_cancel_sel).visibility)
        assertEquals(android.view.View.VISIBLE, root.findViewById<android.view.View>(R.id.widget_mode_cancel_unsel).visibility)
    }

    @Test
    fun missingValuesShowDashAndStaleShowsLastSeen() {
        val snap = WidgetSnapshot(link = WidgetLink.DISCONNECTED, left = 50, seenAt = 1_000_000L)
        val root = WidgetViews.build(context, snap, now = 1_000_000L + 5 * 60_000L).apply(context, FrameLayout(context))
        assertEquals("–", text(root, R.id.widget_right))
        assertEquals("Last seen 5 minutes ago", text(root, R.id.widget_status))
    }

    @Test
    fun earbudsOnPhoneButSessionClosedStillReadsAsConnected() {
        val snap = WidgetSnapshot(link = WidgetLink.ONLINE, left = 50, seenAt = 1_000_000L)
        val root = WidgetViews.build(context, snap, now = 1_000_000L + 5 * 60_000L).apply(context, FrameLayout(context))
        assertEquals(true, text(root, R.id.widget_status).startsWith("Connected"))
        assertEquals("50%", text(root, R.id.widget_left))
    }

    @Test
    fun snapshotKeepsLastKnownValuesAndRoundTrips() {
        val first = WidgetSnapshot().withDeviceState("Buds", DeviceState(battery = Battery(left = 80, right = 81, case = 70), anc = Anc(AncMode.CANCEL, null, emptyList())), 10)
        val second = first.withDeviceState(null, DeviceState(battery = Battery(left = 79)), 20)
        assertEquals(79, second.left)
        assertEquals(81, second.right)
        assertEquals(AncMode.CANCEL, second.ancMode)
        assertEquals("Buds", second.deviceName)
        val store = WidgetStore(context)
        store.save(second)
        assertEquals(second, store.load())
        assertNull(WidgetSnapshot().left)
    }
}
