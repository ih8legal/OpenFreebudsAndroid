package io.github.ih8legal.openfreebuds

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.robolectric.RuntimeEnvironment
import io.github.ih8legal.openfreebuds.ui.App
import io.github.ih8legal.openfreebuds.ui.AppViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsDialogTest {
    @get:Rule val rule = createComposeRule()

    private fun openLevelDialog() {
        val app = RuntimeEnvironment.getApplication()
        rule.setContent { App(AppViewModel(app), requestPermission = {}) }
        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText("App settings").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Cancellation level on tap").performClick()
        rule.waitForIdle()
        // Row title plus dialog title.
        assertEquals(2, rule.onAllNodesWithText("Cancellation level on tap").fetchSemanticsNodes().size)
    }

    @Test
    fun closeButtonClosesDialog() {
        openLevelDialog()
        rule.onNodeWithText("Close").performClick()
        rule.waitForIdle()
        Thread.sleep(800)
        rule.waitForIdle()
        assertEquals(1, rule.onAllNodesWithText("Cancellation level on tap").fetchSemanticsNodes().size)
    }

    @Test
    fun pickingOptionClosesDialog() {
        openLevelDialog()
        rule.onNodeWithText("Ultra").performClick()
        rule.waitForIdle()
        Thread.sleep(800)
        rule.waitForIdle()
        assertEquals(1, rule.onAllNodesWithText("Cancellation level on tap").fetchSemanticsNodes().size)
    }
}
