package com.ithalo.hybridcoach.core.strength

import kotlin.math.floor

/** A ramp-up set before the work sets. Never logged as work: out of volume, effort, records, progression, XP. */
data class WarmupSet(val loadKg: Double, val reps: Int)

/** An exercise of the session as the ramp sees it: its main muscle, work load and target, and equipment. */
data class RampInput(
    val key: Long,
    val primaryMuscle: String?,
    val workKg: Double?,
    val target: String,
    val equipment: String?,
    /** Best estimated one-rep max known for the exercise (Epley), if any. */
    val estimatedMaxKg: Double? = null,
)

/**
 * Warm-up sets (T8), computed by the app and kept out of the plan's JSON. Only for the first exercise of each muscle
 * group in the session, and only when the work is heavy: about 72% or more of the estimated max, or sets of 8 reps
 * or fewer. A ramp of 2 or 3 sets (~45% x 8, ~65% x 5, ~82% x 3), rounded to what the equipment allows; short
 * rests (30 to 60 s). Common practice, not a promise of preventing injuries.
 */
object WarmupSets {
    const val HEAVY_SHARE = 0.72
    const val HEAVY_MAX_REPS = 8
    const val REST_SECONDS = 45
    private val STEPS = listOf(0.45 to 8, 0.65 to 5, 0.82 to 3)

    /** Empty barbell: nothing lighter makes sense on a bar. */
    const val BAR_KG = 20.0

    fun isHeavy(workKg: Double, target: String, estimatedMaxKg: Double?): Boolean {
        val reps = target.trim().substringBefore('-').trim().toIntOrNull()
        val byReps = reps != null && reps <= HEAVY_MAX_REPS
        val byLoad = estimatedMaxKg != null && estimatedMaxKg > 0 && workKg >= HEAVY_SHARE * estimatedMaxKg
        return byReps || byLoad
    }

    /** Step the load can move by: 2.5 kg on a bar (1.25 per side), 2 kg on dumbbells, 5 kg on machines and cables. */
    fun step(equipment: String?): Double = when (equipment) {
        "halteres", "kettlebell" -> 2.0
        "máquina", "cabo" -> 5.0
        else -> 2.5
    }

    /** The ramp for a work load; fewer than 2 distinct sets means no ramp (too light to be worth it). */
    fun ramp(workKg: Double, equipment: String?): List<WarmupSet> {
        val step = step(equipment)
        val bar = equipment == "barra" || equipment == "barra W"
        val sets = STEPS.map { (share, reps) ->
            var load = floor(workKg * share / step) * step
            if (bar) load = maxOf(load, BAR_KG)
            WarmupSet(load, reps)
        }
            .filter { it.loadKg > 0.0 && it.loadKg < workKg }
            .distinctBy { it.loadKg }
        return if (sets.size >= 2) sets else emptyList()
    }

    /**
     * The ramps of a session, by [RampInput.key]: the first exercise of each main muscle, when heavy. Exercises
     * without load, timed work or without a known muscle get none.
     */
    fun forSession(exercises: List<RampInput>): Map<Long, List<WarmupSet>> {
        val seen = HashSet<String>()
        val out = LinkedHashMap<Long, List<WarmupSet>>()
        for (e in exercises) {
            val muscle = e.primaryMuscle ?: continue
            if (!seen.add(muscle)) continue
            val work = e.workKg ?: continue
            if (work <= 0.0 || TimedTarget.isTimed(e.target)) continue
            if (!isHeavy(work, e.target, e.estimatedMaxKg)) continue
            ramp(work, e.equipment).takeIf { it.isNotEmpty() }?.let { out[e.key] = it }
        }
        return out
    }
}
