package com.grapsee.phone

import org.junit.Assert.*
import org.junit.Test

class QuickReplyRulesTest {
    @Test fun optOutDisablesAllRepliesAndRestoresAnswerGesture() {
        val state=QuickReplyState(enabled=false,swipeUp=QuickSwipeUp.OpenReplies)
        assertTrue(state.choices(listOf("System template")).isEmpty())
        assertEquals(QuickSwipeUp.Answer,state.effectiveSwipe())
    }
    @Test fun templatesArePrivateEditableOrderedAndBounded() {
        val state=QuickReplyState(templates=listOf("First","Second"))
        val next=state.withTemplate(0,"  Changed  ")!!
        assertEquals(listOf("Changed","Second"),next.templates)
        assertEquals(listOf("Second","Changed"),next.moved(0,1).templates)
        assertEquals(listOf("Second"),next.removed(0).templates)
        assertNull(next.withTemplate(null,"Changed"))
        assertNull(next.withTemplate(null,""))
        assertNull(next.withTemplate(null,"line\nbreak"))
        assertNull(next.withTemplate(null,"x".repeat(161)))
        assertEquals(listOf("Changed","Second","Carrier reply"),next.choices(listOf("Carrier reply","Changed")))
        assertEquals(listOf("First","Second"),state.templates)
    }
    @Test fun swipeChoiceNeverSendsAndDefaultsToAnswer() {
        assertEquals(QuickSwipeUp.Answer,QuickReplyState().effectiveSwipe())
        assertEquals(QuickSwipeUp.OpenReplies,QuickReplyState(swipeUp=QuickSwipeUp.OpenReplies).effectiveSwipe())
    }
}
