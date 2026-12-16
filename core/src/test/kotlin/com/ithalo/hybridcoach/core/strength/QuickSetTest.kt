package com.ithalo.hybridcoach.core.strength

import com.ithalo.hybridcoach.core.strength.CoachLines.NextSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QuickSetTest {
    @Test
    fun `reps follow the target and the load the same order as the player`() {
        assertEquals(QuickSet.Values(8, 42.5), QuickSet.values("6-8", null, 42.5, 40.0, 30.0))
        assertEquals(QuickSet.Values(10, 40.0), QuickSet.values("10", null, null, 40.0, 30.0))
        assertEquals(QuickSet.Values(10, 30.0), QuickSet.values("10", null, null, null, 30.0))
    }

    @Test
    fun `without a load or a rep target nothing is logged`() {
        assertNull(QuickSet.values("10", null, null, null, null))
        assertNull(QuickSet.values("AMRAP", null, 20.0, null, null))
    }

    @Test
    fun `timed work logs the running stopwatch or the target, at 0 kg by default`() {
        assertEquals(QuickSet.Values(75, 0.0), QuickSet.values("1min", 75, null, null, null))
        assertEquals(QuickSet.Values(60, 0.0), QuickSet.values("1min", null, null, null, null))
        assertEquals(QuickSet.Values(60, 0.0), QuickSet.values("1min", 0, null, null, null))
    }

    @Test
    fun `notification line is short`() {
        assertEquals("Supino reto · série 2/4 · 8 × 40 kg", QuickSet.line(NextSet("Supino reto", 2, 4, "8", 40.0)))
        assertEquals("Remada · série 1/3 · 8-10 × 22,5 kg", QuickSet.line(NextSet("Remada", 1, 3, "8-10", 22.5)))
        assertEquals("Prancha · série 1/3 · 1 minuto", QuickSet.line(NextSet("Prancha", 1, 3, "1min", 0.0)))
        assertEquals("Barra fixa · série 3/3 · 6", QuickSet.line(NextSet("Barra fixa", 3, 3, "6", null)))
    }
}
