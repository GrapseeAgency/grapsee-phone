package com.grapsee.phone

import org.junit.Assert.*
import org.junit.Test
class DialRulesTest {
    @Test fun normalizes() { assertEquals("+12025550100", DialRules.normalize("+1 (202) 555-0100")); assertEquals("001", DialRules.normalize("001")) }
    @Test fun rejectsModifiers() { listOf("#21#", "*1", "+", "", "12+3", "1;2", "1,2","１２３","1/2","tel:12","12\n3","1".repeat(16)).forEach { assertNull(it,DialRules.normalize(it)) } }
    @Test fun replacesAndSorts() { val a = DialRules.saved(emptyList(),"200"," B ")!!; val b=DialRules.saved(a,"100","A")!!; assertEquals(listOf("A","B"),b.map { it.name }); assertEquals(2,DialRules.saved(b,"2-00","C")!!.size) }
    @Test fun bounded() { val all=(1..50).map { SavedLine(it.toString(),"Line "+it) }; assertNull(DialRules.saved(all,"51","Full")); assertNotNull(DialRules.saved(all,"50","Replace")); assertNull(DialRules.saved(all,"1"," ")); assertNull(DialRules.saved(all,"1","bad\nlabel")) }
}
