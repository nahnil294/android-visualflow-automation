package com.nahnil.visualflow.core.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DurationsTest {
    @Test
    fun parsesTheWaysPeopleTypeSeconds() {
        assertEquals(2_000L, parseSecondsToMs("2"))
        assertEquals(500L, parseSecondsToMs("0.5"))
        assertEquals(500L, parseSecondsToMs("0,5"))
        assertEquals(250L, parseSecondsToMs(".25"))
        assertEquals(1_000L, parseSecondsToMs("1."))
        assertEquals(3_000L, parseSecondsToMs("  3 "))
        assertEquals(125L, parseSecondsToMs("0.125"))
        assertEquals(1_001L, parseSecondsToMs("1.001"))
    }

    @Test
    fun rejectsEmptyZeroNegativeAndNonsense() {
        listOf("", " ", ".", "0", "0.000", "-1", "abc", "1e3", "1.2345", "1.2.3", "--1")
            .forEach { assertNull(parseSecondsToMs(it), "should reject '$it'") }
    }

    @Test
    fun rejectsAbsurdlyLongDurations() {
        assertEquals(86_400_000L, parseSecondsToMs("86400"))
        assertNull(parseSecondsToMs("86401"))
        assertNull(parseSecondsToMs("99999999999999999999"))
    }

    @Test
    fun formatIsShortAndRoundTrips() {
        assertEquals("0.5", formatMsAsSeconds(500L))
        assertEquals("2", formatMsAsSeconds(2_000L))
        assertEquals("1.25", formatMsAsSeconds(1_250L))
        assertEquals("0.125", formatMsAsSeconds(125L))
        assertEquals("1.01", formatMsAsSeconds(1_010L))
        assertEquals("60", formatMsAsSeconds(60_000L))
        listOf(1L, 99L, 500L, 1_001L, 1_010L, 7_250L, 3_600_000L).forEach {
            assertEquals(it, parseSecondsToMs(formatMsAsSeconds(it)))
        }
    }
}
