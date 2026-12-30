package com.ithalo.hybridcoach.core.run

import kotlin.math.roundToInt

/**
 * Moving pace over the last [windowSeconds] of active time.
 *
 * Preferred source: the GPS Doppler speed of each precise fix ([addSpeed]), averaged over the window with the
 * highest and lowest reading left out. It does not depend on positions, so GPS wander does not show up as speed;
 * it is what sports watches use.
 * Fallback (no speed from the device, or the treadmill): the least-squares slope of total distance over time
 * ([add]) over a longer window (at least [FALLBACK_WINDOW_SECONDS]), since positions are much noisier than speed.
 * Returns null until half the window has data or when the runner is practically stopped.
 */
class PaceSmoother(private val windowSeconds: Int) {
    private val fallbackSeconds = maxOf(windowSeconds, FALLBACK_WINDOW_SECONDS)
    private val samples = ArrayDeque<Pair<Long, Double>>()
    private val speeds = ArrayDeque<Pair<Long, Double>>()

    fun add(activeMs: Long, distanceM: Double) {
        samples.addLast(activeMs to distanceM)
        prune(activeMs)
    }

    /** A trustworthy Doppler speed (m/s) at [activeMs]. */
    fun addSpeed(activeMs: Long, metersPerSecond: Double) {
        speeds.addLast(activeMs to metersPerSecond)
        prune(activeMs)
    }

    private fun prune(nowMs: Long) {
        while (samples.isNotEmpty() && samples.first().first < nowMs - fallbackSeconds * 1000L) samples.removeFirst()
        while (speeds.isNotEmpty() && speeds.first().first < nowMs - windowSeconds * 1000L) speeds.removeFirst()
    }

    fun clear() {
        samples.clear()
        speeds.clear()
    }

    /**
     * Seconds per km. With [sinceMs], only samples from then on count (the pace alerts judge the current block
     * alone, without the end of the previous one in the window).
     */
    fun pace(sinceMs: Long = Long.MIN_VALUE): Int? {
        val s = speeds.filter { it.first >= sinceMs }
        val d = samples.filter { it.first >= sinceMs }
        return (speedMps(s, d) ?: slopeMps(d))?.let(::toPace)
    }

    private fun covers(list: List<Pair<Long, Double>>, seconds: Int): Boolean =
        list.size >= 3 && (list.last().first - list.first().first) / 1000.0 >= seconds / 2.0

    private fun speedMps(speeds: List<Pair<Long, Double>>, samples: List<Pair<Long, Double>>): Double? {
        if (!covers(speeds, windowSeconds)) return null
        // Speed readings stop when the GPS stops giving them: stale ones do not stand for the present.
        if (samples.isNotEmpty() && samples.last().first - speeds.last().first > windowSeconds * 1000L / 2) return null
        val sorted = speeds.map { it.second }.sorted()
        val kept = if (sorted.size >= 5) sorted.subList(1, sorted.size - 1) else sorted
        return kept.average()
    }

    private fun slopeMps(samples: List<Pair<Long, Double>>): Double? {
        if (!covers(samples, fallbackSeconds)) return null
        val meanT = samples.sumOf { it.first } / samples.size.toDouble()
        val meanD = samples.sumOf { it.second } / samples.size
        var num = 0.0
        var den = 0.0
        for ((t, d) in samples) {
            num += (t - meanT) * (d - meanD)
            den += (t - meanT) * (t - meanT)
        }
        if (den == 0.0) return null
        return num / den * 1000
    }

    private fun toPace(metersPerSecond: Double): Int? {
        if (metersPerSecond <= 0) return null
        val pace = 1000 / metersPerSecond
        return if (pace > STOPPED_PACE) null else pace.roundToInt()
    }

    companion object {
        /** Slower than 20 min/km is treated as stopped (no pace, no alerts). */
        const val STOPPED_PACE = 1200

        /** Window of the position-based fallback. */
        const val FALLBACK_WINDOW_SECONDS = 30
    }
}
