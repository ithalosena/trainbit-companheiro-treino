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
    fun `ramp rounds to the bar and to the plates`() {
        // 80 kg on a bar, rounded down: 36 -> 35, 52 -> 50, 65.6 -> 65.
        assertEquals(listOf(WarmupSet(35.0, 8), WarmupSet(50.0, 5), WarmupSet(65.0, 3)), WarmupSets.ramp(80.0, "barra"))
        // 40 kg on a bar: the first sets fall to the empty bar and merge.
        assertEquals(listOf(WarmupSet(20.0, 8), WarmupSet(25.0, 5), WarmupSet(32.5, 3)), WarmupSets.ramp(40.0, "barra"))
        // Dumbbells move by 2 kg.
        assertEquals(listOf(WarmupSet(8.0, 8), WarmupSet(14.0, 5), WarmupSet(18.0, 3)), WarmupSets.ramp(22.0, "halteres"))
    }

    @Test
    fun `too light for a ramp gives none`() {
        assertEquals(emptyList(), WarmupSets.ramp(22.5, "barra"))
        assertEquals(emptyList(), WarmupSets.ramp(4.0, "halteres"))
    }

    @Test
    fun `heavy by reps or by share of the max`() {
        assertTrue(WarmupSets.isHeavy(60.0, "5", null))
        assertTrue(WarmupSets.isHeavy(60.0, "6-8", null))
        assertTrue(!WarmupSets.isHeavy(60.0, "12", null))
        assertTrue(WarmupSets.isHeavy(60.0, "10", 80.0))
        assertTrue(!WarmupSets.isHeavy(40.0, "12", 80.0))
    }

    @Test
    fun `only the first exercise of each muscle group, and only heavy ones`() {
        val ramps = WarmupSets.forSession(
            listOf(
                RampInput(1, "peitoral", 80.0, "6-8", "barra"),
                RampInput(2, "peitoral", 30.0, "8", "halteres"),
                RampInput(3, "dorsal", 50.0, "12", "cabo"),
                RampInput(4, "quadríceps", 100.0, "5", "barra"),
                RampInput(5, "abdômen", null, "30s", null),
            ),
        )
        assertEquals(setOf(1L, 4L), ramps.keys)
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
