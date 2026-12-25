package com.grapsee.phone

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class PhoneSettingsTest {
    @Test fun settingsIndexContainsEveryUniqueRoute(){
        val entries=phoneSettingsMatches("")
        assertEquals(15,entries.size)
        assertEquals(listOf("lines","forwarding","voicemail","wifi","spam-settings","blocked","recordings","sounds","accessibility","quick","about","advanced"),entries.take(12).map{it.key})
        assertEquals(entries.size,entries.map{it.key}.distinct().size)
        assertEquals(setOf("lines","forwarding","voicemail","wifi","spam-settings","blocked","recordings","sounds","accessibility","quick","about","advanced","permissions","privacy","appearance"),entries.map{it.key}.toSet())
    }
    @Test fun searchUsesActualTitleSummaryAndSection(){
        assertEquals(listOf("wifi"),phoneSettingsMatches(" wi-fi ").map{it.key})
        assertEquals(listOf("sounds"),phoneSettingsMatches("haptic").map{it.key})
        assertEquals(3,phoneSettingsMatches("SECURITY & SPAM").size)
        assertTrue(phoneSettingsMatches("not present").isEmpty())
    }

    @Test fun settingsPaletteMatchesMeasuredPaperWithoutChangingHomeOrDark(){
        val base=PhonePalette(Color(0xFFF6F5F0),Color(0xFFFCFBF7),Color(0xFFECE9E1),Color(0xFFDDD8CE),
            Color(0xFF171C29),Color(0xFF615C52),Color(0xFF255EE3),Color(0xFFE0E5EE),Color(0xFF4D5D77),Color(0xFFAD4843))
        assertEquals(Color(0xFFF8F7F3),measuredSettingsPalette(base,"settings",false).page)
        assertEquals(Color(0xFFF7F6F2),measuredSettingsPalette(base,"recordings",false).page)
        assertEquals(Color(0xFFFAF8F4),measuredSettingsPalette(base,"quick",false).page)
        assertEquals(Color(0xFFFDFBF7),measuredSettingsPalette(base,"quick",false).card)
        assertEquals(Color(0xFFF8F7F3),measuredSettingsPalette(base,"spam-settings",false).page)
        assertEquals(Color(0xFFFEFDF9),measuredSettingsPalette(base,"spam-settings",false).card)
        assertEquals(Color(0xFFFEFDF9),measuredSettingsPalette(base,"sounds",false).card)
        assertEquals(base,measuredSettingsPalette(base,"settings",true))
        assertEquals(Color(0xFFF6F5F0),base.page)
        val account=measuredAccountPalette(base,false)
        assertEquals(Color(0xFFFAF9F5),account.page)
        assertEquals(Color(0xFFFEFDF9),account.card)
        assertEquals(Color(0xFF2760ED),account.accent)
        assertEquals(base,measuredAccountPalette(base,true))
    }
}
