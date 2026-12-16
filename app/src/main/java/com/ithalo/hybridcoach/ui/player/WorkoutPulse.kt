package com.ithalo.hybridcoach.ui.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.ithalo.hybridcoach.HybridCoachApp
import com.ithalo.hybridcoach.core.schedule.Reentry
import com.ithalo.hybridcoach.core.strength.CoachLines
import com.ithalo.hybridcoach.core.strength.QuickSet
import com.ithalo.hybridcoach.core.strength.SessionProgress
import com.ithalo.hybridcoach.core.strength.TimedTarget
import com.ithalo.hybridcoach.data.PlanRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

/**
 * Workout commands that come from outside the player screen: the buttons on the rest notifications (which Wear OS
 * shows on the watch) and, in the watch app (docs/ARQUITETURA-RELOGIO.md), the messages from the watch.
 */
interface WorkoutCommands {
    fun setDone()
    fun addRest(seconds: Int)
    fun skipRest()
}

/** The open player registers here, so a command reaches the same code as its button (voice, record, rest). */
object WorkoutBridge {
    @Volatile
    private var active: Pair<Long, WorkoutCommands>? = null

    fun register(sessionId: Long, commands: WorkoutCommands) {
        active = sessionId to commands
    }

    fun unregister(commands: WorkoutCommands) {
        if (active?.second === commands) active = null
    }

    fun commandsFor(sessionId: Long): WorkoutCommands? = active?.takeIf { it.first == sessionId }?.second
}

/** What comes after logging a set at [index]: the exercise to do next and its set, or null when the session is done. */
data class AfterSet(val nextIndex: Int, val next: CoachLines.NextSet, val sameExercise: Boolean)

/** Shared by the player and [QuickLog]; [manual] is an exercise picked by the arrows. */
fun afterLogging(exercises: List<PlayerExercise>, index: Int, manual: Int?, loadKg: Double): Pair<Int?, AfterSet?> {
    val progress = exercises.mapIndexed { i, e -> if (i == index) e.progress.copy(loggedSets = e.progress.loggedSets + 1) else e.progress }
    val keepManual = manual?.takeIf { progress.getOrNull(it)?.isComplete == false }
    val nextIndex = keepManual ?: SessionProgress.nextExercise(progress) ?: return keepManual to null
    val done = exercises[index]
    val target = exercises[nextIndex]
    val same = nextIndex == index
    val next = CoachLines.NextSet(
        exercise = target.item.exerciseName,
        setNumber = if (same) done.logs.size + 2 else target.logs.size + 1,
        totalSets = target.totalSets,
        target = target.planned.reps,
        loadKg = if (same) loadKg else target.planned.loadKg,
    )
    return keepManual to AfterSet(nextIndex, next, same)
}

/**
 * The exercise being done when none was picked by the arrows: one whose stopwatch is running (a timed exercise,
 * maybe an extra done out of order, must come back after leaving the screen), else the first one still open.
 */
fun currentOpen(exercises: List<PlayerExercise>): Int? =
    exercises.indexOfFirst { !it.progress.isComplete && it.clock.running }.takeIf { it >= 0 }
        ?: SessionProgress.nextExercise(exercises.map { it.progress })

/** The set about to be done in a session that is not open on the screen (for the notification text). */
fun upcomingSet(exercises: List<PlayerExercise>): CoachLines.NextSet? {
    val i = SessionProgress.nextExercise(exercises.map { it.progress }) ?: return null
    val ex = exercises[i]
    return CoachLines.NextSet(ex.item.exerciseName, ex.logs.size + 1, ex.totalSets, ex.planned.reps, ex.ownLogs.lastOrNull()?.loadKg ?: ex.planned.loadKg)
}

/**
 * The commands when the player is not open (screen left, app in the background or killed): logs the set with the
 * values the player would prefill ([QuickSet]) and drives the rest only through the notification. No voice and no
 * record window here; the record still counts, since records are read from the saved sets.
 */
