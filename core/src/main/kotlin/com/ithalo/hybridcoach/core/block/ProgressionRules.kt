package com.ithalo.hybridcoach.core.block

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The progression rules, with defaults in app/src/main/assets/progression_rules.json and every number adjustable in
 * Ajustes. They are common heuristics, not a prescription.
 */
@Serializable
data class ProgressionRules(
    /** Smallest step for loads of [heavyFromKg] or more (barbells, machines), and below it (dumbbells). */
    @SerialName("increment_kg") val incrementKg: Double = 2.5,
    @SerialName("small_increment_kg") val smallIncrementKg: Double = 1.0,
    @SerialName("heavy_from_kg") val heavyFromKg: Double = 20.0,
    /** Double progression: every set at the top of the range with mean effort up to this goes up one step. */
    @SerialName("max_rpe_to_increase") val maxRpeToIncrease: Double = 8.0,
    /** Two or more failed sets in each of the last two sessions: the load drops this much. */
    @SerialName("reduce_after_failures_pct") val reduceAfterFailuresPct: Int = 5,
    /** Most the weekly running volume should grow. There is no single number that fits everyone; 10% is a common default. */
    @SerialName("max_weekly_run_increase_pct") val maxWeeklyRunIncreasePct: Int = 10,
    /** Below this adherence, or after [longPauseDays] without training, the next block consolidates. */
    @SerialName("min_adherence_pct") val minAdherencePct: Int = 60,
    @SerialName("long_pause_days") val longPauseDays: Int = 14,
    /** Most of the accessories (not the main exercises) the next block may swap. */
    @SerialName("max_accessory_swap_pct") val maxAccessorySwapPct: Int = 33,
    /** A planned load this much above the suggested start needs a justification. */
    @SerialName("load_jump_warn_pct") val loadJumpWarnPct: Int = 10,
    /** Effort bands of the load rule: up to [easyRpe] with the reps done goes up a step, up to [veryEasyRpe] two. */
    @SerialName("easy_rpe") val easyRpe: Int = 6,
    @SerialName("very_easy_rpe") val veryEasyRpe: Int = 4,
    /** After a set at effort 10 (or failed), the next set is suggested this much lighter (at least one step). */
    @SerialName("next_set_drop_pct") val nextSetDropPct: Int = 5,
) {
    fun toJson(): String = JSON.encodeToString(serializer(), this)

    companion object {
        private val JSON = Json { encodeDefaults = true; ignoreUnknownKeys = true; prettyPrint = true }

        fun fromJson(text: String): ProgressionRules = JSON.decodeFromString(serializer(), text)
    }
}

/** What the double progression decided for one exercise. */
data class LoadDecision(val loadKg: Double, val rule: String)

object Progression {
    private val RANGE = Regex("^(\\d+)(?:\\s*[-–]\\s*(\\d+))?$")

    /** Top of a rep range ("6-8" -> 8, "10" -> 10); null for "AMRAP", "30s"... */
    fun topReps(target: String): Int? = RANGE.matchEntire(target.trim())?.let { (it.groupValues[2].ifEmpty { it.groupValues[1] }).toInt() }

    /** Bottom of a rep range ("6-8" -> 6, "10" -> 10): the reps the plan asks for at least. */
    fun minReps(target: String): Int? = RANGE.matchEntire(target.trim())?.groupValues?.get(1)?.toInt()

    fun roundTo(value: Double, step: Double): Double = floor(value / step + 0.5) * step

    /** One session of an exercise as the rule reads it: its main (heaviest) load and how the session went. */
    data class SessionResult(
        val workingKg: Double,
        /** Mean effort of the sets that have one; null when none was logged. */
        val effort: Double?,
        val reachedMin: Boolean,
        val atTop: Boolean,
        /** Failed 2+ sets, failed or fell short in the main set, or effort 10 in it. */
        val struggled: Boolean,
    )

    /** Reads one session's sets (timed ones left out); null when nothing has a load. */
    fun result(sets: List<BlockSet>, target: String): SessionResult? {
        val work = sets.filter { !it.timed }
        if (work.isEmpty()) return null
        val working = work.maxOf { it.loadKg }
        if (working <= 0.0) return null
        val main = work.last { it.loadKg == working }
        val min = minReps(target)
        val top = topReps(target)
        val rpes = work.mapNotNull { it.rpe }
        return SessionResult(
            workingKg = working,
            effort = if (rpes.isEmpty()) null else rpes.average(),
            reachedMin = min != null && work.none { it.failed } && work.all { it.reps >= min },
            atTop = top != null && work.none { it.failed } && work.all { it.reps >= top },
            struggled = work.count { it.failed } >= 2 || main.failed || (min != null && main.reps < min) || (main.rpe ?: 0) >= 10,
        )
    }

