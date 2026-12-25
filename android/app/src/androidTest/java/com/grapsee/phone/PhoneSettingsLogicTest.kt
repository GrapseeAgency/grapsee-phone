package com.grapsee.phone

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test

/** Uses the installed app's real local settings navigation, with no system role,
 * actual calls, personal records, provider mutations, or network access. */
class PhoneSettingsLogicTest {
    @get:Rule val ui=createComposeRule()
    private class EmptyLines:Lines {
        override fun read():List<SavedLine> = emptyList()
        override fun write(lines:List<SavedLine>)=error("No saved-number mutation")
    }
    @Test fun capabilityDetailsDoNotPretendToBeSettings(){
        ui.setContent { PhoneTheme { PhoneHome(EmptyLines()) { error("No telephone handoff") } } }
        ui.onNodeWithContentDescription("Phone menu").performClick()
        ui.onNodeWithText("Phone Settings").performScrollTo().performClick()
        ui.onNodeWithText("Advanced / Diagnostics").performScrollTo().performClick()
        ui.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)).assertCountEquals(0)
        ui.onNodeWithText("Assisted Dialing").performScrollTo().performClick()
        ui.onNodeWithText("Grapsee requires an exact reviewed number.",substring=true).assertExists()
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Call Quality Diagnostics").performScrollTo().performClick()
        ui.onNodeWithText("Local phone diagnostics").performClick()
        ui.onNodeWithText("PHONE ROLE & AVAILABILITY").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("SIP / Internet Calling Accounts").performScrollTo().performClick()
        ui.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)).assertCountEquals(0)
        ui.onNodeWithText("SIP account availability").performScrollTo().performClick()
        ui.onNodeWithText("This app does not yet implement a SIP client",substring=true).assertExists()
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        ui.onNodeWithContentDescription("Back").performClick()
    }
}
