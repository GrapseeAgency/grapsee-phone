package com.grapsee.phone

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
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
    @Test fun voicemailAndSimAvailabilityNeverInventCarrierData() {
        ui.setContent { PhoneTheme { PhoneHome(Memory()) { error("No phone handoff") } } }
        ui.onNodeWithText("Voicemail").performClick()
        ui.onNodeWithText("Carrier Voicemail Status").assertExists()
        ui.onNodeWithText("Voicemail history unavailable").assertExists()
        ui.onNodeWithText("Unread").performClick()
        ui.onNodeWithText("Unread status unavailable").assertExists()
        ui.onNodeWithText("Carrier Voicemail Status").performClick()
        ui.onNodeWithText("Voicemail Detail").assertExists()
        ui.onNodeWithText("No transcript available").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phoneTab_0").performClick()
        ui.onNodeWithContentDescription("Phone menu").performClick()
        ui.onNodeWithText("SIM & Calling Line").performScrollTo().performClick()
        ui.onNodeWithText("SIM & Calling Line").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phone-menu-page").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phoneTab_2").performClick()
        ui.onNodeWithContentDescription("Continue to phone").assertIsNotEnabled()
    }
    @Test fun settingsRoutesAndNestedBackAreReachableWithoutHandoff() {
        ui.setContent { PhoneTheme { PhoneHome(Memory()) { error("No call expected") } } }
        ui.onNodeWithContentDescription("Phone menu").performClick()
        ui.onNodeWithTag("phone-menu-page").assertExists()
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        ui.onNodeWithText("Phone Settings").performScrollTo().performClick()
        ui.onNodeWithText("Call Recording").performScrollTo().performClick()
        ui.onNodeWithText("Call Recordings").assertExists()
        ui.onNodeWithText("No recordings created in Grapsee").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Wi-Fi Calling").performScrollTo().performClick()
        ui.onNodeWithText("Wi-Fi Calling").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Phone Settings").assertExists()
        ui.onNodeWithText("Advanced / Diagnostics").performScrollTo().performClick()
        ui.onNodeWithText("Advanced Settings").assertExists()
        ui.onNodeWithText("SIP / Internet Calling Accounts").performScrollTo().performClick()
        ui.onNodeWithText("SIP & Internet Calling").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Advanced Settings").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Phone Settings").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phone-menu-page").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phoneTab_0").assertExists()
    }
    @Test fun confirmationIsRequiredAndCancellationKeepsDraft() {
        val opened = mutableListOf<String>()
        ui.setContent { MaterialTheme { PhoneHome(MemoryForTest) {
            opened.add(it)
            opened.size == 2 // Reject, accept, reject. These requests never open an Intent.
        } } }
        ui.onNodeWithTag("phoneTab_2").performClick()
        val field = ui.onNode(hasSetTextAction())
        val localizedDraft = "+১\u202F(২০২) ৫৫৫-০১০০"
        field.performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()
        field.performTextReplacement("+১ (০) (২০২) ৫৫৫-০১০০")
        ui.onNodeWithText("Check the (0). Enter the international number exactly as it should be dialed.",
            useUnmergedTree = true).assertExists()
        ui.onNodeWithContentDescription("Continue to phone").assertIsNotEnabled()
        ui.onNodeWithContentDescription("Save number").assertIsNotEnabled()
        ui.runOnIdle { assertTrue(opened.isEmpty()) }

        field.performTextReplacement(localizedDraft)
        ui.onNodeWithContentDescription("Continue to phone").performScrollTo().performClick()
        field.assertIsNotFocused()
        ui.onNodeWithContentDescription("Number: plus, 1, 2, 0, 2, 5, 5, 5, 0, 1, 0, 0").assertExists()
        ui.runOnIdle { assertTrue(opened.isEmpty()) }
        ui.onNodeWithText("Cancel").performClick()
        field.assertIsFocused().assertTextContains(localizedDraft)
        assertPoliteStatus("Handoff canceled. Your number is still on the keypad.")
        ui.runOnIdle { assertTrue(opened.isEmpty()) }

        ui.onNodeWithText("Clear number").performScrollTo().performClick()
        assertPoliteStatus("Phone number cleared.")
        ui.onNodeWithContentDescription("Continue to phone").assertIsNotEnabled()
        ui.runOnIdle { assertTrue(opened.isEmpty()) }

        field.performScrollTo().performTextReplacement(localizedDraft)
        ui.onNodeWithText("Phone number cleared.").assertDoesNotExist()
        // Use the app keypad in touch mode so this review did not start in the system editor.
        ui.onNodeWithContentDescription("0").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Delete last character").performScrollTo().performClick()
        field.assertIsNotFocused()
        ui.onNodeWithContentDescription("Continue to phone").performScrollTo().performClick()
        ui.onNodeWithText("Cancel").performClick()
        field.assertIsNotFocused().assertTextContains(localizedDraft)
        ui.runOnIdle { assertTrue(opened.isEmpty()) }
        val unavailable = "No compatible phone app is available on this device."
        ui.onNodeWithContentDescription("Continue to phone").performScrollTo().performClick()
        ui.onNodeWithText("Open phone app").performClick()
        assertPoliteStatus(unavailable)
        field.assertTextContains(localizedDraft)
        ui.runOnIdle { assertEquals(listOf("+12025550100"),opened) }

        ui.onNodeWithContentDescription("Continue to phone").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(1, opened.size) } // No implicit retry.
        ui.onNodeWithText("Open phone app").performClick()
        ui.onNodeWithText(unavailable).assertDoesNotExist()
        field.assertTextContains(localizedDraft)
        ui.runOnIdle { assertEquals(listOf("+12025550100", "+12025550100"),opened) }

        ui.onNodeWithContentDescription("Continue to phone").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(2, opened.size) }
        ui.onNodeWithText("Open phone app").performClick()
        assertPoliteStatus(unavailable)
        field.assertTextContains(localizedDraft)
        ui.runOnIdle { assertEquals(List(3) { "+12025550100" },opened) }
    }
    @Test fun happySaveRecallAndRemoveNeverHandOff() {
        val memory = Memory()
        ui.setContent { MaterialTheme { PhoneHome(memory) { error("unexpected handoff") } } }
        ui.onNodeWithTag("phoneTab_2").performClick()
        ui.onNode(hasSetTextAction()).performTextReplacement("2025550100")
        ui.onNodeWithContentDescription("Save number").performScrollTo().performClick()
        ui.onNodeWithTag("phone-save-number-page").assertExists()
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        ui.onNodeWithTag("saved-number-name").performTextReplacement("Repair desk")
        ui.onNodeWithText("Save").performClick()
        ui.onNodeWithTag("phoneTab_1").performClick()
        ui.onNodeWithText("Repair desk").assertExists()
        ui.onNodeWithText("Repair desk").performTouchInput{longClick()}
        ui.onNodeWithText("Use number").performClick()
        ui.onNode(hasSetTextAction()).assertTextContains("2025550100")
        ui.onNodeWithTag("phoneTab_1").performClick()
        ui.onNodeWithText("Repair desk").performTouchInput{longClick()}
        ui.onNodeWithText("Remove saved contact").performClick()
        ui.onNode(hasText("Remove") and hasAnyAncestor(isDialog())).performClick()
        ui.waitUntil(5000){ui.onAllNodesWithText("No saved contacts yet").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("No saved contacts yet").assertExists()
    }
    @Test fun homeRequestsDefaultOnlyOnExplicitTap() {
        var requests=0
        ui.setContent { PhoneTheme { PhoneHome(Memory(),readiness=DialerReadiness(),
            requestRole={requests++}) { error("No call expected") } } }
        ui.onNodeWithText("Choose Grapsee as your phone app").assertExists()
        ui.onNodeWithText("Yesterday").assertDoesNotExist()
        ui.runOnIdle { assertEquals(0,requests) }
        ui.onNodeWithText("Set as default phone").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(1,requests) }
    }
    @Test fun roleHeldReviewDoesNotDialUntilConfirmed() {
        val calls=mutableListOf<String>()
        ui.setContent { PhoneTheme { PhoneHome(Memory(),
            readiness=DialerReadiness(true,true,true,true,false),
            directCall={ calls.add(it); true }) { error("No system handoff expected") } } }
        ui.onNodeWithTag("phoneTab_2").performClick()
        ui.onNode(hasSetTextAction()).performTextReplacement("+12025550100")
        ui.onNodeWithContentDescription("Review call").performScrollTo().performClick()
        ui.runOnIdle { assertTrue(calls.isEmpty()) }
        ui.onNodeWithText("Cancel").performClick()
        ui.runOnIdle { assertTrue(calls.isEmpty()) }
        ui.onNodeWithContentDescription("Review call").performScrollTo().performClick()
        ui.onNodeWithText("Call number").performClick()
        ui.runOnIdle { assertEquals(listOf("+12025550100"),calls) }
    }
    @Test fun freshHomeDisplaysOnlyProvidedHistory() {
        val history=mutableStateOf<List<DisplayCall>?>(null)
        ui.setContent { PhoneTheme { PhoneHome(Memory(),nativeCalls=history.value) { error("No call expected") } } }
        ui.onNodeWithText("Favorites").assertExists()
        ui.onNodeWithText("Yesterday").assertDoesNotExist()
        ui.onNodeWithText("+1 202-555-0138").assertDoesNotExist()
        ui.runOnIdle {
            history.value=listOf(DisplayCall("+12025550138","+1 202-555-0138","Incoming","",
                "Yesterday","+1"))
        }
        ui.onNodeWithText("+1 202-555-0138").assertExists()
        ui.runOnIdle { history.value=emptyList() }
        ui.onNodeWithText("+1 202-555-0138").assertDoesNotExist()
        ui.onNodeWithText("No recent calls").assertExists()
    }
    @Test fun deniedRoleShowsManualReviewWithoutGrantingAnything() {
        var retries=0
        var settings=0
        var help=0
        ui.setContent { PhoneTheme { PhoneHome(Memory(),readiness=DialerReadiness(),
            roleStatus=ROLE_NOT_GRANTED_MESSAGE,requestRole={retries++},
            requestRoleInfo={settings++},requestRoleHelp={help++}) { error("No call expected") } } }
        ui.onNodeWithText(ROLE_NOT_GRANTED_MESSAGE).assertExists()
        ui.onNodeWithText("Enable call history").assertDoesNotExist()
        ui.onNodeWithText("Enable calling").assertDoesNotExist()
        ui.runOnIdle { assertEquals(listOf(0,0,0),listOf(retries,settings,help)) }
        ui.onNodeWithText("Review app info").performScrollTo().performClick()
        ui.onNodeWithText("Android restricted-settings help").performScrollTo().performClick()
        ui.onNodeWithText("Try default-phone selection again").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(listOf(1,1,1),listOf(retries,settings,help)) }
    }
    @Test fun newKeypadLongPressAndServiceCodeGuard() {
        val opened=mutableListOf<String>()
        ui.setContent { PhoneTheme { PhoneHome(Memory()) {opened.add(it);true} } }
        ui.onNodeWithTag("phoneTab_2").performClick()
        ui.onNodeWithContentDescription("0").performScrollTo().performTouchInput { longClick() }
        ui.onNode(hasSetTextAction()).assertTextContains("+")
        ui.onNodeWithContentDescription("*").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Continue to phone").assertIsNotEnabled()
        ui.runOnIdle {assertTrue(opened.isEmpty())}
        ui.onNodeWithText("Clear number").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Continue to phone").assertIsNotEnabled()
    }
    @Test fun historyDetailAndFavoritesAreRealReachableScreens() {
        val history=mutableStateOf<List<DisplayCall>?>(listOf(DisplayCall("+12025550138","Test caller","Incoming","",
            "Yesterday","+1",timestampMillis=1720000000000L,durationSeconds=61,callType=1)))
        ui.setContent { PhoneTheme { PhoneHome(Memory(),nativeCalls=history.value) {error("No call expected")} } }
        ui.onNodeWithContentDescription("Call history for Test caller").performScrollTo().performClick()
        ui.onNodeWithText("Call History").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Favorites").performClick()
        ui.onNodeWithText("Favorites & Speed Dial").assertExists()
    }
    @Test fun nativeDirectoryAndRecentsRoutesUseRealLocalData() {
        val local=Memory().apply{entries=listOf(SavedLine("+12025550136","Local test contact"))}
        val rows=listOf(DisplayCall("+12025550136","Actual test history","Outgoing","",
            "Today","L",timestampMillis=1720000000000L,durationSeconds=72,callType=2))
        ui.setContent{PhoneTheme{PhoneHome(local,nativeCalls=rows){error("No call expected")}}}
        ui.onNodeWithTag("phoneTab_1").performClick()
        ui.onNodeWithText("Local test contact").performClick()
        ui.onNodeWithText("Contact Details").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phoneTab_0").performClick()
        ui.onNodeWithContentDescription("Search contacts and call log").performClick()
        ui.onNode(hasSetTextAction()).performTextReplacement("Local test")
        ui.onNodeWithText("Local test contact").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("See all").performScrollTo().performClick()
        ui.onNodeWithText("Recent Calls").assertExists()
    }
    @Test fun unavailableCallingAccountsRequireExplicitSystemRoute() {
        val calls=mutableListOf<String>()
        ui.setContent { PhoneTheme { PhoneHome(Memory(),
            readiness=DialerReadiness(true,true,true,true,false),linesUnavailable=true,
            directCall={calls.add(it);true}) { error("No handoff expected") } } }
        ui.onNodeWithTag("phoneTab_2").performClick()
        ui.onNode(hasSetTextAction()).performTextReplacement("+12025550100")
        ui.onNodeWithContentDescription("Review call").performScrollTo().performClick()
        ui.onNodeWithText("Call number").assertIsNotEnabled()
        ui.runOnIdle { assertTrue(calls.isEmpty()) }
        ui.onNodeWithContentDescription("Let Android choose").performClick()
        ui.onNodeWithText("Call number").performClick()
        ui.runOnIdle { assertEquals(listOf("+12025550100"),calls) }
    }
    @Test fun roleRevocationClosesCallReviewWithoutSubmission() {
        val readiness=mutableStateOf(DialerReadiness(true,true,true,true,false))
        val submitted=mutableListOf<String>()
        ui.setContent { PhoneTheme { PhoneHome(Memory(),readiness=readiness.value,
            directCall={submitted.add(it);true}) { error("No handoff expected") } } }
        ui.onNodeWithTag("phoneTab_2").performClick()
        ui.onNode(hasSetTextAction()).performTextReplacement("+12025550100")
        ui.onNodeWithContentDescription("Review call").performScrollTo().performClick()
        ui.onNodeWithText("Call number").assertIsEnabled()
        ui.runOnIdle { readiness.value=DialerReadiness() }
        ui.onNodeWithText("Call number").assertDoesNotExist()
        ui.onNode(hasSetTextAction()).assertTextContains("+12025550100")
        ui.runOnIdle { assertTrue(submitted.isEmpty()) }
    }
    @Test fun homeMyCardOpensRealLocalProfileEditor() {
        ui.setContent { PhoneTheme { PhoneHome(Memory()) { error("No call expected") } } }
        ui.onNodeWithContentDescription("Phone profile").performClick()
        ui.onNodeWithTag("phone-account-page").assertExists()
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        ui.onNodeWithTag("account-my-card").performClick()
        ui.onNodeWithTag("phone-my-card-page").assertExists()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithTag("phone-account-page").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phoneTab_0").assertExists()
    }
    @Test fun accountRoutesRemainFullPagesAndCallReturnStaysAvailable() {
        val active=mutableStateOf(false)
        var returned=0
        ui.setContent { PhoneTheme { PhoneHome(Memory(),returnToCall=if(active.value)({returned++})else null) {error("No call")}}}
        ui.onNodeWithContentDescription("Phone profile").performClick()
        ui.onNodeWithTag("phone-account-page").assertExists()
        ui.onNodeWithTag("phoneTab_0").assertDoesNotExist()
        ui.runOnIdle{active.value=true}
        ui.onNodeWithText("Return to call").performClick()
        ui.runOnIdle{assertEquals(1,returned)}
        ui.onNodeWithTag("phone-account-page").assertExists()
        ui.onNodeWithTag("account-general").performScrollTo().performClick()
        ui.onNodeWithText("Phone Settings").assertExists()
        ui.onNodeWithText("Quick Responses & Gestures").performScrollTo().performClick()
        ui.onNodeWithText("Quick Responses").assertExists()
        ui.waitUntil(5000){ui.onAllNodesWithText("I'll call you right back.").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Add Custom Response").performScrollTo().performClick()
        ui.onNodeWithTag("phoneWorkflowPage").assertExists()
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Quick Responses").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Phone Settings").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phone-account-page").assertExists()
        ui.onNodeWithTag("account-privacy").performScrollTo().performClick()
        ui.onNodeWithTag("phone-privacy-page").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phone-account-page").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phoneTab_0").assertExists()
    }
    private fun assertPoliteStatus(message: String) {
        val status = ui.onNode(hasText(message) and SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion),
            useUnmergedTree = true).fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, status.config[SemanticsProperties.LiveRegion])
    }
    private val MemoryForTest = Memory()
}
