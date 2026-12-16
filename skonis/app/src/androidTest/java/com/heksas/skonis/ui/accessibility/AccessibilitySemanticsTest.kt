package com.heksas.skonis

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.heksas.skonis.ui.theme.SkonisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Run on a phone/emulator; these assert actionable semantics, not only visible strings. */
class AccessibilitySemanticsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun removeActionNamesItsDishAndRemainsClickable() {
        var removed = false
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val label = context.getString(R.string.a11y_action_subject, context.getString(R.string.remove), "Soup")
        compose.setContent { SkonisTheme {
            BistroTextButton(onClick = { removed = true }) { ContextualActionText(R.string.remove, "Soup") }
        } }
        compose.onNodeWithContentDescription(label).assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(true, removed) }
    }

    @Test fun listProvidesTheCorrectActionForSameNameBranchesWithoutAMap() {
        val a = RestaurantUi("a", "Cafe", 54.0, 25.0, "First Street", true)
        val b = RestaurantUi("b", "Cafe", 54.1, 25.1, "Second Street", true)
        var selected: String? = null
        compose.setContent { SkonisTheme { AccessibleRestaurantList(listOf(a, b), emptyList(), onSelect = { selected = it.id }) } }
        compose.onNodeWithText("Second Street").assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals("b", selected) }
    }

    @Test fun activeFilterExposesItsStateWithoutDependingOnColour() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent { SkonisTheme { BistroFilterControl("Places", true, {}) } }
        compose.onNodeWithText("Places").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
            context.getString(R.string.a11y_filter_active)))
    }
    @Test fun navigationKeepsFourSeparateSlotsAcrossOfflineOnlineAndRemount() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val online = mutableStateOf(true)
        val mounted = mutableStateOf(true)
        compose.setContent { SkonisTheme {
            Box(Modifier.width(360.dp)) {
                if (mounted.value) CompositionLocalProvider(LocalExploreEnabled provides online.value) {
                    HomeBottomBar(HomeTab.DIARY, {}, {})
                }
            }
        } }
        fun assertSlots() {
            val nodes = HomeTab.entries.map { tab -> compose.onNodeWithContentDescription(context.getString(tab.label)) }
            val bounds = nodes.map { it.assertExists().fetchSemanticsNode().boundsInRoot }
            assertTrue("All four tabs need nonzero width", bounds.all { it.width > 0 })
            assertTrue("Tabs must not overlap", bounds.zipWithNext().all { (left, right) -> left.right <= right.left + 1f })
            assertEquals("Tab widths must stay equal", bounds.first().width, bounds.last().width, 1f)
            if (online.value) nodes.last().assertIsEnabled() else nodes.last().assertIsNotEnabled()
        }
        assertSlots()
        repeat(2) {
            compose.runOnIdle { online.value = false }
            assertSlots()
            compose.runOnIdle { mounted.value = false }
            compose.waitForIdle()
            compose.runOnIdle { online.value = true; mounted.value = true }
            assertSlots()
        }
    }
}
