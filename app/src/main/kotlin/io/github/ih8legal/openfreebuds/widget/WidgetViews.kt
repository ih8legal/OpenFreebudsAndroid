package io.github.ih8legal.openfreebuds.widget

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.view.View
import android.widget.RemoteViews
import io.github.ih8legal.openfreebuds.MainActivity
import io.github.ih8legal.openfreebuds.R
import io.github.ih8legal.openfreebuds.device.AncMode

/** Builds the widget's [RemoteViews] from a [WidgetSnapshot]. */
object WidgetViews {
    private data class ModeButton(val mode: Int, val viewId: Int)

    private val buttons =
        listOf(
            ModeButton(AncMode.CANCEL, R.id.widget_mode_cancel),
            ModeButton(AncMode.AWARE, R.id.widget_mode_aware),
            ModeButton(AncMode.OFF, R.id.widget_mode_off),
        )

    fun build(context: Context, s: WidgetSnapshot, now: Long = System.currentTimeMillis()): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_anc)
        val reachable = s.link != WidgetLink.DISCONNECTED

        views.setTextViewText(R.id.widget_title, s.deviceName ?: context.getString(R.string.app_name))
        views.setTextViewText(R.id.widget_status, statusText(context, s, now))

        val hasParts = s.left != null || s.right != null || s.case != null
        views.setTextViewText(R.id.widget_left, percent(if (hasParts) s.left else s.global))
        views.setTextViewText(R.id.widget_right, percent(s.right))
        views.setTextViewText(R.id.widget_case, percent(s.case))
        views.setTextViewText(
            R.id.widget_left_label,
            context.getString(if (hasParts) R.string.battery_left else R.string.battery_overall),
        )
        // Without separate left/right values (single battery value) only one column makes sense.
        val partsVisibility = if (hasParts) View.VISIBLE else View.GONE
        views.setViewVisibility(R.id.widget_right_col, partsVisibility)
        views.setViewVisibility(R.id.widget_case_col, partsVisibility)

        for (b in buttons) {
            val selected = s.ancMode == b.mode
            views.setInt(
                b.viewId,
                "setBackgroundResource",
                if (selected) R.drawable.widget_chip_selected else R.drawable.widget_chip,
            )
            views.setTextColor(
                b.viewId,
                context.getColor(if (selected) R.color.widget_on_accent else R.color.widget_text),
            )
            views.setOnClickPendingIntent(b.viewId, broadcast(context, AncWidgetProvider.ACTION_SET_MODE, b.mode))
        }
        views.setOnClickPendingIntent(R.id.widget_refresh, broadcast(context, AncWidgetProvider.ACTION_REFRESH, -1))
        views.setOnClickPendingIntent(R.id.widget_info, openApp(context))

        // Stale values are still shown, just dimmed so nobody mistakes them for live ones.
        views.setFloat(R.id.widget_info, "setAlpha", if (reachable) 1f else 0.55f)
        return views
    }

    internal fun percent(value: Int?): String = if (value == null) "–" else "$value%"

    private fun statusText(context: Context, s: WidgetSnapshot, now: Long): String =
        when {
            s.link == WidgetLink.CONNECTING -> context.getString(R.string.tile_connecting)
            s.link == WidgetLink.CONNECTED && s.charging -> context.getString(R.string.battery_charging)
            s.link == WidgetLink.CONNECTED -> context.getString(R.string.widget_connected)
            s.link == WidgetLink.ONLINE && s.seenAt > 0 ->
                context.getString(
                    R.string.widget_connected_updated,
                    DateUtils.getRelativeTimeSpanString(s.seenAt, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE),
                )
            s.link == WidgetLink.ONLINE -> context.getString(R.string.widget_connected)
            s.seenAt > 0 ->
                context.getString(
                    R.string.widget_last_seen,
                    DateUtils.getRelativeTimeSpanString(s.seenAt, now, DateUtils.MINUTE_IN_MILLIS),
                )
            else -> context.getString(R.string.tile_not_connected)
        }

    private fun broadcast(context: Context, action: String, mode: Int): PendingIntent {
        val intent =
            Intent(action)
                .setComponent(ComponentName(context, AncWidgetProvider::class.java))
                .putExtra(AncWidgetProvider.EXTRA_MODE, mode)
        return PendingIntent.getBroadcast(
            context,
            action.hashCode() + mode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
