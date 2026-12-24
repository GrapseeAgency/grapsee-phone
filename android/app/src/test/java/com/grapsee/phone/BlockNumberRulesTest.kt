package com.grapsee.phone

import org.junit.Assert.*
import org.junit.Test
class BlockNumberRulesTest {
    @Test fun ordinaryNumbersOnly(){
        assertEquals("+12025550123",BlockNumberRules.normalized("+1 (202) 555-0123"))
        assertNull(BlockNumberRules.normalized("+44 (0) 1234"))
        assertNull(BlockNumberRules.normalized("123;456"))
        assertNull(BlockNumberRules.normalized("*123#"))
        assertNull(BlockNumberRules.normalized("private"))
        assertNull(BlockNumberRules.normalized(""))
    }
}
