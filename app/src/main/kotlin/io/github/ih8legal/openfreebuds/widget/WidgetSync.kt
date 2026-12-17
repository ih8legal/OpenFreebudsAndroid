package io.github.ih8legal.openfreebuds.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import io.github.ih8legal.openfreebuds.device.ConnectionManager
import io.github.ih8legal.openfreebuds.device.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

/** Mirrors the live connection into the stored [WidgetSnapshot] and redraws any placed widgets. */
object WidgetSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var started = false

    @OptIn(FlowPreview::class)
    fun start(context: Context, manager: ConnectionManager) {
        if (started) return
        started = true
        val app = context.applicationContext
        val store = WidgetStore(app)
        scope.launch {
            manager.state.collectLatest { connection ->
                when (connection) {
                    is ConnectionState.Ready ->
                        // Debounced: the earbuds report many values in a burst while connecting.
                        connection.session.state.debounce(300).collectLatest { state ->
                            store.save(store.load().withDeviceState(connection.deviceName, state, System.currentTimeMillis()))
                            refreshAll(app)
                        }
                    is ConnectionState.Connecting -> {
                        store.save(store.load().copy(link = WidgetLink.CONNECTING))
                        refreshAll(app)
                    }
                    is ConnectionState.Failed, ConnectionState.Idle -> {
                        // Keep the last known numbers; just mark them as not live.
                        store.save(store.load().copy(link = WidgetLink.DISCONNECTED))
                        refreshAll(app)
                    }
                }
            }
        }
    }

    /** Redraw all placed widgets from the stored snapshot. Cheap when none are placed. */
    fun refreshAll(context: Context) {
        val app = context.applicationContext
        val awm = AppWidgetManager.getInstance(app)
        val ids = awm.getAppWidgetIds(AncWidgetProvider.componentName(app))
        if (ids.isEmpty()) return
        val views = WidgetViews.build(app, WidgetStore(app).load())
        awm.updateAppWidget(ids, views)
    }
}