    /**
     * THE load rule, shared by the next block's start (T6b, [decide]) and the suggestion in the workout (T10), so
     * they never disagree. From the last session, and whether the one before also struggled:
     * - struggled (failed, short of the reps, or effort 10): repeat; twice in a row: down [ProgressionRules.reduceAfterFailuresPct];
     * - no effort logged: repeat;
     * - effort up to [ProgressionRules.easyRpe] with the reps done: up a step (two up to [ProgressionRules.veryEasyRpe]);
     * - every set at the top of the range with effort up to [ProgressionRules.maxRpeToIncrease]: up a step (double progression);
     * - otherwise (effort 7-8 below the top, or 9): keep the load and go for more reps.
     * In a [consolidation] block nothing goes up.
     */
    fun rule(last: SessionResult, previousStruggled: Boolean, rules: ProgressionRules, consolidation: Boolean): LoadDecision {
        val working = last.workingKg
        val step = if (working >= rules.heavyFromKg) rules.incrementKg else rules.smallIncrementKg
        if (last.struggled) {
            if (previousStruggled) {
                val reduced = roundTo(working * (1 - rules.reduceAfterFailuresPct / 100.0), 0.5)
                return LoadDecision(reduced, "falhou ou esforço máximo em duas sessões seguidas: -${rules.reduceAfterFailuresPct}%")
            }
            return LoadDecision(working, "falhou ou esforço máximo: repete a carga")
        }
        val effort = last.effort ?: return LoadDecision(working, "sem esforço registrado: repete a carga")
        if (consolidation) return LoadDecision(working, "bloco de consolidação: mantém")
        if (last.reachedMin && effort <= rules.easyRpe) {
            val steps = if (effort <= rules.veryEasyRpe) 2 else 1
            return LoadDecision(working + step * steps, "esforço ${fmt(effort)} com as repetições feitas: +${fmt(step * steps)} kg")
        }
        if (last.atTop && effort <= rules.maxRpeToIncrease) {
            return LoadDecision(working + step, "todas as séries no topo da faixa: +${fmt(step)} kg")
        }
        return LoadDecision(working, if (effort >= 9) "esforço ${fmt(effort)}: mantém" else "esforço ${fmt(effort)}: mantém a carga e busca mais repetições")
    }

    /** The load rule for an exercise from its sessions, oldest first (each the list of its sets). */
    fun decide(sessions: List<List<BlockSet>>, target: String, rules: ProgressionRules, consolidation: Boolean): LoadDecision? {
        val last = sessions.lastOrNull()?.let { result(it, target) } ?: return null
        val previous = sessions.getOrNull(sessions.size - 2)?.let { result(it, target) }
        return rule(last, previous?.struggled == true, rules, consolidation)
    }

    /**
     * Between sets of the workout: after a set at effort 10 (or failed) the next is [ProgressionRules.nextSetDropPct]
     * lighter, at least one step; after an easy one with the reps done, a step up; otherwise the same load.
     * Null without effort (nothing to suggest).
     */
    fun nextSet(loadKg: Double, reps: Int, rpe: Int?, failed: Boolean, target: String, rules: ProgressionRules): LoadDecision? {
        if (rpe == null || loadKg <= 0.0) return null
        val step = if (loadKg >= rules.heavyFromKg) rules.incrementKg else rules.smallIncrementKg
        val min = minReps(target)
        return when {
            failed || rpe >= 10 -> {
                val dropped = roundTo(loadKg * (1 - rules.nextSetDropPct / 100.0), step).coerceAtMost(loadKg - step).coerceAtLeast(0.0)
                LoadDecision(dropped, "esforço máximo: baixar a carga")
            }
            rpe <= rules.easyRpe && (min == null || reps >= min) -> LoadDecision(loadKg + step, "esforço $rpe: dá para subir")
            else -> LoadDecision(loadKg, "esforço $rpe: manter")
        }
    }

    /** Estimated one-rep max (Epley): load x (1 + reps / 30). */
    fun epley(loadKg: Double, reps: Int): Double = if (reps <= 1) loadKg else loadKg * (1 + reps / 30.0)

    fun fmt(v: Double): String = if (v == v.roundToInt().toDouble()) v.roundToInt().toString() else String.format(java.util.Locale.ROOT, "%.1f", v)
}
