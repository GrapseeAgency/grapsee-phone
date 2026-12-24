package com.grapsee.phone

import org.junit.Assert.*
import org.junit.Test
class LocalSpamScanTest {
    @Test fun matchesOnlyManuallyMarkedReviewableNumbersInsideWindow(){
        val now=100L*24*60*60*1000
        fun row(number:String,age:Long)=DisplayCall(number,"","","","","",timestampMillis=now-age)
        val rows=listOf(row("+12025550123",1),row("+1 (202) 555-0123",2),row("123;456",3),row("2025550198",4),row("+12025550123",31L*24*60*60*1000),row("+12025550123",-1))
        val result=scanLocalSpam(rows,setOf("+12025550123"),now)
        assertEquals(3,result.reviewed)
        assertEquals(2,result.matched)
        assertEquals(listOf("+12025550123"),result.numbers)
    }
}
