package io.github.ih8legal.openfreebuds

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.ih8legal.openfreebuds.ui.AppViewModel
import io.github.ih8legal.openfreebuds.ui.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Regression test: choice dialogs used to reopen forever because the row click handler ran during composition. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h2400dp-xxhdpi")
class SettingsDialogTest {
    @get:Rule val rule = createComposeRule()

    private fun count() = rule.onAllNodesWithText("Cancellation level on tap").fetchSemanticsNodes().size

    private fun showSettings() {
        val app = RuntimeEnvironment.getApplication()
        rule.setContent { SettingsScreen(AppViewModel(app), remember { SnackbarHostState() }) {} }
        rule.waitForIdle()
    }

    private fun openDialog() {
        showSettings()
        assertEquals("no dialog before any click", 1, count())
        rule.onNodeWithText("Cancellation level on tap").performClick()
        rule.waitForIdle()
        // Row title plus dialog title.
        assertEquals(2, count())
    }

    @Test
    fun closeButtonClosesDialog() {
        openDialog()
        rule.onNodeWithText("Close").performClick()
        rule.waitForIdle()
        assertEquals(1, count())
    }

    @Test
    fun pickingOptionClosesDialog() {
        openDialog()
        rule.onNodeWithText("Ultra").performClick()
        rule.waitForIdle()
        assertEquals(1, count())
    }
}
