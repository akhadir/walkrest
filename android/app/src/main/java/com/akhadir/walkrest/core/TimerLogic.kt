package com.akhadir.walkrest.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Phase(val label: String, val counted: Boolean) {
    WALK("Walk", true),
    REST("Rest", false);
}

enum class PhaseState {
    IDLE,
    WALK_RUNNING,
    WALK_DONE,
    REST_RUNNING,
    REST_DONE
}

data class TimerState(
    val phaseState: PhaseState,
    val phase: Phase?,
    val durationMinutes: Int,
    val startedAt: Long?,
    val targetEnd: Long?,
    val overtimeAlerted: Boolean = false,
    val currentRunLogId: Long? = null
) {
    companion object {
        fun idle(durationMinutes: Int): TimerState = TimerState(
            phaseState = PhaseState.IDLE,
            phase = null,
            durationMinutes = durationMinutes,
            startedAt = null,
            targetEnd = null,
            overtimeAlerted = false,
            currentRunLogId = null
        )

        fun startWalk(state: TimerState, now: Long): TimerState {
            if (state.phaseState == PhaseState.WALK_RUNNING || state.phaseState == PhaseState.REST_RUNNING) return state
            val durMs = state.durationMinutes * 60_000L
            return state.copy(
                phaseState = PhaseState.WALK_RUNNING,
                phase = Phase.WALK,
                startedAt = now,
                targetEnd = now + durMs,
                overtimeAlerted = false
            )
        }

        fun markWalkDone(state: TimerState): TimerState =
            if (state.phaseState == PhaseState.WALK_RUNNING) state.copy(phaseState = PhaseState.WALK_DONE) else state

        fun startRest(state: TimerState, now: Long): TimerState {
            if (state.phaseState != PhaseState.WALK_DONE) return state
            val durMs = state.durationMinutes * 60_000L
            return state.copy(
                phaseState = PhaseState.REST_RUNNING,
                phase = Phase.REST,
                startedAt = now,
                targetEnd = now + durMs,
                overtimeAlerted = false
            )
        }

        fun markRestDone(state: TimerState): TimerState =
            if (state.phaseState == PhaseState.REST_RUNNING) state.copy(phaseState = PhaseState.REST_DONE) else state

        fun resetToIdle(state: TimerState): TimerState = idle(state.durationMinutes)
    }
}

data class RunRecord(
    val id: Long,
    val startedAt: Long,
    val durationMs: Long,
    val phase: String?,
    val dateKey: String
)

object TimerLogic {
    const val DEFAULT_DURATION_MIN: Int = 5
    const val MIN_DURATION_MIN: Int = 1
    const val MAX_DURATION_MIN: Int = 120
    const val HOUR_MS: Long = 60 * 60_000L

    fun formatDuration(ms: Long): String {
        val totalSeconds = abs(ms) / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val sign = if (ms < 0) "-" else ""
        return "%s%02d:%02d".format(sign, minutes, seconds)
    }

    fun remainingMillis(startedAt: Long, durationMs: Long, now: Long): Long {
        val targetEnd = startedAt + durationMs
        return targetEnd - now
    }

    fun isOvertime(remainingMs: Long): Boolean = remainingMs < 0

    fun normalizeDurationMinutes(value: Double): Int {
        if (value.isNaN() || value.isInfinite()) return DEFAULT_DURATION_MIN
        val rounded = value.roundToInt()
        return min(MAX_DURATION_MIN, max(MIN_DURATION_MIN, rounded))
    }

    fun normalizeDurationMinutes(raw: Double?, fallback: Int = DEFAULT_DURATION_MIN): Int {
        val v = raw ?: return fallback
        return normalizeDurationMinutes(v)
    }

    fun isCountedRun(phase: String?): Boolean {
        if (phase == null) return true // backward compat
        return phase.equals("walk", ignoreCase = true)
    }

    fun nextHourlyReminderTime(enabledAt: Long, n: Int): Long = enabledAt + n * HOUR_MS

    fun nextHourlyDue(enabledAt: Long, now: Long, intervalMs: Long = HOUR_MS): Long {
        if (enabledAt <= 0L) return now + intervalMs
        if (now < enabledAt) return enabledAt + intervalMs
        val elapsed = now - enabledAt
        val intervals = (elapsed / intervalMs) + 1L
        return enabledAt + intervals * intervalMs
    }

    fun hourlyRemindersDue(enabledAt: Long, now: Long, intervalMs: Long): Int {
        if (now < enabledAt + intervalMs) return 0
        return ((now - enabledAt) / intervalMs).toInt()
    }

    fun tickingNotificationText(phaseLabel: String, remainingMs: Long): String {
        return if (remainingMs < 0) {
            "$phaseLabel overtime ${formatDuration(remainingMs)}"
        } else {
            "$phaseLabel ${formatDuration(remainingMs)} remaining"
        }
    }

    fun todayWalkCount(runs: List<RunRecord>, todayKey: String): Int {
        return runs.count { it.dateKey == todayKey && isCountedRun(it.phase) }
    }

    fun dateKey(epochMs: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        return java.time.Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate().toString()
    }
}
