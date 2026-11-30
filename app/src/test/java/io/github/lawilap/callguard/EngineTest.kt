package io.github.lawilap.callguard

import org.junit.Assert.*
import org.junit.Test

class EngineTest {
    private val c = Config()
    private val spam = SpamInfo(5, "2026-10-01", "Prerecorded Voice")

    @Test fun normalizes() {
        assertEquals("4085551234", normalize("+1 (408) 555-1234"))
        assertEquals("4085551234", normalize("408-555-1234"))
        assertEquals("442071234567", normalize("+44 20 7123 4567"))
        assertEquals("", normalize(null))
    }

    @Test fun decides() {
        assertFalse(decide("4085551234", false, null, c).block)
        assertTrue(decide("4085551234", false, spam, c).block)
        // below threshold: rings, but the reason still carries the count
        decide("4085551234", false, spam.copy(reports = 1), c).let {
            assertFalse(it.block); assertEquals("1 FCC complaint", it.reason)
        }
        assertFalse(decide("4085551234", false, spam, c.copy(blockSpam = false)).block)
        assertTrue(decide("4085551234", true, null, c).block)
        assertFalse(decide("", false, null, c).block)
        assertTrue(decide("", false, null, c.copy(blockHidden = true)).block)
    }
}
