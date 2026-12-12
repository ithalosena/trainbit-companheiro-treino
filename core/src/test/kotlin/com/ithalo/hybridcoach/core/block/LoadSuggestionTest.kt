package com.ithalo.hybridcoach.core.block

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** T10: the load suggestion by effort, and that it is the same rule as the next block's start (T6b). */
class LoadSuggestionTest {
    private val rules = ProgressionRules()
    private val day = LocalDate.of(2026, 11, 23)

    private fun set(reps: Int, load: Double, rpe: Int? = null, failed: Boolean = false) =
        BlockSet("supino", "Supino", 1, day, reps, load, failed, rpe, "6-8")

    private fun suggest(vararg sessions: List<BlockSet>) = Progression.decide(sessions.toList(), "6-8", rules, consolidation = false)!!.loadKg

    @Test
    fun `effort 6 or less with the reps done goes up a step, 4 or less two steps`() {
        assertEquals(42.5, suggest(listOf(set(6, 40.0, rpe = 6), set(6, 40.0, rpe = 5))))
        assertEquals(45.0, suggest(listOf(set(6, 40.0, rpe = 4), set(6, 40.0, rpe = 4))))
        // Dumbbells go up by the small step.
        assertEquals(13.0, suggest(listOf(set(7, 12.0, rpe = 6))))
    }

    @Test
    fun `effort 7 or 8 keeps the load below the top, and goes up at the top of the range`() {
        assertEquals(40.0, suggest(listOf(set(6, 40.0, rpe = 8), set(7, 40.0, rpe = 7))))
        assertEquals(42.5, suggest(listOf(set(8, 40.0, rpe = 8), set(8, 40.0, rpe = 8))))
    }

    @Test
    fun `effort 9 keeps`() {
        assertEquals(40.0, suggest(listOf(set(8, 40.0, rpe = 9), set(8, 40.0, rpe = 9))))
    }

    @Test
    fun `effort 10 or reps not reached repeats, and twice in a row goes down`() {
        assertEquals(40.0, suggest(listOf(set(8, 40.0, rpe = 10))))
        assertEquals(40.0, suggest(listOf(set(5, 40.0, rpe = 8))))
        assertEquals(38.0, suggest(listOf(set(5, 40.0, rpe = 9)), listOf(set(8, 40.0, rpe = 10))))
    }

    @Test
    fun `no effort logged repeats the load`() {
        val d = Progression.decide(listOf(listOf(set(8, 40.0), set(8, 40.0))), "6-8", rules, consolidation = false)!!
        assertEquals(40.0, d.loadKg)
        assertEquals("sem esforço registrado: repete a carga", d.rule)
    }

    @Test
    fun `the main set is the heaviest one`() {
        // A light warm-up-like first set does not drive the suggestion.
        assertEquals(42.5, suggest(listOf(set(8, 20.0, rpe = 3), set(6, 40.0, rpe = 6))))
    }

    @Test
    fun `workout and block start use the same rule`() {
        val sessions = listOf(listOf(set(6, 40.0, rpe = 6)))
        val inWorkout = Progression.rule(Progression.result(sessions.last(), "6-8")!!, previousStruggled = false, rules, consolidation = false)
        assertEquals(Progression.decide(sessions, "6-8", rules, consolidation = false), inWorkout)
    }

    @Test
    fun `between sets`() {
        assertEquals(37.5, Progression.nextSet(40.0, 8, 10, false, "6-8", rules)!!.loadKg)
        assertEquals(37.5, Progression.nextSet(40.0, 4, 8, true, "6-8", rules)!!.loadKg)
        assertEquals(42.5, Progression.nextSet(40.0, 8, 6, false, "6-8", rules)!!.loadKg)
        assertEquals(40.0, Progression.nextSet(40.0, 8, 8, false, "6-8", rules)!!.loadKg)
        assertEquals(11.0, Progression.nextSet(12.0, 8, 10, false, "6-8", rules)!!.loadKg)
        assertNull(Progression.nextSet(40.0, 8, null, false, "6-8", rules))
    }
}
