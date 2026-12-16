package site.hellodeepak.telos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class IslandTest {
    @get:Rule val rule = createComposeRule()

    @Test fun topFadeFollowsScrollAndLeavesBodyUntouched() {
        rule.setContent {
            Paper("OLED") {
                Box {
                    Column(Modifier.size(144.dp).testTag("scroll").pageScroll()) {
                        Box(Modifier.fillMaxWidth().height(640.dp).background(Color.White))
                    }
                }
            }
        }
        val scroll = rule.onNodeWithTag("scroll")
        assertTrue(scroll.captureToImage().toPixelMap()[10, 1].red > .95f)
        scroll.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 400f) }
        val pixels = scroll.captureToImage().toPixelMap()
        assertTrue(pixels[10, 1].red < .1f)
        assertTrue(pixels[10, pixels.height / 2].red > .95f)
        scroll.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, -400f) }
        assertTrue(scroll.captureToImage().toPixelMap()[10, 1].red > .95f)
    }

    @Test fun pageScrollsBehindIslandAndLastRowClearsIt() {
        rule.setContent {
            Paper("Ivory") {
                FloatingTabLayout(bottomBar = { Island("Today", true) {} }) {
                    Column(
                        Modifier.fillMaxSize().testTag("viewport")
                            .pageScroll(rememberScrollState()).padding(pagePadding())
                    ) {
                        Spacer(Modifier.height(1600.dp))
                        Text("Last row")
                    }
                }
            }
        }
        val viewport = rule.onNodeWithTag("viewport")
        val bar = rule.onNodeWithText("Today").fetchSemanticsNode().boundsInRoot
        assertTrue(viewport.fetchSemanticsNode().boundsInRoot.bottom > bar.bottom)
        viewport.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 10000f) }
        val last = rule.onNodeWithText("Last row").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(last.bottom < bar.top)
    }

    @Test fun clearLensHasNeutralEdgesAndHighlightsOnlyTheSelectedTab() {
        var current by mutableStateOf("Today")
        rule.setContent {
            Paper("Charcoal") { Island(current, false) { current = it } }
        }
        rule.onNodeWithText("Learn").performClick()
        rule.waitForIdle()
        for (tab in tabs.keys) {
            val pixels = rule.onNodeWithText(tab).captureToImage().toPixelMap()
            var terracotta = false
            for (y in 0 until pixels.height) {
                for (x in 0 until pixels.width) {
                    val color = pixels[x, y]
                    if (color.red - color.green > .25f && color.red - color.blue > .35f) terracotta = true
                    assertFalse("Yellow tint on $tab", color.green - color.blue > .35f)
                    if (tab == "Learn" && y < pixels.height / 12) {
                        val channels = listOf(color.red, color.green, color.blue)
                        assertTrue("Colored reflection at ($x, $y)", channels.max() - channels.min() < .04f)
                    }
                }
            }
            assertEquals(tab, tab == "Learn", terracotta)
        }
    }

    @Test fun dragCommitsOnceAndCancelKeepsOriginalScreen() {
        var current by mutableStateOf("Today")
        val commits = mutableListOf<String>()
        rule.setContent {
            Paper("Charcoal") {
                Island(current, false) {
                    current = it
                    commits.add(it)
                }
            }
        }
        val today = rule.onNodeWithText("Today")
        today.assertIsSelected().performTouchInput {
            down(center)
            moveTo(center + Offset(width * 1.5f, 0f))
            cancel()
        }
        today.assertIsSelected().performTouchInput {
            swipe(center, center + Offset(width * 3f, 0f), durationMillis = 320)
        }
        rule.onNodeWithText("Journal").assertIsSelected()
        rule.runOnIdle { assertEquals(listOf("Journal"), commits) }
        rule.onNodeWithText("Library").performClick().assertIsSelected()
    }

    @Test fun reducedMotionRetainsAllFiveTabTargets() {
        var current by mutableStateOf("Today")
        rule.setContent {
            Paper("Ivory") { Island(current, true) { current = it } }
        }
        tabs.keys.forEach { tab ->
            rule.onNodeWithText(tab).performClick().assertIsSelected()
        }
    }
}
