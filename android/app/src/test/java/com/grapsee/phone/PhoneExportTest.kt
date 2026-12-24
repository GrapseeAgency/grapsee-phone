package com.grapsee.phone

import android.provider.CallLog.Calls
import org.junit.Assert.*
import org.junit.Test

class PhoneExportTest {
    @Test fun csvOmitsNamesAndIdentifiersAndKeepsNumberAsText(){
        val visible=DisplayCall("+12025550123","Private name","metadata","Carrier","Today","P",timestampMillis=1000,durationSeconds=3,callType=Calls.INCOMING_TYPE)
        val hidden=visible.copy(number="",timestampMillis=2000,callType=Calls.MISSED_TYPE)
        val invalid=visible.copy(number="=malicious",timestampMillis=3000,durationSeconds=-3,callType=0)
        val csv=phoneHistoryCsv(listOf(visible,hidden,invalid))
        assertTrue(csv.contains("\"'+12025550123\",1970-01-01T00:00:01Z,incoming,3"))
        assertTrue(csv.contains("\r\n,1970-01-01T00:00:02Z,missed,3"))
        assertTrue(csv.contains("\r\n,1970-01-01T00:00:03Z,other,0"))
        assertFalse(csv.contains("Private name"));assertFalse(csv.contains("Carrier"));assertFalse(csv.contains("malicious"))
        assertEquals(201,phoneHistoryCsv(List(220){visible}).trimEnd().lines().size)
    }
    @Test fun settingsSummaryContainsOnlyAllowlistedPreferences(){
        val routing=PhoneRoutingState("account-secret",true,"work-secret",mapOf("+12025550123" to "remembered-secret"))
        val quick=QuickReplyState(true,listOf("private custom reply"),QuickSwipeUp.OpenReplies)
        val json=phoneSettingsJson(routing,PhoneInteractionState(largeDialpad=true),quick,true)
        assertTrue(json.contains("\"routingMode\":\"app_preference\""))
        assertTrue(json.contains("\"largeDialpad\":true"))
        assertTrue(json.contains("\"swipeUp\":\"OpenReplies\""))
        listOf("account-secret","work-secret","remembered-secret","+12025550123","private custom reply").forEach{assertFalse(json.contains(it))}
    }
}
