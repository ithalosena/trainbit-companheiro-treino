package com.ithalo.hybridcoach.core.strength

import com.ithalo.hybridcoach.core.block.BlockSet

/** What a substitute exercise will be done as. [reps] null: unknown, the app asks "Quantas repetições?". */
data class Prescription(val sets: Int, val reps: String?, val loadKg: Double?, val restSeconds: Int, val source: Source) {
    enum class Source { HISTORY, CATALOG, ASK }
}

/**
 * The prescription of an exercise swapped in during the workout (T12). Nothing of the replaced exercise's type
 * carries over (timer, "cada lado", target, record); it comes, in order, from:
 * 1. the last time the user did the new exercise (sets, reps or time of the main set, its load);
 * 2. the catalog default for its kind ("tempo" 30 s, "cardio" one 10 min block, "força" the original reps when they
 *    were reps, else 10);
 * 3. nothing known: the original number of sets and the reps asked to the user.
 */
object Substitution {
    const val TIMED_REST = 30
    const val STRENGTH_REST = 90

    fun prescribe(originalSets: Int, originalReps: String, originalRest: Int, lastSession: List<BlockSet>?, catalogKind: String?): Prescription {
        val originalTimed = TimedTarget.isTimed(originalReps)
        val history = lastSession.orEmpty()
        if (history.isNotEmpty()) {
            val timed = history.any { it.timed }
            val main = if (timed) history.maxBy { it.reps } else history.filter { !it.failed }.ifEmpty { history }.maxWith(compareBy({ it.loadKg }, { it.reps }))
            return Prescription(
                sets = history.size,
                reps = if (timed) "${main.reps}s" else main.reps.toString(),
                loadKg = main.loadKg.takeIf { it > 0.0 },
                restSeconds = rest(timed, originalTimed, originalRest),
                source = Prescription.Source.HISTORY,
            )
        }
        return when (catalogKind) {
            "tempo" -> Prescription(originalSets, "30s", null, TIMED_REST, Prescription.Source.CATALOG)
            "cardio" -> Prescription(1, "10min", null, TIMED_REST, Prescription.Source.CATALOG)
            "força" -> Prescription(
                originalSets,
                if (originalTimed) "10" else originalReps,
                null,
                rest(timed = false, originalTimed = originalTimed, originalRest = originalRest),
                Prescription.Source.CATALOG,
            )
            else -> Prescription(originalSets, null, null, if (originalTimed) STRENGTH_REST else originalRest, Prescription.Source.ASK)
        }
    }

    /** Rest of the new exercise: a short one for timed work; the original's when both are rep work. */
    private fun rest(timed: Boolean, originalTimed: Boolean, originalRest: Int): Int = when {
        timed -> TIMED_REST
        originalTimed -> STRENGTH_REST
        else -> originalRest
    }
}
