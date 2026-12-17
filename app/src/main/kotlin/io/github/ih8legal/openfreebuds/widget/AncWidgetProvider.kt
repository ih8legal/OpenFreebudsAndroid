package io.github.ih8legal.openfreebuds.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import io.github.ih8legal.openfreebuds.data.AppPrefs
import io.github.ih8legal.openfreebuds.device.AncHandler
import io.github.ih8legal.openfreebuds.device.AncMode
import io.github.ih8legal.openfreebuds.device.ConnectionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Home screen widget: battery levels and the noise cancellation mode, tappable to change it. */
class AncWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Creating the manager also starts the sync that keeps the widget current while the app process lives.
        val manager = ConnectionManager.get(context)
        WidgetSync.refreshAll(context)
        // Then find out whether the earbuds are connected to the phone, which the stored state may not know.
        val pending = goAsync()
        scope.launch {
            try {
                manager.startListening()
                WidgetSync.syncPhoneLink(context, manager)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_SET_MODE -> act(context, intent.getIntExtra(EXTRA_MODE, -1).takeIf { it >= 0 })
            ACTION_REFRESH -> act(context, null)
        }
    }

    /** Connect briefly, optionally switch the mode, and let go again. Bounded by the broadcast time limit. */
    private fun act(context: Context, mode: Int?) {
        val pending = goAsync()
        val manager = ConnectionManager.get(context)
        scope.launch {
            manager.hold()
            try {
                val session = withTimeoutOrNull(BUDGET_MS) { manager.awaitSession() }
                if (session != null && mode != null) {
                    val anc = session.state.value.anc
                    if (anc != null && anc.mode != mode) {
                        session.update { it.copy(anc = anc.copy(mode = mode)) }
                        val level = if (mode == AncMode.CANCEL) AppPrefs(context).tileCancelLevel else null
                        try {
                            session.handler<AncHandler>()?.setMode(mode, level)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            session.handler<AncHandler>()?.let { runCatching { it.onInit() } }
                        }
                    }
                }
            } finally {
                manager.release(RELEASE_GRACE_MS)
                WidgetSync.refreshAll(context)
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SET_MODE = "io.github.ih8legal.openfreebuds.widget.SET_MODE"
        const val ACTION_REFRESH = "io.github.ih8legal.openfreebuds.widget.REFRESH"
        const val EXTRA_MODE = "mode"

        // A broadcast receiver may run for about ten seconds; stay safely below that.
        private const val BUDGET_MS = 8_000L
        private const val RELEASE_GRACE_MS = 20_000L
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        fun componentName(context: Context) = ComponentName(context, AncWidgetProvider::class.java)
    }
}
