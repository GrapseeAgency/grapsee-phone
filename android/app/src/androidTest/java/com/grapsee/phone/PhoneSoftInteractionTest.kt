package com.grapsee.phone

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test

/** Exercises actual Home→Search→local contact detail→Back; test fixture stays in tests. */
class PhoneSoftInteractionTest {
    @get:Rule val ui=createComposeRule()
    @Test fun searchFilterAndQuerySurviveReturnWithoutUnexpectedRefocus(){
        val fixture=object:Lines {
            override fun read()=listOf(SavedLine("5550100","Fixture Contact"))
            override fun write(lines:List<SavedLine>)=error("No persistent mutation")
        }
        ui.setContent{PhoneTheme{PhoneHome(fixture){error("No call")}}}
        ui.onNodeWithContentDescription("Search contacts and call log").performClick()
        val field=ui.onNode(hasSetTextAction())
        field.performTextInput("Fixture")
        ui.onNodeWithText("Contacts (1)").performClick()
        ui.onNodeWithText("Fixture Contact").performScrollTo().performClick()
        ui.onNodeWithText("Contact Details").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        field.assertTextContains("Fixture").assertIsNotFocused()
        ui.onNodeWithText("Fixture Contact").assertExists()
        ui.onNodeWithText("Contacts (1)").assertIsSelected()
    }
}
