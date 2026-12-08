package io.github.ih8legal.openfreebuds

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.printToLog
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
@Config(sdk = [35], qualifiers = "w411dp-h2400dp-xxhdpi")
class SettingsDialogTest {
    @get:Rule val rule = createComposeRule()

    private fun openLevelDialog() {
        val app = RuntimeEnvironment.getApplication()
        rule.setContent { App(AppViewModel(app), requestPermission = {}) }
        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText("App settings").performClick()
        rule.waitForIdle()
        try {
            rule.onNodeWithText("Cancellation level on tap").performClick()
        } catch (e: AssertionError) {
            val roots = rule.onAllNodes(isRoot())
            for (i in 0 until roots.fetchSemanticsNodes().size) roots[i].printToLog("TREE$i")
            println("FAILMSG " + e.message)
            throw e
        }
        rule.waitForIdle()
        // Row title plus dialog title.
        val n = rule.onAllNodesWithText("Cancellation level on tap").fetchSemanticsNodes().size
        assertEquals("nodes after opening: $n", 2, n)
    }

    @Test
    fun closeButtonClosesDialog() {
        openLevelDialog()
        rule.onNodeWithText("Close").performClick()
        rule.waitForIdle()
        Thread.sleep(800)
        rule.waitForIdle()
        val n = rule.onAllNodesWithText("Cancellation level on tap").fetchSemanticsNodes().size
        assertEquals("nodes after closing: $n", 1, n)
    }

    @Test
    fun pickingOptionClosesDialog() {
        openLevelDialog()
        rule.onNodeWithText("Ultra").performClick()
        rule.waitForIdle()
        Thread.sleep(800)
        rule.waitForIdle()
        val n = rule.onAllNodesWithText("Cancellation level on tap").fetchSemanticsNodes().size
        assertEquals("nodes after closing: $n", 1, n)
    }
}
