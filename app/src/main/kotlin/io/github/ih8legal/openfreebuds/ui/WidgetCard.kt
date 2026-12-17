package io.github.ih8legal.openfreebuds.ui

import android.appwidget.AppWidgetManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.ih8legal.openfreebuds.R
import io.github.ih8legal.openfreebuds.widget.AncWidgetProvider

/** Lets the user place the home screen widget without hunting through the launcher's widget picker. */
@Composable
fun WidgetCard(onMessage: (Int) -> Unit) {
    val context = LocalContext.current
    val manager = AppWidgetManager.getInstance(context)
    val supported = manager.isRequestPinAppWidgetSupported
    SectionCard(stringResource(R.string.settings_widget)) {
        if (supported) {
            SettingRow(
                stringResource(R.string.settings_add_widget),
                stringResource(R.string.settings_add_widget_summary),
            ) {
                manager.requestPinAppWidget(AncWidgetProvider.componentName(context), null, null)
            }
        } else {
            SettingRow(stringResource(R.string.settings_add_widget), stringResource(R.string.settings_widget_manual))
        }
    }
}
