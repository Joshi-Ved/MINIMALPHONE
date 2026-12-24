package com.example.minimalphone.domain.usecase

/** Once chosen, FocusLite stays the home screen for a full day. After that, switching is free. */
object HomeCommitment {
    const val DAY_MILLIS = 24 * 60 * 60_000L

    /** [since] is when FocusLite became the home screen, or null if it is not. */
    fun isActive(since: Long?, now: Long): Boolean = since != null && now - since in 0 until DAY_MILLIS

    /** When the first day that began at [since] is over. */
    fun endsAt(since: Long): Long = since + DAY_MILLIS
}
