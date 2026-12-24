package com.grapsee.phone

import android.provider.CallLog.Calls
import org.junit.Assert.*
import org.junit.Test

class PhoneRecentSearchTest {
    private fun row(type:Int, time:Long) = DisplayCall("2025550100","Fictional test","","","Today","F",timestampMillis=time,callType=type)

    @Test fun realTypesDetermineRecentsFilters() {
        val missed=row(Calls.MISSED_TYPE,4)
        val outgoing=row(Calls.OUTGOING_TYPE,2)
        val incoming=row(Calls.INCOMING_TYPE,3)
        val rejected=row(Calls.REJECTED_TYPE,1)
        val rows=listOf(outgoing,incoming,rejected,missed)
        assertEquals(listOf(missed,incoming,outgoing,rejected),recentRows(rows,RecentFilter.All))
        assertEquals(listOf(missed),recentRows(rows,RecentFilter.Missed))
        assertEquals(listOf(outgoing),recentRows(rows,RecentFilter.Outgoing))
        assertEquals(listOf(incoming),recentRows(rows,RecentFilter.Incoming))
        assertTrue(recentRows(rows,RecentFilter.Spam).isEmpty())
        assertTrue(recentRows(rows,RecentFilter.Recorded).isEmpty())
        assertTrue(recentRows(null,RecentFilter.All).isEmpty())
    }

    @Test fun textAndNumberSearchUsesActualValues() {
        assertTrue(phoneSearchMatches("fiction","Fictional test"))
        assertTrue(phoneSearchMatches("২০২","2025550100"))
        assertTrue(phoneSearchMatches("555-01","2025550100"))
        assertFalse(phoneSearchMatches("","Fictional test"))
        assertFalse(phoneSearchMatches("other","Fictional test","2025550100"))
    }
}
