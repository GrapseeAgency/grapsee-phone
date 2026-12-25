package com.grapsee.phone

import android.graphics.Bitmap
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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
        if(ui.onAllNodesWithTag("phone-menu-page").fetchSemanticsNodes().isEmpty()){
            ui.onNodeWithContentDescription("Phone menu").performClick()
            ui.onNodeWithTag("phone-menu-page").assertExists()
            ui.onAllNodes(isDialog()).assertCountEquals(0)
            capture("26-phone-menu")
        }
        ui.onNodeWithText(label).performScrollTo().performClick()
    }
    @Test fun captureRealNativeEmptyPages(){
        val dark=mutableStateOf(false)
        val scale=mutableStateOf(1f)
        val empty=EmptyLines()
        ui.setContent {
            val config=Configuration(LocalConfiguration.current).apply {
                uiMode=(uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if(dark.value)Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
                fontScale=scale.value
            }
            CompositionLocalProvider(LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density,scale.value)){
                PhoneTheme { PhoneHome(empty) { error("No telephone handoff in visual test") } }
            }
        }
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
        ui.onNodeWithContentDescription("Back").performClick()
        menu("Phone Settings")
        ui.onNodeWithText("Phone Settings").assertExists()
        capture("07-phone-settings")
        val settings=listOf(
            Triple("Call Recording","Call Recordings","08-call-recordings"),
            Triple("Call Forwarding & Waiting","Call Forwarding & Waiting","09-forwarding"),
            Triple("Quick Responses & Gestures","Quick Responses","10-quick-responses"),
            Triple("Sounds & Vibration","Sounds & Vibration","11-sounds"),
            Triple("Accessibility","Accessibility","12-accessibility"),
            Triple("Wi-Fi Calling","Wi-Fi Calling","13-wifi-calling"),
            Triple("Caller ID & Spam Protection","Caller ID & Spam","14-spam-settings")
        )
        settings.forEach{(row,title,name)->
            ui.onNodeWithText(row).performScrollTo().performClick()
            ui.onNodeWithText(title).assertExists()
            if(name=="10-quick-responses")ui.waitUntil(5000){ui.onAllNodesWithText("I'll call you right back.").fetchSemanticsNodes().isNotEmpty()}
            capture(name)
            ui.onNodeWithContentDescription("Back").performClick()
            ui.onNodeWithText("Phone Settings").assertExists()
        }
        ui.onNodeWithText("Blocked Numbers").performScrollTo().performClick()
        ui.onNodeWithText("Blocked Numbers").assertExists()
        capture("15-settings-blocked")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("SIM & Calling Line").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Calling line options").performClick()
        ui.onNodeWithText("SIM & Network").performScrollTo().performClick()
        ui.onNodeWithText("SIM & Network").assertExists()
        capture("16-sim-network")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Advanced / Diagnostics").performScrollTo().performClick()
        ui.onNodeWithText("Advanced Settings").assertExists()
        capture("17-advanced-settings")
        ui.onNodeWithText("SIP / Internet Calling Accounts").performScrollTo().performClick()
        ui.onNodeWithText("SIP & Internet Calling").assertExists()
        capture("18-sip-settings")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("About Grapsee Phone").performScrollTo().performClick()
        ui.onNodeWithText("About Grapsee Phone").assertExists()
        capture("19-about-phone")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Phone Settings").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phone-menu-page").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithContentDescription("Phone profile").performClick()
        ui.onNodeWithTag("phone-account-page").assertExists()
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        capture("20-account-light")
        ui.runOnIdle{dark.value=true}
        capture("21-account-dark")
        ui.runOnIdle{scale.value=1.8f}
        capture("22-account-dark-large-text")
        ui.onNodeWithTag("account-about").performScrollTo().assertExists()
        ui.runOnIdle{dark.value=false;scale.value=1f}
        ui.onNodeWithTag("account-my-card").performScrollTo().performClick()
        ui.onNodeWithTag("phone-my-card-page").assertExists()
        capture("23-local-my-card")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("account-permissions").performScrollTo().performClick()
        ui.onNodeWithTag("phone-permissions-page").assertExists()
        capture("24-phone-permissions")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("account-privacy").performScrollTo().performClick()
        ui.onNodeWithTag("phone-privacy-page").assertExists()
        capture("25-phone-privacy")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phone-account-page").assertExists()
    }
}
