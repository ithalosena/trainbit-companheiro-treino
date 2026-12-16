package com.ithalo.hybridcoach.ui.player

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ithalo.hybridcoach.MainActivity
import com.ithalo.hybridcoach.R

/**
 * The rest between sets as a notification with a countdown the system draws itself, so it keeps running when the
 * player screen is left or the app goes to the background. An alarm posts "rest over" at the end even if the app
 * process is gone. Showing it needs the notification permission (Android 13+); without it nothing is posted.
 *
 * These notifications are not ongoing, so Wear OS also shows them on the watch, with the buttons "+15 s",
 * "Pular descanso" and "Série feita" ([WorkoutActionReceiver]). The next set's line and the end of the rest are
 * saved, so the alarm and the buttons work with the app process gone.
 */
class RestNotifier(context: Context) {
    private val app = context.applicationContext

    /**
     * Starts (or restarts, after an adjustment) the countdown of [remainingMs] in session [sessionId]; [nextLine] is
     * the set that follows ("Supino reto · série 2/4 · 8 × 40 kg"), null to keep the one saved before.
     */
    @SuppressLint("MissingPermission")
    fun show(remainingMs: Long, sessionId: Long? = null, nextLine: String? = null) {
        if (remainingMs <= 0) return
        createChannels(app)
        val endAt = System.currentTimeMillis() + remainingMs
        val saved = prefs(app).edit().putLong(KEY_END_AT, endAt)
        sessionId?.let { saved.putLong(KEY_SESSION, it) }
        nextLine?.let { saved.putString(KEY_NEXT, it) }
        saved.apply()
        val session = prefs(app).getLong(KEY_SESSION, -1)
        val next = prefs(app).getString(KEY_NEXT, null)
        val builder = NotificationCompat.Builder(app, CHANNEL_REST)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(app.getString(R.string.rest_notification_title_until, clock(endAt)))
            .setContentText(next?.let { app.getString(R.string.pulse_next, it) } ?: app.getString(R.string.rest_notification_text))
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(endAt)
            .setShowWhen(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openApp(app))
            .setTimeoutAfter(remainingMs + 60_000)
        if (session >= 0) {
            builder.addAction(0, app.getString(R.string.pulse_add_rest), action(app, WorkoutActionReceiver.ACTION_ADD_REST, session))
            builder.addAction(0, app.getString(R.string.pulse_skip_rest), action(app, WorkoutActionReceiver.ACTION_SKIP_REST, session))
        }
        if (canNotify(app)) NotificationManagerCompat.from(app).notify(ID, builder.build())
        app.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, doneIntent(app))
    }

    /** "+15 s" with the player closed: moves the saved end of the rest. */
    fun extend(deltaMs: Long) {
        val endAt = prefs(app).getLong(KEY_END_AT, 0)
        val remaining = endAt - System.currentTimeMillis()
        if (remaining <= 0) return
        show(remaining + deltaMs)
    }

    /** "Pular descanso": the countdown goes and the next set is shown with "Série feita". */
    fun skip() {
        cancel()
        val session = prefs(app).getLong(KEY_SESSION, -1)
        val next = prefs(app).getString(KEY_NEXT, null)
        if (session >= 0 && next != null) nextSet(session, next)
    }

    /** The next set without a rest before it (no rest prescribed, or rest skipped). */
    @SuppressLint("MissingPermission")
    fun nextSet(sessionId: Long, line: String) {
        createChannels(app)
        prefs(app).edit().putLong(KEY_SESSION, sessionId).putString(KEY_NEXT, line).putLong(KEY_END_AT, 0).apply()
        val notification = NotificationCompat.Builder(app, CHANNEL_REST)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(app.getString(R.string.pulse_next_title))
            .setContentText(line)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openApp(app))
            .addAction(0, app.getString(R.string.pulse_set_done), action(app, WorkoutActionReceiver.ACTION_SET_DONE, sessionId))
            .build()
        if (canNotify(app)) NotificationManagerCompat.from(app).notify(ID, notification)
    }

    /** The last set was logged outside the player: the workout is finished on the phone (effort and notes). */
    @SuppressLint("MissingPermission")
    fun sessionComplete() {
        cancel()
        createChannels(app)
        val notification = NotificationCompat.Builder(app, CHANNEL_REST_DONE)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(app.getString(R.string.pulse_complete_title))
            .setContentText(app.getString(R.string.pulse_complete_text))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(openApp(app))
            .build()
        if (canNotify(app)) NotificationManagerCompat.from(app).notify(ID, notification)
    }

    /** "Série feita" could not tell the reps or the load (first time of an exercise without a load, AMRAP...). */
    @SuppressLint("MissingPermission")
    fun needsPhone(sessionId: Long) {
        createChannels(app)
        val next = prefs(app).getString(KEY_NEXT, null)
        val notification = NotificationCompat.Builder(app, CHANNEL_REST_DONE)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(app.getString(R.string.pulse_needs_phone_title))
            .setContentText(next ?: app.getString(R.string.pulse_needs_phone_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOfNotNull(next, app.getString(R.string.pulse_needs_phone_text)).joinToString("\n")))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(openApp(app))
            .build()
        if (canNotify(app) && sessionId >= 0) NotificationManagerCompat.from(app).notify(ID, notification)
    }

    /**
     * A timed exercise is running: an alarm posts "time's up" when its target is reached, even if the player screen
     * was left or the process is gone (the stopwatch itself is saved in the database).
     */
    fun scheduleWorkTimer(remainingMs: Long) {
        cancelWorkTimer()
        if (remainingMs <= 0) return
        app.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + remainingMs, workDoneIntent(app))
    }

    fun cancelWorkTimer() {
        app.getSystemService(AlarmManager::class.java).cancel(workDoneIntent(app))
        NotificationManagerCompat.from(app).cancel(WORK_ID)
    }

    /** The workout is open and unfinished: keeps it "in progress" in the notifications and the app alive. */
    fun workoutStarted(title: String, startedAt: Long) = WorkoutService.start(app, title, startedAt)

    fun workoutEnded() = WorkoutService.stop(app)

    /** Rest skipped or the session ended: drops the countdown and the pending alarm. */
    fun cancel() {
        app.getSystemService(AlarmManager::class.java).cancel(doneIntent(app))
        prefs(app).edit().putLong(KEY_END_AT, 0).apply()
        NotificationManagerCompat.from(app).cancel(ID)
    }

    /** The workout was finished or left for good: nothing of it stays saved for the buttons. */
    fun forget() {
        cancel()
        prefs(app).edit().clear().apply()
    }

    /** The countdown reached zero while the app was alive: same "rest over" notice the alarm would post. */
    fun done() {
        app.getSystemService(AlarmManager::class.java).cancel(doneIntent(app))
        postDone(app)
    }

    /** Receives the alarm that marks the end of the rest. */
    class DoneReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = postDone(context, timed = intent.getBooleanExtra(EXTRA_TIMED, false))
    }

    companion object {
        private const val CHANNEL_REST = "rest"
        private const val CHANNEL_REST_DONE = "rest_done"
        private const val ID = 4201
        private const val WORK_ID = 4202
        private const val EXTRA_TIMED = "timed"
        private const val PREFS = "workout_pulse"
        private const val KEY_SESSION = "session"
        private const val KEY_NEXT = "next"
        private const val KEY_END_AT = "endAt"

        private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        private fun clock(millis: Long): String = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date(millis))

        private fun action(context: Context, action: String, sessionId: Long): PendingIntent = PendingIntent.getBroadcast(
            context,
            action.hashCode(),
            Intent(context, WorkoutActionReceiver::class.java).setAction(action).putExtra(WorkoutActionReceiver.EXTRA_SESSION, sessionId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        fun canNotify(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        private fun createChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_REST, context.getString(R.string.rest_channel), NotificationManager.IMPORTANCE_LOW),
            )
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_REST_DONE, context.getString(R.string.rest_done_channel), NotificationManager.IMPORTANCE_HIGH),
            )
        }

        @SuppressLint("MissingPermission")
        private fun postDone(context: Context, timed: Boolean = false) {
            createChannels(context)
            val session = prefs(context).getLong(KEY_SESSION, -1)
            val next = prefs(context).getString(KEY_NEXT, null).takeIf { !timed }
            if (!timed) prefs(context).edit().putLong(KEY_END_AT, 0).apply()
            val builder = NotificationCompat.Builder(context, CHANNEL_REST_DONE)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(context.getString(if (timed) R.string.work_done_title else R.string.rest_done_title))
                .setContentText(next ?: context.getString(if (timed) R.string.work_done_text else R.string.rest_done_text))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(openApp(context))
            // With a set to log the notice stays (it is the watch's "Série feita"); the plain one goes after 30 s.
            if (session >= 0) {
                builder.addAction(0, context.getString(R.string.pulse_set_done), action(context, WorkoutActionReceiver.ACTION_SET_DONE, session))
            } else {
                builder.setTimeoutAfter(30_000)
            }
            if (canNotify(context)) NotificationManagerCompat.from(context).notify(if (timed) WORK_ID else ID, builder.build())
        }

        private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )

        private fun workDoneIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 2, Intent(context, DoneReceiver::class.java).putExtra(EXTRA_TIMED, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun doneIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 1, Intent(context, DoneReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
