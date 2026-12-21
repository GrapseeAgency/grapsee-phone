package com.grapsee.phone

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Uses a memory-only list and a spy that cannot open an intent. */
class PhoneHomeTest {
    @get:Rule val ui = createComposeRule()
    private class Memory : Lines {
        var entries = emptyList<SavedLine>()
        override fun read() = entries
        override fun write(lines: List<SavedLine>): Boolean { entries = lines; return true }
    }
    @Test fun confirmationIsRequiredAndCancellationKeepsDraft() {
        val opened = mutableListOf<String>()
        ui.setContent { MaterialTheme { PhoneHome(MemoryForTest) { opened.add(it); true } } }
        val field = ui.onNode(hasSetTextAction())
        val localizedDraft = "+১\u202F(২০২) ৫৫৫-০১০০"
        field.performTextReplacement(localizedDraft)
        ui.onNodeWithText("Continue to phone").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Number: plus, 1, 2, 0, 2, 5, 5, 5, 0, 1, 0, 0").assertExists()
        ui.runOnIdle { assertTrue(opened.isEmpty()) }
        ui.onNodeWithText("Cancel").performClick()
        field.assertTextContains(localizedDraft)
        ui.runOnIdle { assertTrue(opened.isEmpty()) }
        ui.onNodeWithText("Continue to phone").performScrollTo().performClick()
        ui.onNodeWithText("Open phone app").performClick()
        ui.runOnIdle { assertEquals(listOf("+12025550100"),opened) }
    }
    @Test fun happySaveRecallAndRemoveNeverHandOff() {
        val memory = Memory()
        ui.setContent { MaterialTheme { PhoneHome(memory) { error("unexpected handoff") } } }
        ui.onNode(hasSetTextAction()).performTextReplacement("2025550100")
        ui.onNodeWithText("Save number").performScrollTo().performClick()
        ui.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("Repair desk")
        ui.onNodeWithText("Save").performClick()
        ui.onNodeWithText("Saved").performClick()
        ui.onNodeWithText("Repair desk").assertExists()
        ui.onNodeWithText("Use number").performScrollTo().performClick()
        ui.onNode(hasSetTextAction()).assertTextContains("2025550100")
        ui.onNodeWithText("Saved").performClick()
        ui.onNodeWithText("Remove").performScrollTo().performClick()
        ui.onNode(hasText("Remove") and hasAnyAncestor(isDialog())).performClick()
        ui.onNodeWithText("No saved numbers yet").assertExists()
    }
    private val MemoryForTest = Memory()
}
