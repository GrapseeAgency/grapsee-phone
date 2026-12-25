package com.grapsee.phone
import org.junit.Assert.*
import org.junit.Test

class PhoneSoftEntryTest {
    @Test fun entranceMotionIsRestrictedToStaticRoutes(){
        listOf("tool:menu","tool:appearance","tool:account-info","tool:about").forEach{assertTrue(softEntryRoute(it))}
        listOf("home","keypad","save-number","contacts","contact-detail","history-detail","search","recents","favorites","tool:settings","tool:account","tool:my-card","tool:permissions","tool:privacy","tool:voicemail","tool:blocked","tool:safety","dial","active-call")
            .forEach{assertFalse(softEntryRoute(it))}
    }
}
