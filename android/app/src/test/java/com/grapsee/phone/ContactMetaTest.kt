package com.grapsee.phone

import org.junit.Assert.*
import org.junit.Test

class ContactMetaTest {
    @Test fun normalizesOnlyReviewableSecondaryNumbers() {
        assertEquals("+12025550123",ContactMeta(secondaryNumber="+1 (202) 555-0123").validated()?.secondaryNumber)
        assertNull(ContactMeta(secondaryNumber="+44 (0) 1234").validated())
        assertNull(ContactMeta(secondaryNumber="123;456").validated())
        assertNull(ContactMeta(secondaryNumber="*123#").validated())
    }
    @Test fun rejectsInvalidMetadataAndDates() {
        assertNotNull(ContactMeta(birthday="2000-02-29",email="example@example.invalid").validated())
        assertNull(ContactMeta(birthday="2001-02-29").validated())
        assertNull(ContactMeta(birthday="2000-2-9").validated())
        assertNull(ContactMeta(email="person@example.invalid?subject=oops").validated())
        assertNull(ContactMeta(group="bad\nlabel").validated())
        assertNull(LocalPhoneProfile(name="a\u202Eb").validated())
    }
}
