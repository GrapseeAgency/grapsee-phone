package com.grapsee.phone

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneSimNetworkTest {
    @Test fun onlyAppPreferenceAndActualSuppliedLabelAreReported(){
        assertEquals("App preference · Ask every time",simNetworkDefaultLabel(PhoneRoutingState(),emptyMap()))
        assertEquals("App preference · Test line",simNetworkDefaultLabel(PhoneRoutingState(defaultLineKey="line"),mapOf("line" to "Test line")))
    }
    @Test fun missingAccountNeverBecomesAnInventedDefault(){
        assertEquals("App preference unavailable · Review line",simNetworkDefaultLabel(PhoneRoutingState(defaultLineKey="removed"),mapOf("other" to "Other line")))
    }
}
