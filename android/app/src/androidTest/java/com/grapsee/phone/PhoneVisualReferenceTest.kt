package com.grapsee.phone

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Native empty-state reference capture. No call, SMS, role request, real contacts,
 * mailbox query or blocklist mutation. Run only on a disposable hosted emulator. */
@OptIn(ExperimentalTestApi::class)
class PhoneVisualReferenceTest {
    @get:Rule val ui=createComposeRule()
    private class EmptyLines:Lines {
        override fun read():List<SavedLine> = emptyList()
        override fun write(lines:List<SavedLine>)=error("Read-only visual test")
    }
    private fun capture(name:String) {
        ui.waitForIdle()
        val bitmap=ui.onRoot().captureToImage().asAndroidBitmap()
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val dir=File(context.cacheDir,"phone-visual").apply{mkdirs()}
        File(dir,"$name.png").outputStream().use{check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}
    }
    private fun menu(label:String){
        ui.onNodeWithContentDescription("Phone menu").performClick()
        ui.onNodeWithText(label).performScrollTo().performClick()
    }
    @Test fun captureRealNativeEmptyPages(){
        ui.setContent { PhoneTheme { PhoneHome(EmptyLines()) { error("No telephone handoff in visual test") } } }
        ui.onNodeWithTag("phoneTab_0").assertExists()
        capture("01-home-empty")
        ui.onNodeWithText("Voicemail").performClick()
        ui.onNodeWithTag("voicemailInbox").assertExists()
        capture("02-voicemail-inbox-empty")
        ui.onNodeWithText("Carrier Voicemail Status").performClick()
        ui.onNodeWithTag("voicemailDetail").assertExists()
        capture("03-voicemail-detail-unavailable")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phoneTab_0").performClick()
        menu("SIM & Calling Line")
        ui.onNodeWithText("SIM & Calling Line").assertExists()
        capture("04-calling-lines-empty")
        ui.onNodeWithContentDescription("Back").performClick()
        menu("Blocked Numbers")
        ui.onNodeWithText("Blocked Numbers").assertExists()
        ui.waitUntil(5000){ui.onAllNodesWithText("System blocklist unavailable").fetchSemanticsNodes().isNotEmpty()}
        capture("05-blocked-numbers-unavailable")
        ui.onNodeWithContentDescription("Back").performClick()
        menu("Caller ID & Spam")
        ui.onNodeWithText("Caller ID & Spam").assertExists()
        ui.waitUntil(5000){ui.onAllNodesWithText("No locally flagged numbers or available provider flags").fetchSemanticsNodes().isNotEmpty()}
        capture("06-caller-safety-empty")
    }
}
