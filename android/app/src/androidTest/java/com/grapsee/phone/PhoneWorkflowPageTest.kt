package com.grapsee.phone

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test

class PhoneWorkflowPageTest {
    @get:Rule val ui=createComposeRule()
    private val empty=object:Lines {
        override fun read():List<SavedLine> = emptyList()
        override fun write(lines:List<SavedLine>)=error("No mutation")
    }
    @Test fun advancedCapabilityUsesInlinePageAndReturnsToParent(){
        ui.setContent{PhoneTheme{PhoneHome(empty){error("No call")}}}
        ui.onNodeWithContentDescription("Phone menu").performClick()
        ui.onNodeWithText("Phone Settings").performScrollTo().performClick()
        ui.onNodeWithText("Advanced / Diagnostics").performScrollTo().performClick()
        ui.onNodeWithText("Assisted Dialing").performScrollTo().performClick()
        ui.onNodeWithTag("phoneWorkflowPage").assertExists()
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Advanced Settings").assertExists()
        ui.onNodeWithTag("phoneWorkflowPage").assertDoesNotExist()
    }
}