class QuickLog(private val context: Context, private val repository: PlanRepository, private val sessionId: Long) : WorkoutCommands {
    private val notifier = RestNotifier(context)

    override fun setDone() {
        scope.launch { logNow() }
    }

    /** Logs the set; suspends until it is saved (the receiver keeps the process alive until then). */
    suspend fun logNow() {
        val items = repository.observeSessionExercises(sessionId).first()
        val logs = repository.observeSetLogs(sessionId).first()
        val exercises = items.map { item -> PlayerExercise(item, logs.filter { it.plannedExerciseId == item.exercise.id }) }
        val index = currentOpen(exercises) ?: return notifier.cancel()
        val ex = exercises[index]
        val p = ex.planned
        val cut = Reentry.fromCode(repository.observeSession(sessionId).first()?.reentryApplied)?.strengthLoadCut() ?: 0.0
        val plannedLoad = p.loadKg?.let { lighter(it, cut) }
        val history = if (plannedLoad == null) repository.lastLoad(ex.item.effectiveExerciseId)?.let { lighter(it, cut) } else null
        val timed = TimedTarget.seconds(p.reps) != null
        val stopwatch = ex.clock.takeIf { timed && it.running }?.elapsedSeconds(System.currentTimeMillis())
        val values = QuickSet.values(p.reps, stopwatch, ex.ownLogs.lastOrNull()?.loadKg, plannedLoad, history)
            ?: return notifier.needsPhone(sessionId)
        if (timed) notifier.cancelWorkTimer()
        repository.logSet(ex.item, ex.logs.size, values.reps, values.loadKg, failed = false, rpe = null)
        val (_, after) = afterLogging(exercises, index, manual = null, loadKg = values.loadKg)
        if (after == null) return notifier.sessionComplete()
        val rest = p.restSeconds
        if (rest > 0) notifier.show(rest * 1000L, sessionId, QuickSet.line(after.next)) else notifier.nextSet(sessionId, QuickSet.line(after.next))
    }

    override fun addRest(seconds: Int) = notifier.extend(seconds * 1000L)

    override fun skipRest() = notifier.skip()

    private fun lighter(load: Double, cut: Double): Double = if (cut <= 0.0) load else (load * (1 - cut) * 2).roundToLong() / 2.0

    companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

/** Receives the notification buttons ("Série feita", "+15 s", "Pular descanso"). */
class WorkoutActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getLongExtra(EXTRA_SESSION, -1)
        if (sessionId < 0) return
        val action = intent.action ?: return
        val app = context.applicationContext
        val seconds = intent.getIntExtra(EXTRA_SECONDS, 15)
        // The open player runs the command on the main thread, like its own buttons.
        WorkoutBridge.commandsFor(sessionId)?.let { open ->
            Handler(Looper.getMainLooper()).post { run(open, action, seconds) }
            return
        }
        // Player closed (or app not running): keep the process alive until the set is saved.
        val quick = QuickLog(app, (app as HybridCoachApp).container.repository, sessionId)
        if (action != ACTION_SET_DONE) return run(quick, action, seconds)
        val pending = goAsync()
        QuickLog.scope.launch {
            try {
                quick.logNow()
            } finally {
                pending.finish()
            }
        }
    }

    private fun run(commands: WorkoutCommands, action: String, seconds: Int) {
        when (action) {
            ACTION_SET_DONE -> commands.setDone()
            ACTION_ADD_REST -> commands.addRest(seconds)
            ACTION_SKIP_REST -> commands.skipRest()
        }
    }

    companion object {
        const val ACTION_SET_DONE = "com.ithalo.hybridcoach.workout.SET_DONE"
        const val ACTION_ADD_REST = "com.ithalo.hybridcoach.workout.ADD_REST"
        const val ACTION_SKIP_REST = "com.ithalo.hybridcoach.workout.SKIP_REST"
        const val EXTRA_SESSION = "sessionId"
        const val EXTRA_SECONDS = "seconds"
    }
}
