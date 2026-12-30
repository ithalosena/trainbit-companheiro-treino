package com.ithalo.hybridcoach.ui.player

import android.content.Context
import com.ithalo.hybridcoach.core.strength.WorkClock

/**
 * What the player keeps outside the database so leaving the screen (or the app being killed) loses nothing: the
 * general warm-up's stopwatch, whether it was closed, and the warm-up sets already done. One workout at a time:
 * opening another session starts clean.
 */
class PlayerMemory(context: Context, private val sessionId: Long) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also {
        if (it.getLong(KEY_SESSION, -1) != sessionId) it.edit().clear().putLong(KEY_SESSION, sessionId).apply()
    }

    var warmupClock: WorkClock
        get() = WorkClock(prefs.getLong(KEY_ACC, 0), prefs.getLong(KEY_STARTED, -1).takeIf { it >= 0 })
        set(v) = prefs.edit().putLong(KEY_ACC, v.accumulatedMs).putLong(KEY_STARTED, v.startedAt ?: -1).apply()

    var warmupClosed: Boolean
        get() = prefs.getBoolean(KEY_CLOSED, false)
        set(v) = prefs.edit().putBoolean(KEY_CLOSED, v).apply()

    var rampsDone: Set<Long>
        get() = prefs.getStringSet(KEY_RAMPS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = prefs.edit().putStringSet(KEY_RAMPS, v.map { it.toString() }.toSet()).apply()

    /** Warm-up sets the player chose to skip ("Pular aquecimento"): their flame is not shown. */
    var rampsSkipped: Set<Long>
        get() = prefs.getStringSet(KEY_SKIPPED, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = prefs.edit().putStringSet(KEY_SKIPPED, v.map { it.toString() }.toSet()).apply()

    private companion object {
        const val PREFS = "player_memory"
        const val KEY_SESSION = "session"
        const val KEY_ACC = "warmupAcc"
        const val KEY_STARTED = "warmupStarted"
        const val KEY_CLOSED = "warmupClosed"
        const val KEY_RAMPS = "rampsDone"
        const val KEY_SKIPPED = "rampsSkipped"
    }
}
