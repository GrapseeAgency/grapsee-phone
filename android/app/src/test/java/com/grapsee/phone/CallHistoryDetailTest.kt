package com.grapsee.phone

import org.junit.Assert.assertEquals
import org.junit.Test

/** Synthetic data confined to JVM tests; production screens use actual provider records. */
class CallHistoryDetailTest {
    @Test fun durationFormattingReflectsExactSeconds() {
        assertEquals("0s",formatCallDuration(0))
        assertEquals("2m 14s",formatCallDuration(134))
        assertEquals("1h 2m 3s",formatCallDuration(3723))
    }

    @Test fun exactNumberSelectionDoesNotGroupUnknownOrOtherNumbers() {
        val old=DisplayCall("2025550100","old","","","","",timestampMillis=1000,durationSeconds=10)
        val newest=old.copy(title="newest",timestampMillis=2000,durationSeconds=20)
        val other=old.copy(number="2025550101")
        val private=old.copy(number="")
        val calls=listOf(old,private,other,newest)
        assertEquals(listOf(newest,old),historyRowsFor("2025550100",calls))
        assertEquals(emptyList<DisplayCall>(),historyRowsFor("",calls))
        assertEquals(emptyList<DisplayCall>(),historyRowsFor("2025550100",null))
    }
}
