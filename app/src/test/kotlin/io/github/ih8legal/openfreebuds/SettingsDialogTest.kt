package io.github.ih8legal.openfreebuds

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.printToString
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

    private fun count() = rule.onAllNodesWithText("Cancellation level on tap").fetchSemanticsNodes().size

    private fun dump(label: String) {
        val roots = rule.onAllNodes(isRoot())
        val n = roots.fetchSemanticsNodes().size
        println("STEP $label: levelNodes=${count()} roots=$n")
        for (i in 0 until n) println("STEP $label root$i:\n" + roots[i].printToString(maxDepth = 40).lines().filter { it.contains("Text =") || it.contains("Node #") }.joinToString("\n"))
    }

    private fun openLevelDialog() {
        val app = RuntimeEnvironment.getApplication()
        rule.setContent { App(AppViewModel(app), requestPermission = {}) }
        dump("initial")
        rule.onNodeWithContentDescription("More options").performClick()
        dump("menu-open")
        rule.onNodeWithText("App settings").performClick()
        rule.waitForIdle()
        dump("after-nav")
        rule.onNodeWithText("Cancellation level on tap").performClick()
        rule.waitForIdle()
        dump("after-row-click")
        assertEquals("nodes after opening: ${count()}", 2, count())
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

    private fun openAlone() {
        val app = RuntimeEnvironment.getApplication()
        rule.setContent {
            val snackbar = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
            io.github.ih8legal.openfreebuds.ui.SettingsScreen(AppViewModel(app), snackbar) {}
        }
        rule.waitForIdle()
        dump("alone-initial")
    }

    @Test
    fun aloneInitialHasNoDialog() {
        openAlone()
        assertEquals("nodes initially: ${count()}", 1, count())
    }

    @Test
    fun aloneRowClickOpensThenCloseCloses() {
        openAlone()
        rule.onNodeWithText("Cancellation level on tap").performClick()
        rule.waitForIdle()
        dump("alone-opened")
        assertEquals(2, count())
        rule.onNodeWithText("Close").performClick()
        rule.waitForIdle()
        Thread.sleep(900)
        rule.waitForIdle()
        dump("alone-closed")
        assertEquals("nodes after close: ${count()}", 1, count())
    }
}
