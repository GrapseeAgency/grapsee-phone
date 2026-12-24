package com.grapsee.phone

import org.junit.Assert.*
import org.junit.Test

class PhoneCallScreenTest {
    @Test fun connectedTimerUsesReportedTimestampOnly() {
        assertNull(formatConnectedTime(0,5000))
        assertNull(formatConnectedTime(6000,5000))
        assertEquals("00:00",formatConnectedTime(1000,1000))
        assertEquals("03:42",formatConnectedTime(1000,223000))
        assertEquals("1:02:03",formatConnectedTime(1000,3724000))
    }
}
