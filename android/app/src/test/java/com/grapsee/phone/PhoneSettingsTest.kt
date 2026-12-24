package com.grapsee.phone

import org.junit.Assert.*
import org.junit.Test

class PhoneSettingsTest {
    @Test fun settingsIndexContainsEveryUniqueRoute(){
        val entries=phoneSettingsMatches("")
        assertEquals(12,entries.size)
        assertEquals(entries.size,entries.map{it.key}.distinct().size)
        assertEquals(setOf("lines","forwarding","voicemail","wifi","spam-settings","blocked","recordings","sounds","accessibility","quick","about","diagnostics"),entries.map{it.key}.toSet())
    }
    @Test fun searchUsesActualTitleSummaryAndSection(){
        assertEquals(listOf("wifi"),phoneSettingsMatches(" wi-fi ").map{it.key})
        assertEquals(listOf("sounds"),phoneSettingsMatches("haptic").map{it.key})
        assertEquals(3,phoneSettingsMatches("SECURITY & SPAM").size)
        assertTrue(phoneSettingsMatches("not present").isEmpty())
    }
}
