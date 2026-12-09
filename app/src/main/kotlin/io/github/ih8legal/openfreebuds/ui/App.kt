package io.github.ih8legal.openfreebuds.ui

import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

enum class Screen { HOME, GESTURES, EQUALIZER, DUAL_CONNECT, INFO, ABOUT }

@Composable
fun App(vm: AppViewModel, requestPermission: () -> Unit) {
    val context = LocalContext.current
    val connection by vm.connection.collectAsState()
    val state by vm.device.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(context.getString(it)) }
    }
    BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }

    val back = { screen = Screen.HOME }
    val prefsVersion by vm.prefsVersion.collectAsState()
    @Suppress("UNUSED_VARIABLE") val refresh = prefsVersion
    OpenFreebudsTheme {
      androidx.compose.runtime.CompositionLocalProvider(LocalHeaderStyle provides vm.prefs.headerStyle) {
        when (screen) {
            Screen.HOME -> HomeScreen(vm, connection, state, snackbar, requestPermission) { screen = it }
            Screen.GESTURES -> GesturesScreen(vm, state, snackbar, back)
            Screen.EQUALIZER -> EqualizerScreen(vm, state, snackbar, back)
            Screen.DUAL_CONNECT -> DualConnectScreen(vm, state, snackbar, back)
            Screen.INFO -> InfoScreen(vm, connection, state, snackbar, back)
            Screen.ABOUT -> AboutScreen(snackbar, back)
        }
      }
    }
}
