package com.example.minimalphone

/**
 * Runs a check that states the CORRECT behaviour for a bug listed in docs/AUDIT.md but not fixed yet.
 * It passes while the bug exists. Once the bug is fixed it fails, so that the wrapper gets removed and
 * the check inside becomes an ordinary regression test. Only failed assertions and the exceptions in
 * [crash] count as the bug: anything else is a broken test.
 */
inline fun knownBug(id: String, crash: Class<out Throwable>? = null, check: () -> Unit) {
    val failure = runCatching(check).exceptionOrNull()
        ?: throw IllegalStateException("$id seems to be fixed. Remove the knownBug(\"$id\") wrapper and keep the check.")
    if (failure !is AssertionError && crash?.isInstance(failure) != true) throw failure
}
