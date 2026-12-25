package com.grapsee.phone

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Runs only in the explicitly disposable CI emulator. Normal launcher and
 * storage-read path, no fake handoff UI, calls, permission requests, personal
 * data, account links, setting changes or profile writes. */
@OptIn(ExperimentalTestApi::class)
class PhoneNormalVisualAcceptanceTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private val prefix:String
        get()=InstrumentationRegistry.getArguments().getString("capturePrefix","normal-light")
            .takeIf{it in setOf("normal-light","normal-dark-large")} ?: error("Unknown capture prefix")

    private fun capture(name:String){
        ui.waitForIdle()
        val bitmap=ui.onRoot().captureToImage().asAndroidBitmap()
        val directory=File(ui.activity.cacheDir,"phone-visual").apply{mkdirs()}
        File(directory,"$prefix-$name.png").outputStream().use{
            check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
        }
    }

    @Test fun accountMenuSettingsAndEditorAreNormalLauncherPages(){
        ui.onNodeWithContentDescription("Phone profile").assertExists().performClick()
        ui.onNodeWithTag("phone-account-page").assertExists()
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        ui.waitUntil(10000){
            ui.onAllNodesWithTag("account-my-card").fetchSemanticsNodes()
                .singleOrNull()?.config?.contains(SemanticsProperties.Disabled)==false
        }
        capture("account")
        ui.onNodeWithTag("account-my-card").performScrollTo().performClick()
        ui.onNodeWithTag("phone-my-card-page").assertExists()
        capture("my-card")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("phone-account-page").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithContentDescription("Phone menu").performClick()
        ui.onNodeWithTag("phone-menu-page").assertExists()
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        capture("menu")
        ui.onNodeWithTag("menu-settings").performScrollTo().performClick()
        ui.onNodeWithText("Phone Settings").assertExists()
        capture("settings")
        ui.onNodeWithText("Quick Responses & Gestures").performScrollTo().performClick()
        ui.waitUntil(10000){
            ui.onAllNodesWithText("I'll call you right back.").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Add Custom Response").performScrollTo().performClick()
        ui.onNodeWithTag("phoneWorkflowPage").assertExists()
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        capture("reply-editor")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Quick Responses").assertExists()
    }
}
