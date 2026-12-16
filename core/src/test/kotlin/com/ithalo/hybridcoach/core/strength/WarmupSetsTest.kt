package com.ithalo.hybridcoach.core.strength

import com.ithalo.hybridcoach.core.game.GameEngine
import com.ithalo.hybridcoach.core.game.GameFacts
import com.ithalo.hybridcoach.core.game.SessionFact
import com.ithalo.hybridcoach.core.game.SessionKind
import com.ithalo.hybridcoach.core.game.SetFact
import com.ithalo.hybridcoach.core.plan.PlanValidator
import com.ithalo.hybridcoach.core.plan.StrengthSessionDef
import com.ithalo.hybridcoach.core.plan.WarmupDef
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WarmupSetsTest {
    @Test
    fun `one set at half the load for 10 reps, rounded to the equipment`() {
        assertEquals(WarmupSet(40.0, 10), WarmupSets.single(80.0, "barra"))
        // On a bar it never goes under the empty bar.
        assertEquals(WarmupSet(20.0, 10), WarmupSets.single(30.0, "barra"))
        assertEquals(WarmupSet(10.0, 10), WarmupSets.single(22.0, "halteres"))
        assertEquals(WarmupSet(25.0, 10), WarmupSets.single(50.0, "máquina"))
    }

    @Test
    fun `too light for a lighter set gives none`() {
        assertNull(WarmupSets.single(20.0, "barra"))
        assertNull(WarmupSets.single(3.0, "halteres"))
    }

    @Test
    fun `first exercise of each muscle group, light or heavy`() {
        val ramps = WarmupSets.forSession(
            listOf(
                RampInput(1, "peitoral", 80.0, "6-8", "barra"),
                RampInput(2, "peitoral", 30.0, "8", "halteres"),
                RampInput(3, "dorsal", 50.0, "12", "cabo"),
                RampInput(4, "quadríceps", 100.0, "5", "barra"),
                RampInput(5, "abdômen", null, "30s", null),
            ),
        )
        assertEquals(setOf(1L, 3L, 4L), ramps.keys)
        assertEquals(listOf(WarmupSet(25.0, 10)), ramps[3L])
    }

    @Test
    fun `a muscle without a load on its first exercise is warmed on the next one`() {
        val ramps = WarmupSets.forSession(listOf(RampInput(1, "dorsal", null, "8", "barra fixa"), RampInput(2, "dorsal", 40.0, "10", "cabo")))
        assertEquals(setOf(2L), ramps.keys)
    }

    @Test
    fun `timed work and exercises without load or muscle get no ramp`() {
        val ramps = WarmupSets.forSession(
            listOf(RampInput(1, "abdômen", 10.0, "30s", "outro"), RampInput(2, null, 80.0, "5", "barra"), RampInput(3, "glúteos", 0.0, "5", "barra")),
        )
        assertTrue(ramps.isEmpty())
    }

    @Test
    fun `warm-up sets never reach the metrics because they are not logged as work`() {
        // The engine only sees logged sets; a session with its ramp shown but only work sets logged keeps the same numbers.
        val day = LocalDate.of(2026, 11, 23)
        val s = SessionFact(1, 1, day, SessionKind.STRENGTH, true, false, null)
        val work = listOf(SetFact(1, "supino", "Supino", 8, 80.0, false, day), SetFact(1, "supino", "Supino", 8, 80.0, false, day))
        val state = GameEngine.evaluate(GameFacts(listOf(s), work, emptyList(), emptyList(), 0, false, day))
        assertEquals(2, state.stats.totalSets)
        assertEquals(1280.0, state.stats.tonnageKg)
    }

    private fun plan(sessionExtra: String) = """
        {"schema_version": 1, "plan": {"name": "B", "start_date": "2026-11-23", "duration_weeks": 1},
         "weeks": [{"weeks": [1], "focus": "", "sessions": [
           {"day_of_week": "mon", "type": "strength", "title": "A" $sessionExtra,
            "exercises": [{"name": "Supino reto com barra", "sets": 3, "reps": "8", "rest_seconds": 90,
                           "alternatives": ["Supino com halteres", "Flexão de braço", "Crucifixo"]}]}]}]}
    """.trimIndent()

    @Test
    fun `importer reads the warmup and the alternatives, and works without them`() {
        val with = PlanValidator.validateText(plan(""", "warmup": {"type": "bike", "minutes": 5, "note": "leve"}"""))
        assertTrue(with.isValid, with.errors.joinToString())
        val s = with.document!!.weeks.single().sessions.single() as StrengthSessionDef
        assertEquals(WarmupDef("bike", 5, "leve"), s.warmup)
        assertEquals(listOf("Supino com halteres", "Flexão de braço"), s.exercises.single().alternatives)
        assertTrue(with.warnings.any { "alternativas" in it })

        val without = PlanValidator.validateText(plan(""))
        assertTrue(without.isValid)
        assertNull((without.document!!.weeks.single().sessions.single() as StrengthSessionDef).warmup)

        val odd = PlanValidator.validateText(plan(""", "warmup": {"type": "remo", "minutes": 8}"""))
        assertTrue(odd.isValid)
        assertEquals("other", (odd.document!!.weeks.single().sessions.single() as StrengthSessionDef).warmup!!.type)

        val bad = PlanValidator.validateText(plan(""", "warmup": {"type": "bike", "minutes": 90}"""))
        assertTrue(bad.isValid)
        assertNull((bad.document!!.weeks.single().sessions.single() as StrengthSessionDef).warmup)
    }
}
