package com.grapsee.phone

import org.junit.Assert.*
import org.junit.Test

class PhoneRoutingTest {
    private val available=setOf("one","two")
    private val number="+15550102030"
    @Test fun explicitAndContactRulesBeatWorkAndDefault(){
        val state=PhoneRoutingState("one",true,"two",mapOf(number to "two"))
        val meta=ContactMeta(label="Work",preferredLineKey="one")
        assertEquals("two",resolveRouting(state,number,meta,available,"two").lineKey)
        assertNull(resolveRouting(state,number,meta,available,"").lineKey)
        assertEquals("one",resolveRouting(state,number,meta,available).lineKey)
        assertEquals("two",resolveRouting(state,number,meta.copy(preferredLineKey=""),available).lineKey)
    }
    @Test fun staleSpecificRuleRequiresReviewRatherThanFallback(){
        val state=PhoneRoutingState(defaultLineKey="one",workLineKey="two")
        assertNull(resolveRouting(state,number,ContactMeta(preferredLineKey="removed"),available).lineKey)
        assertNull(resolveRouting(state,number,null,available,"removed").lineKey)
        assertNull(resolveRouting(state,number,ContactMeta(label="Work"),setOf("one")).lineKey)
    }
    @Test fun rememberedPreferenceOnlyWhenEnabledAndAvailable(){
        val state=PhoneRoutingState(defaultLineKey="one",rememberPerContact=true)
        val remembered=state.rememberConfirmed(number,"two",available)
        assertEquals("two",resolveRouting(remembered,number,null,available).lineKey)
        assertEquals("one",resolveRouting(remembered.copy(rememberPerContact=false),number,null,available).lineKey)
        assertEquals(state,state.rememberConfirmed(number,"removed",available))
        assertTrue(remembered.reconcile(emptyList()).remembered.isEmpty())
        assertNull(resolveRouting(PhoneRoutingState(),number,null,available).lineKey)
    }
}
