package com.grapsee.phone

import android.media.ToneGenerator
import org.junit.Assert.*
import org.junit.Test

class PhoneInteractionTest {
    @Test fun initialPreferencesAreNonAutomatic(){
        val state=PhoneInteractionState()
        assertFalse(state.keypadTones)
        assertFalse(state.holdToAnswer)
        assertFalse(state.largeDialpad)
        assertEquals(PhoneHaptic.SOFT,state.haptic)
    }
    @Test fun localAccessibilityPreferencesAreIndependent(){
        val state=PhoneInteractionState(holdToAnswer=true,largeDialpad=true,haptic=PhoneHaptic.OFF)
        assertTrue(state.holdToAnswer)
        assertTrue(state.largeDialpad)
        assertFalse(state.keypadTones)
        assertEquals(PhoneHaptic.OFF,state.haptic)
    }
    @Test fun localToneMappingAcceptsOnlyStandardDialpadCharacters(){
        val keys="0123456789*#".map{it.toString()}
        assertEquals(12,keys.mapNotNull(::localKeypadTone).distinct().size)
        assertEquals(ToneGenerator.TONE_DTMF_S,localKeypadTone("*"))
        assertEquals(ToneGenerator.TONE_DTMF_P,localKeypadTone("#"))
        assertNull(localKeypadTone("+"));assertNull(localKeypadTone("12"));assertNull(localKeypadTone(""))
    }
}
