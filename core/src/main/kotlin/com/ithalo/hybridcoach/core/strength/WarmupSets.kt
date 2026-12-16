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
 * Warm-up set (T8, simplified on 2026-12-16): one light set before the first exercise of each muscle group in the
 * session, so a new group is warmed up when the workout moves to it. About half the work load for 10 reps, rounded to
 * what the equipment allows. Shown as a flame next to the hearts; never logged as work (out of "Série X de Y",
 * volume, records, progression and XP). Common practice, not a promise of preventing injuries.
 */
object WarmupSets {
    const val SHARE = 0.5
    const val REPS = 10
    const val REST_SECONDS = 45

    /** Empty barbell: nothing lighter makes sense on a bar. */
    const val BAR_KG = 20.0

    /** Step the load can move by: 2.5 kg on a bar (1.25 per side), 2 kg on dumbbells, 5 kg on machines and cables. */
    fun step(equipment: String?): Double = when (equipment) {
        "halteres", "kettlebell" -> 2.0
        "máquina", "cabo" -> 5.0
        else -> 2.5
    }

    /** The warm-up set for a work load, or null when the work is too light to have a lighter set. */
    fun single(workKg: Double, equipment: String?): WarmupSet? {
        val step = step(equipment)
        var load = floor(workKg * SHARE / step) * step
        if (equipment == "barra" || equipment == "barra W") load = maxOf(load, BAR_KG)
        return WarmupSet(load, REPS).takeIf { load > 0.0 && load < workKg }
    }

    /**
     * The warm-up of a session, by [RampInput.key]: the first exercise of each main muscle (in the order given, the
     * queue). Exercises without load, timed work or without a known muscle get none and do not take the muscle's turn.
     */
    fun forSession(exercises: List<RampInput>): Map<Long, List<WarmupSet>> {
        val seen = HashSet<String>()
        val out = LinkedHashMap<Long, List<WarmupSet>>()
        for (e in exercises) {
            val muscle = e.primaryMuscle ?: continue
            if (muscle in seen) continue
            val work = e.workKg ?: continue
            if (work <= 0.0 || TimedTarget.isTimed(e.target)) continue
            val set = single(work, e.equipment) ?: continue
            seen += muscle
            out[e.key] = listOf(set)
        }
        return out
    }
}
