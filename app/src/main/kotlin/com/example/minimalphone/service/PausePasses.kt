package com.example.minimalphone.service

import java.util.concurrent.ConcurrentHashMap

/**
 * Remembers which apps the user chose to open after the breathing pause. A pass lasts while the
 * app is in use and for a few minutes after, so quickly switching apps does not pause again.
 */
class PausePasses(private val now: () -> Long = System::currentTimeMillis) {
    private val lastUsedAt = ConcurrentHashMap<String, Long>()

    /** Lets [packageName] open without a pause from now on, until its pass lapses. */
    fun grant(packageName: String) {
        lastUsedAt[packageName] = now()
    }

    /** Whether [packageName] may open without a pause. */
    fun isValid(packageName: String): Boolean {
        val usedAt = lastUsedAt[packageName] ?: return false
        return now() - usedAt in 0..GRACE_MILLIS
    }

    /** Extends a pass that is still valid. */
    fun touch(packageName: String) {
        if (isValid(packageName)) grant(packageName)
    }

    private companion object {
        const val GRACE_MILLIS = 5 * 60_000L
    }
}
