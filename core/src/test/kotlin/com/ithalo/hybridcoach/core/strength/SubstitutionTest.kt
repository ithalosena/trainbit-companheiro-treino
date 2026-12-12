package com.ithalo.hybridcoach.core.strength

import com.ithalo.hybridcoach.core.block.BlockSet
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SubstitutionTest {
    private val day = LocalDate.of(2026, 11, 20)

    private fun set(reps: Int, load: Double, timed: Boolean = false, failed: Boolean = false) =
        BlockSet("x", "X", 1, day, reps, load, failed, null, if (timed) "30s" else "12", timed)

    @Test
    fun `timed to reps takes the new exercise's last session`() {
        // Prancha lateral (0:20, cada lado, 30 s) swapped for Abdominal na máquina done before as 3 x 15 at 35 kg.
        val p = Substitution.prescribe(3, "20s", 30, listOf(set(15, 35.0), set(15, 35.0), set(12, 35.0)), "força")
        assertEquals(Prescription(3, "15", 35.0, Substitution.STRENGTH_REST, Prescription.Source.HISTORY), p)
    }

    @Test
    fun `reps to timed`() {
        val p = Substitution.prescribe(4, "8-10", 90, listOf(set(40, 0.0, timed = true), set(45, 0.0, timed = true)), "tempo")
        assertEquals("45s", p.reps)
        assertEquals(2, p.sets)
        assertNull(p.loadKg)
        assertEquals(Substitution.TIMED_REST, p.restSeconds)
    }

    @Test
    fun `timed to timed without history uses the catalog default`() {
        val p = Substitution.prescribe(3, "20s", 30, null, "tempo")
        assertEquals(Prescription(3, "30s", null, 30, Prescription.Source.CATALOG), p)
    }

    @Test
    fun `reps to reps without history keeps the plan's reps and rest`() {
        assertEquals(Prescription(4, "8-10", null, 120, Prescription.Source.CATALOG), Substitution.prescribe(4, "8-10", 120, emptyList(), "força"))
        // Timed original, rep exercise new: 10 reps and a strength rest.
        assertEquals(Prescription(3, "10", null, 90, Prescription.Source.CATALOG), Substitution.prescribe(3, "0:20", 30, null, "força"))
    }

    @Test
    fun `nothing known asks the reps and keeps the number of sets`() {
        val p = Substitution.prescribe(3, "20s", 30, null, null)
        assertNull(p.reps)
        assertEquals(3, p.sets)
        assertEquals(Prescription.Source.ASK, p.source)
    }

    @Test
    fun `the main set of the history is the heaviest one not failed`() {
        val p = Substitution.prescribe(3, "10", 60, listOf(set(10, 30.0), set(8, 32.5), set(4, 35.0, failed = true)), "força")
        assertEquals(32.5, p.loadKg)
        assertEquals("8", p.reps)
    }
}
