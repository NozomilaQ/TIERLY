package com.nozomilaq.tierly

import org.junit.Assert.assertEquals
import org.junit.Test

class BoardDropLogicTest {
    @Test fun emptyRowStartsAtZero() = assertEquals(0, insertionIndexForDrop(emptyList(), 40f, 40f))
    @Test fun dropBeforeNearestCardInsertsBefore() = assertEquals(0, insertionIndexForDrop(listOf(50f to 50f), 20f, 50f))
    @Test fun dropAfterNearestCardInsertsAfter() = assertEquals(1, insertionIndexForDrop(listOf(50f to 50f), 80f, 50f))
    @Test fun nearestCardUsesBothAxes() {
        assertEquals(2, insertionIndexForDrop(listOf(40f to 30f, 40f to 120f), 70f, 120f))
    }
    @Test fun insertionWorksAcrossSeveralCards() {
        assertEquals(2, insertionIndexForDrop(listOf(30f to 40f, 90f to 40f, 150f to 40f), 110f, 40f))
    }
}
