package com.grapsee.phone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember

/** Design-only launcher, absent from release. No Telecom, call-log, storage or contact access. */
class PhonePreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PhoneTheme {
                val store=remember { PreviewLines() }
                PhoneHome(store,preview=remember { fixture() }) { false }
            }
        }
    }
}
private class PreviewLines: Lines {
    private var memory=listOf(
        SavedLine("+12025550100","Baba"),SavedLine("+12025550101","Ma"),
        SavedLine("+12025550102","Sarah"),SavedLine("+12025550103","Marcus")
    )
    override fun read()=memory
    override fun write(lines:List<SavedLine>):Boolean { memory=lines;return true }
}
private fun fixture()=PhonePreview(listOf(
    DisplayCall("+12025550104","202-555-0104","Wed 11:39 AM","Example line","Yesterday","20",missed=true,actions=true),
    DisplayCall("+12025550105","+1 202-555-0105","Example region • Sun 1:39 PM","Example line","Older","+1",missed=true),
    DisplayCall("+12025550106","+1 202-555-0106","Example region • Sun 1:38 PM","Example line","Older","+1"),
    DisplayCall("+12025550100","Baba (2)","Example region • Sun 12:10 PM","Example line","Older","B",outgoing=true,contact=true),
    DisplayCall("+12025550107","+1 202-555-0107","Example spam • Sat 4:57 PM","Example line","Older","!",missed=true,spam=true)
))
