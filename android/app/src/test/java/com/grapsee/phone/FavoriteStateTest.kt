package com.grapsee.phone

import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteStateTest {
    @Test fun reconcileKeepsChosenOrderAndPrunesDeletedNumbers() {
        val a=SavedLine("2025550100","A")
        val b=SavedLine("2025550101","B")
        val state=FavoriteState(listOf(b.number,a.number,b.number,"2025550102"),
            mapOf(1 to a.number,2 to b.number,3 to "2025550102",9 to a.number))
        assertEquals(FavoriteState(listOf(b.number,a.number),mapOf(2 to b.number,9 to a.number)),state.reconcile(listOf(a,b)))
        assertEquals(FavoriteState(listOf(a.number),mapOf(9 to a.number)),state.reconcile(listOf(a)))
    }
    @Test fun unchosenSavedContactDoesNotSilentlyBecomeFavorite() {
        val state=FavoriteState()
        assertEquals(state,state.reconcile(listOf(SavedLine("2025550100","Saved"))))
    }
}
