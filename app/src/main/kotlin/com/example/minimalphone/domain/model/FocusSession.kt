package com.example.minimalphone.domain.model

/**
 * A Pomodoro-style session. Only the start time and the plan are stored; the current phase is
 * worked out from the clock, so it survives the app being killed or the phone restarting.
 */
data class FocusSession(
    val startedAtMillis: Long,
    val focusMinutes: Int,
    val breakMinutes: Int,
    val rounds: Int,
) {
    private val focusMillis get() = focusMinutes * MILLIS_PER_MINUTE
    private val breakMillis get() = breakMinutes * MILLIS_PER_MINUTE

    /** There is no break after the last round. */
    val endsAtMillis: Long
        get() = startedAtMillis + rounds * focusMillis + (rounds - 1) * breakMillis

    /** The phase at [nowMillis]. A time before the start counts as the start. */
    fun phaseAt(nowMillis: Long): SessionPhase {
        if (nowMillis >= endsAtMillis) return SessionPhase(PhaseKind.DONE, rounds, 0L, focusMillis)

        val elapsed = (nowMillis - startedAtMillis).coerceAtLeast(0L)
        val cycle = focusMillis + breakMillis
        val round = (elapsed / cycle).toInt() + 1
        val intoCycle = elapsed % cycle

        return if (intoCycle < focusMillis) {
            SessionPhase(PhaseKind.FOCUS, round, focusMillis - intoCycle, focusMillis)
        } else {
            SessionPhase(PhaseKind.BREAK, round, cycle - intoCycle, breakMillis)
        }
    }

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000L
    }
}

/** What a session is doing: blocking, resting, or finished. */
enum class PhaseKind { FOCUS, BREAK, DONE }

/** One stretch of a session. [round] counts from 1. */
data class SessionPhase(
    val kind: PhaseKind,
    val round: Int,
    val remainingMillis: Long,
    val totalMillis: Long,
)
