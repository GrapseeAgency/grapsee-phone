package com.grapsee.phone

import android.provider.CallLog.Calls
import org.junit.Assert.*
import org.junit.Test

class PhoneVoicemailTest {
    @Test fun voicemailOnlyFromExplicitProviderType() {
        val call=DisplayCall("", "Unknown", "", "", "Today","?",callType=Calls.MISSED_TYPE)
        assertNull(voicemailEntries(null))
        assertEquals(emptyList<DisplayCall>(),voicemailEntries(listOf(call)))
        val voicemail=call.copy(callType=Calls.VOICEMAIL_TYPE)
        assertEquals(listOf(voicemail),voicemailEntries(listOf(call,voicemail)))
    }
}
