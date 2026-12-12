package com.ithalo.hybridcoach.core.schedule

import com.ithalo.hybridcoach.core.game.GameEngine
import com.ithalo.hybridcoach.core.game.GameFacts
import com.ithalo.hybridcoach.core.game.SessionFact
import com.ithalo.hybridcoach.core.game.SessionKind
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * T11: the queue checked against the author's real case (three days without strength while the runs go on),
 * plus the edge cases of the round-2 prompt. Each case follows what the app does: reschedule, then apply.
 */
class QueueScenarioTest {
    // 2026-11-23 is a Monday.
    private val mon = LocalDate.of(2026, 11, 23)

    private fun s(id: Long, m: Modality, day: Long, status: String = "pending", seq: Int = id.toInt()) =
        QueueSession(id, m, seq, mon.plusDays(day), mon.plusDays(day), status)

    private fun apply(list: List<QueueSession>, today: LocalDate): List<QueueSession> {
        val moved = ModalityQueue.reschedule(list, today)
        return list.map { it.copy(date = moved[it.id] ?: it.date) }
    }

    /** Strength Mon, Wed, Fri; runs Tue, Thu, Sat. Strength missed Mon and Wed, runs done; today is Thursday. */
    private val week = listOf(
        s(1, Modality.STRENGTH, 0, seq = 1), s(2, Modality.STRENGTH, 2, seq = 2), s(3, Modality.STRENGTH, 4, seq = 3),
        s(11, Modality.RUN, 1, "done", seq = 1), s(12, Modality.RUN, 3, seq = 2), s(13, Modality.RUN, 5, seq = 3),
    )

    @Test
    fun `three days without strength keeps the missed one next and slides the rest`() {
        val today = mon.plusDays(3)
        val after = apply(week, today)
        val next = ModalityQueue.next(after, Modality.STRENGTH)!!
        assertEquals(1, next.id)
        assertEquals(today, next.date)
        // The rest keep the plan's spacing (every other day) behind it.
        assertEquals(listOf(today, today.plusDays(2), today.plusDays(4)), after.filter { it.modality == Modality.STRENGTH }.map { it.date })
        // Planned dates never change: the card can say "era 23 nov".
        assertEquals(listOf(mon, mon.plusDays(2), mon.plusDays(4)), after.filter { it.modality == Modality.STRENGTH }.map { it.plannedDate })
    }

    @Test
    fun `the strength delay does not touch the run queue`() {
        val after = apply(week, mon.plusDays(3))
        assertEquals(week.filter { it.modality == Modality.RUN }.map { it.date }, after.filter { it.modality == Modality.RUN }.map { it.date })
        assertEquals(12, ModalityQueue.next(after, Modality.RUN)!!.id)
    }

    @Test
    fun `three days off is the 0 to 7 band, so no comeback is proposed`() {
        val list = listOf(s(1, Modality.STRENGTH, 0, "done"), s(2, Modality.STRENGTH, 2))
        val gap = Reentry.gapDays(list, Modality.STRENGTH, mon.plusDays(3))!!
        assertEquals(3, gap)
        assertEquals(Reentry.NONE, Reentry.of(gap))
    }

    @Test
    fun `progress does not move when the queue slides`() {
        val before = ModalityQueue.progress(week, Modality.STRENGTH) to ModalityQueue.progress(week, Modality.RUN)
        val after = apply(week, mon.plusDays(3))
        assertEquals(before, ModalityQueue.progress(after, Modality.STRENGTH) to ModalityQueue.progress(after, Modality.RUN))
        assertEquals(0 to 3, before.first)
        assertEquals(1 to 3, before.second)
    }

    @Test
    fun `a started but unfinished workout slides like any pending one`() {
        // Started yesterday and not finished: still pending, so it is today's and keeps "Continuar" (startedAt is kept by the app).
        val list = listOf(s(1, Modality.STRENGTH, 2), s(2, Modality.STRENGTH, 4))
        val after = apply(list, mon.plusDays(3))
        assertEquals(mon.plusDays(3), after.first { it.id == 1L }.date)
        assertEquals(mon.plusDays(5), after.first { it.id == 2L }.date)
    }

    @Test
    fun `sliding across the end of the week and of the month`() {
        // Friday 2026-11-27 missed; today is Tuesday 2026-12-01. The next ones were Mon 30/11 and Wed 02/12.
        val list = listOf(s(1, Modality.STRENGTH, 4), s(2, Modality.STRENGTH, 7), s(3, Modality.STRENGTH, 9))
        val today = LocalDate.of(2026, 12, 1)
        val after = apply(list, today)
        assertEquals(listOf(today, LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 6)), after.map { it.date })
        assertTrue(ModalityQueue.reschedule(after, today).isEmpty())
    }

    // ---- the game side of the same case (flames, perfect week, missions)

    private fun fact(id: Long, planned: LocalDate, doneOn: LocalDate?, kind: SessionKind = SessionKind.STRENGTH) =
        SessionFact(id, 1, doneOn ?: planned, kind, done = doneOn != null, skipped = false, rpe = null, plannedDate = planned)

    private fun state(sessions: List<SessionFact>, today: LocalDate) =
        GameEngine.evaluate(GameFacts(sessions, emptyList(), emptyList(), emptyList(), 0, false, today))

    @Test
    fun `a late session counts for the week it was done in, so the streak holds`() {
        // Week 1: one done on time. Week 2: nothing on time, but week 1's missed one was done (late) on week 2's Monday.
        val sessions = listOf(
            fact(1, mon.minusWeeks(1), mon.minusWeeks(1)),
            fact(2, mon.minusWeeks(1).plusDays(2), mon),
        )
        val s = state(sessions, mon.plusDays(1))
        assertEquals(2, s.stats.currentWeekStreak)
    }

    @Test
    fun `a week with a missed session is not perfect even after the session slid out of it`() {
        // Planned Mon and Wed of last week; Wed was missed and done this Monday.
        val sessions = listOf(
            fact(1, mon.minusWeeks(1), mon.minusWeeks(1)),
            fact(2, mon.minusWeeks(1).plusDays(2), mon),
        )
        val s = state(sessions, mon.plusDays(1))
        assertTrue(s.xpLog.none { it.reason == "Semana perfeita" })
    }

    @Test
    fun `a week done as planned is still perfect`() {
        val sessions = listOf(fact(1, mon, mon), fact(2, mon.plusDays(2), mon.plusDays(2)))
        val s = state(sessions, mon.plusDays(3))
        assertEquals(1, s.xpLog.count { it.reason == "Semana perfeita" })
    }
}
