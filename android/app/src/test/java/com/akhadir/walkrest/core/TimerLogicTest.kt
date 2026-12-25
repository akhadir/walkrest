package com.akhadir.walkrest.core

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class TimerLogicTest {

    @Test
    fun `formatDuration formats positive mm ss`() {
        assertEquals("05:00", TimerLogic.formatDuration(5 * 60_000L))
        assertEquals("00:09", TimerLogic.formatDuration(9_000L))
        assertEquals("12:34", TimerLogic.formatDuration((12 * 60 + 34) * 1000L))
    }

    @Test
    fun `formatDuration formats zero`() {
        assertEquals("00:00", TimerLogic.formatDuration(0L))
    }

    @Test
    fun `formatDuration formats negative as minus mm ss`() {
        assertEquals("-00:05", TimerLogic.formatDuration(-5_000L))
        assertEquals("-01:30", TimerLogic.formatDuration(-90_000L))
    }

    @Test
    fun `remainingMillis is positive before end`() {
        val start = 1_000_000L
        val duration = 5 * 60_000L
        val now = start + 60_000L
        assertEquals(4 * 60_000L, TimerLogic.remainingMillis(start, duration, now))
    }

    @Test
    fun `remainingMillis is negative after end`() {
        val start = 1_000_000L
        val duration = 5 * 60_000L
        val now = start + duration + 10_000L
        assertEquals(-10_000L, TimerLogic.remainingMillis(start, duration, now))
    }

    @Test
    fun `isOvertime true only when remaining is strictly negative`() {
        assertFalse(TimerLogic.isOvertime(1_000L))
        assertFalse(TimerLogic.isOvertime(0L))
        assertTrue(TimerLogic.isOvertime(-1L))
    }

    @Test
    fun `normalizeDurationMinutes clamps and rounds`() {
        assertEquals(5, TimerLogic.normalizeDurationMinutes(5.0))
        assertEquals(1, TimerLogic.normalizeDurationMinutes(0.2))
        assertEquals(1, TimerLogic.normalizeDurationMinutes(-5.0))
        assertEquals(120, TimerLogic.normalizeDurationMinutes(999.0))
        assertEquals(5, TimerLogic.normalizeDurationMinutes(Double.NaN))
        assertEquals(7, TimerLogic.normalizeDurationMinutes(6.6))
    }

    @Test
    fun `phaseLabel and counted`() {
        assertEquals("Walk", Phase.WALK.label)
        assertEquals("Rest", Phase.REST.label)
        assertTrue(Phase.WALK.counted)
        assertFalse(Phase.REST.counted)
    }

    @Test
    fun `isCountedRun treats missing phase as walk for backward compat`() {
        assertTrue(TimerLogic.isCountedRun(null))
        assertTrue(TimerLogic.isCountedRun("walk"))
        assertFalse(TimerLogic.isCountedRun("rest"))
        assertTrue(TimerLogic.isCountedRun("WALK")) // defensive
    }

    @Test
    fun `nextHourlyReminderTime returns start plus n hours`() {
        val start = 1_000_000L
        val hour = 60 * 60_000L
        assertEquals(start + hour, TimerLogic.nextHourlyReminderTime(start, 1))
        assertEquals(start + 3 * hour, TimerLogic.nextHourlyReminderTime(start, 3))
    }

    @Test
    fun `hourly reminders since gives count of due reminders`() {
        val start = 1_000_000L
        val hour = 60 * 60_000L
        assertEquals(0, TimerLogic.hourlyRemindersDue(start, start + hour - 1, hour))
        assertEquals(1, TimerLogic.hourlyRemindersDue(start, start + hour, hour))
        assertEquals(2, TimerLogic.hourlyRemindersDue(start, start + 2 * hour + 5, hour))
    }

    @Test
    fun `formatTickingNotification shows phase and remaining`() {
        assertEquals("Walk 04:59 remaining", TimerLogic.tickingNotificationText("Walk", 4 * 60_000L + 59_000L))
        assertEquals("Rest 00:10 remaining", TimerLogic.tickingNotificationText("Rest", 10_000L))
    }

    @Test
    fun `formatTickingNotification shows overtime`() {
        assertEquals("Walk overtime -00:05", TimerLogic.tickingNotificationText("Walk", -5_000L))
    }

    @Test
    fun `todayCount counts only walk runs on same day`() {
        val runs = listOf(
            RunRecord(1, 100L, 300_000L, "walk", "2026-12-22"),
            RunRecord(2, 200L, 300_000L, "rest", "2026-12-22"),
            RunRecord(3, 300L, 300_000L, "walk", "2026-12-21"),
            RunRecord(4, 400L, 300_000L, null, "2026-12-22"), // legacy = walk
        )
        assertEquals(2, TimerLogic.todayWalkCount(runs, "2026-12-22"))
        assertEquals(1, TimerLogic.todayWalkCount(runs, "2026-12-21"))
        assertEquals(0, TimerLogic.todayWalkCount(runs, "2026-12-20"))
    }

    @Test
    fun `timer state transitions idle to walk to walk_done to rest to rest_done to idle`() {
        var s = TimerState.idle(5)
        assertEquals(PhaseState.IDLE, s.phaseState)
        assertEquals(5, s.durationMinutes)

        s = TimerState.startWalk(s, now = 1000L)
        assertEquals(PhaseState.WALK_RUNNING, s.phaseState)
        assertEquals(Phase.WALK, s.phase)
        assertEquals(1000L, s.startedAt)
        assertEquals(1000L + 5 * 60_000L, s.targetEnd)

        s = TimerState.markWalkDone(s)
        assertEquals(PhaseState.WALK_DONE, s.phaseState)

        s = TimerState.startRest(s, now = 400_000L)
        assertEquals(PhaseState.REST_RUNNING, s.phaseState)
        assertEquals(Phase.REST, s.phase)

        s = TimerState.markRestDone(s)
        assertEquals(PhaseState.REST_DONE, s.phaseState)

        s = TimerState.resetToIdle(s)
        assertEquals(PhaseState.IDLE, s.phaseState)
        assertNull(s.phase)
    }

    @Test
    fun `startWalk is ignored while running`() {
        val s = TimerState.startWalk(TimerState.idle(5), now = 1000L)
        val s2 = TimerState.startWalk(s, now = 2000L)
        assertEquals(1000L, s2.startedAt)
    }

    @Test
    fun `startRest only from walk done`() {
        val idle = TimerState.idle(5)
        assertEquals(PhaseState.IDLE, TimerState.startRest(idle, 1000L).phaseState)
        val walkDone = TimerState.markWalkDone(TimerState.startWalk(idle, 1000L))
        val rest = TimerState.startRest(walkDone, 2000L)
        assertEquals(PhaseState.REST_RUNNING, rest.phaseState)
    }
}
