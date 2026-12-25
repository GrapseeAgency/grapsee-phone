package com.grapsee.phone

import org.junit.Assert.*
import org.junit.Test
class DialRulesTest {
    @Test fun normalizes() { assertEquals("+12025550100", DialRules.normalize("+1 (202) 555-0100")); assertEquals("001", DialRules.normalize("001")) }
    @Test fun rejectsModifiers() { listOf("#21#", "*1", "+", "", "12+3", "1;2", "1,2","1/2","tel:12","12\n3","1".repeat(16)).forEach { assertNull(it,DialRules.normalize(it)) } }
    @Test fun localizedInternationalPasteHasOneExactReviewNumber() {
        val formats = listOf("+১\u202F(২০২) ৫৫৫-০১০০", "+١\u00A0٢٠٢ ٥٥٥ ٠١٠٠", "＋１ (２０２) ５５５-０１００", "+۱ ۲۰۲ ۵۵۵ ۰۱۰۰")
        formats.forEach { assertEquals(it, "+12025550100", DialRules.normalize(it)) }
        assertEquals("001", DialRules.normalize("০০১"))
        listOf("1\u202E23", "1\u200D23", "1⁄2", "1٢＋3", "1²2", "+১;২", "tel:+১", "＋+১২").forEach {
            assertNull(it, DialRules.normalize(it))
        }
        val saved = DialRules.saved(emptyList(), formats.first(), "Fictional line")!!
        assertEquals(listOf(SavedLine("+12025550100", "Updated")), DialRules.saved(saved, formats.last(), "Updated"))
    }
    @Test fun optionalInternationalTrunkMarkerRequiresExplicitCorrection() {
        val blocked = listOf("+1 (0) (202) 555-0142", "＋১ ( ٠ ) (২০২) ৫৫৫-০১৪২", "+1 (.０.) 202-555-0142")
        for (raw in blocked) {
            val draft = DialRules.inspect(raw)
            assertTrue(raw, draft.requiresInternationalFormat)
            assertNull(raw, draft.number)
            assertNull(raw, DialRules.normalize(raw))
            assertNull(raw, DialRules.saved(emptyList(), raw, "Fictional line"))
        }
        val corrected = DialRules.inspect("+1 (202) 555-0142")
        assertEquals("+12025550142", corrected.number)
        assertFalse(corrected.requiresInternationalFormat)
        assertEquals("+390612", DialRules.normalize("+39 (06) 12"))
        assertEquals("+390612", DialRules.normalize("+39 06 12"))
        assertEquals("012", DialRules.normalize("(0) 12"))
        assertFalse(DialRules.inspect("+1 (0) 2#").requiresInternationalFormat)
        assertNull(DialRules.normalize("+1 (0) 2#"))
    }
    @Test fun malformedGroupingNeverBecomesDialable() {
        listOf("(123", "123)", "1()23", "1((2))3", "(+1)23", "1( )23", "1(2(3)4)").forEach {
            assertNull(it, DialRules.normalize(it))
        }
        assertEquals("1234", DialRules.normalize("(12) (34)"))
    }
    @Test fun replacesAndSorts() { val a = DialRules.saved(emptyList(),"200"," B ")!!; val b=DialRules.saved(a,"100","A")!!; assertEquals(listOf("A","B"),b.map { it.name }); assertEquals(2,DialRules.saved(b,"2-00","C")!!.size) }
    @Test fun bounded() { val all=(1..50).map { SavedLine(it.toString(),"Line "+it) }; assertNull(DialRules.saved(all,"51","Full")); assertNotNull(DialRules.saved(all,"50","Replace")); assertNull(DialRules.saved(all,"1"," ")); assertNull(DialRules.saved(all,"1","bad\nlabel")) }
}
