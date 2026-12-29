package com.wedledger.feature.stay

import org.junit.Assert.*
import org.junit.Test

class RoomsTest {
    @Test
    fun `ranges and single rooms`() {
        assertEquals(listOf("101", "102", "103", "201", "A1", "A2"), roomNumbers("101-103, 201, A1-A2"))
        assertEquals(listOf("08", "09", "10"), roomNumbers("08 – 10"))
        assertEquals(listOf("Suite 4"), roomNumbers("Suite 4"))
        assertEquals(listOf("7"), roomNumbers("7, 7"))
    }

    @Test
    fun `what can't be understood is refused, not guessed`() {
        assertNull(roomNumbers(""))
        assertNull(roomNumbers("110-101"))
        assertNull(roomNumbers("1-100000"))
        assertNull(roomNumbers("A1-B4"))
        assertNull(roomNumbers("the whole second floor please"))
    }
}
