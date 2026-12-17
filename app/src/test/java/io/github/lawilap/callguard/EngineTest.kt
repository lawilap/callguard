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
        assertFalse(decide("4085551234", false, null, emptyList(), c).block)
        assertTrue(decide("4085551234", false, spam, emptyList(), c).block)
        // below threshold: rings, but the reason still carries the count
        decide("4085551234", false, spam.copy(reports = 1), emptyList(), c).let {
            assertFalse(it.block); assertEquals("1 FCC complaint", it.reason)
        }
        assertFalse(decide("4085551234", false, spam, emptyList(), c.copy(blockSpam = false)).block)
        // user's lists beat the database, and allow beats block
        assertFalse(decide("4085551234", true, spam, listOf(Rule("4085551234", true), Rule("408*", false)), c).block)
        assertTrue(decide("4085559999", false, null, listOf(Rule("408555*", false)), c).block)
        assertFalse(decide("4085559999", false, null, listOf(Rule("408556*", false)), c).block)
        assertTrue(decide("4085551234", true, null, emptyList(), c).block)
        assertFalse(decide("", false, null, emptyList(), c).block)
        assertTrue(decide("", false, null, emptyList(), c.copy(blockHidden = true)).block)
        val n = c.copy(blockNeighbor = true, myNumber = "(408) 555-0000")
        assertTrue(decide("4085551234", false, null, emptyList(), n).block)
        assertFalse(decide("4085561234", false, null, emptyList(), n).block)
    }

    @Test fun parsesFcc() {
        assertEquals(
            8007332767L to SpamInfo(43, "2026-01-21", "Live Voice"),
            parseFccLine("\"800-733-2767\",\"43\",\"2026-01-21T00:00:00.000\",\"Live Voice\""),
        )
        assertNull(parseFccLine("\"caller_id_number\",\"n\",\"last\",\"kind\""))
        assertNull(parseFccLine("\"555-555-5555\",\"37\",\"2026-11-04T00:00:00.000\",\"\""))
        assertNull(parseFccLine("\"000-000-0000\",\"33\",\"2026-10-30T00:00:00.000\",\"\""))
        assertNull(parseFccLine("\"\",\"174312\",\"9999-01-01T00:00:00.000\",\"\""))
    }
}
