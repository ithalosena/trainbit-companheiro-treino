package com.ithalo.hybridcoach.core.strength

import java.util.Locale

/**
 * A set logged without the player screen: from a button on a notification (phone or watch) and, later, from the
 * watch app. The values are the ones the player would have prefilled; when it cannot tell them, the set is not
 * logged and the athlete is asked to open the app.
 */
object QuickSet {
    data class Values(val reps: Int, val loadKg: Double)

    /**
     * [target] is the prescription ("8", "6-8", "8min"); [stopwatchSeconds] the running stopwatch of a timed
     * exercise. The load follows the player: last set of this exercise today, then the planned load (already
     * lightened after a comeback), then the last load ever used; timed work without any of those is 0 kg.
     */
    fun values(
        target: String,
        stopwatchSeconds: Int?,
        lastSetLoad: Double?,
        plannedLoad: Double?,
        historyLoad: Double?,
    ): Values? {
        val timed = TimedTarget.seconds(target)
        val reps = if (timed != null) stopwatchSeconds?.takeIf { it > 0 } ?: timed else SessionProgress.defaultReps(target)
        val load = lastSetLoad ?: plannedLoad ?: historyLoad ?: if (timed != null) 0.0 else null
        if (reps == null || load == null) return null
        return Values(reps, load)
    }

    /** Short line for a notification: "Supino reto · série 2/4 · 8 × 40 kg" (time instead of reps for timed work). */
    fun line(next: CoachLines.NextSet): String {
        val timed = TimedTarget.seconds(next.target)
        val work = when {
            timed != null -> CoachLines.duration(timed)
            next.target.isBlank() -> null
            else -> next.target.trim()
        }
        val load = next.loadKg?.takeIf { it > 0 }?.let(::kg)
        val what = when {
            work != null && load != null && timed == null -> "$work × $load"
            work != null && load != null -> "$work · $load"
            else -> work ?: load
        }
        return listOfNotNull(next.exercise, "série ${next.setNumber}/${next.totalSets}", what).joinToString(" · ")
    }

    private fun kg(v: Double): String =
        (if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.forLanguageTag("pt-BR"), "%.1f", v)) + " kg"
}
