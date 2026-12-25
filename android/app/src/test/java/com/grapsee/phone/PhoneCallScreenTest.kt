package com.grapsee.phone

import org.junit.Assert.*
import org.junit.Test

class PhoneCallScreenTest {
    @Test fun pendingAccountSelectionAndActiveLegOutrankHeldConference() {
        fun score(state:Int,conference:Boolean=false)=displayCallPriority(state,conference)
        val selected=score(android.telecom.Call.STATE_SELECT_PHONE_ACCOUNT)
        val active=score(android.telecom.Call.STATE_ACTIVE)
        val held=score(android.telecom.Call.STATE_HOLDING,true)
        assertTrue(score(android.telecom.Call.STATE_RINGING)<selected)
        assertTrue(selected<active)
        assertTrue(active<held)
        assertTrue(score(android.telecom.Call.STATE_ACTIVE,true)<active)
        assertTrue(score(android.telecom.Call.STATE_DIALING)<held)
    }

    @Test fun connectedTimerUsesReportedTimestampOnly() {
        assertNull(formatConnectedTime(0,5000))
        assertNull(formatConnectedTime(6000,5000))
        assertEquals("00:00",formatConnectedTime(1000,1000))
        assertEquals("03:42",formatConnectedTime(1000,223000))
        assertEquals("1:02:03",formatConnectedTime(1000,3724000))
    }
    @Test fun referenceGeometryAt390DpAndAccessibleCompactLayout() {
        val reference=callLayoutSpec(390f,795f,1f)
        assertEquals(48f,reference.top,0.01f)
        assertEquals(190f,reference.heroHeight,0.01f)
        assertEquals(24f,reference.avatarShift,0.01f)
        assertEquals(194f,reference.incomingGap,0.01f)
        assertEquals(56f,reference.controlSize,0.01f)
        assertEquals(58f,reference.endSize,0.01f)
        val compact=callLayoutSpec(320f,570f,1.4f)
        assertTrue(compact.controlSize>=52f)
        assertTrue(compact.endSize>=52f)
        assertEquals(48f,compact.incomingGap,0.01f)
        assertTrue(compact.conferenceControlsGap>=12f)
    }
}
