package com.ithalo.hybridcoach.core.run

import com.ithalo.hybridcoach.core.plan.PaceRange
import kotlin.math.roundToInt

/** User-adjustable coaching parameters (defaults from the spec). */
data class RunSettings(
    val smoothingSeconds: Int = 15,
    val toleranceSecPerKm: Int = 5,
    val minAlertIntervalSeconds: Int = 30,
    val outOfRangeSeconds: Int = 5,
    val onPaceMinIntervalSeconds: Int = 60,
)

enum class PaceAdvice { SPEED_UP, SLOW_DOWN, ON_PACE }

/**
 * Pace alert rules. Times are active (non-paused) milliseconds.
 * - Out of range (beyond the tolerance) for [RunSettings.outOfRangeSeconds] in a row: "speed up" / "slow down".
 * - At most one alert every [RunSettings.minAlertIntervalSeconds]; the same advice again (still out of range,
 *   same side) waits twice that, so a runner who is trying is not nagged.
 * - "On pace" when coming back after an alert, at most once every [RunSettings.onPaceMinIntervalSeconds].
 * - No target range or no pace: no alerts.
 */
class PaceCoach(private val settings: RunSettings) {
    private var outSince: Long? = null
    private var outDirection: PaceAdvice? = null
    private var lastAlert: Long? = null
    private var lastAdvice: PaceAdvice? = null
    private var lastOnPace: Long? = null
    private var warned = false

    /** Called when the block changes: pending out-of-range time does not carry over. */
    fun reset() {
        outSince = null
        outDirection = null
        lastAdvice = null
        warned = false
    }

    /**
     * The tolerance from Settings, but never under [RELATIVE_TOLERANCE] of the bound: at slow paces a tiny speed
     * error is many seconds per km (0.05 m/s is ~24 s/km at 11:30/km), and a fixed 5 s would alert on noise.
     */
    private fun tolerance(bound: Int): Int = maxOf(settings.toleranceSecPerKm, (bound * RELATIVE_TOLERANCE).roundToInt())

    fun evaluate(nowMs: Long, pace: Int?, range: PaceRange?): PaceAdvice? {
        if (range == null || pace == null) {
            outSince = null
            return null
        }
        val direction = when {
            pace > range.max + tolerance(range.max) -> PaceAdvice.SPEED_UP
            pace < range.min - tolerance(range.min) -> PaceAdvice.SLOW_DOWN
            else -> null
        }
        if (direction == null) {
            outSince = null
            outDirection = null
            lastAdvice = null
            if (warned && lastOnPace.let { it == null || nowMs - it >= settings.onPaceMinIntervalSeconds * 1000L }) {
                warned = false
                lastOnPace = nowMs
                return PaceAdvice.ON_PACE
            }
            return null
        }
        if (direction != outDirection) {
            outDirection = direction
            outSince = nowMs
        }
        val since = outSince ?: nowMs.also { outSince = it }
        val longEnough = nowMs - since >= settings.outOfRangeSeconds * 1000L
        val cooldown = settings.minAlertIntervalSeconds * 1000L * (if (direction == lastAdvice) 2 else 1)
        val spaced = lastAlert.let { it == null || nowMs - it >= cooldown }
        if (longEnough && spaced) {
            lastAlert = nowMs
            lastAdvice = direction
            warned = true
            return direction
        }
        return null
    }

    companion object {
        const val RELATIVE_TOLERANCE = 0.03
    }
}
