package com.example.minimalphone.util

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.example.minimalphone.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException

private const val TAG = "FocusLiteStorage"
private const val RETRY_READ_MILLIS = 5_000L

/**
 * Runs [save] and returns whether it worked. A full disk must not end the process, which is also the
 * phone's home screen. [what] completes the sentence "Could not ..." in the log.
 */
suspend fun trySaving(what: String, save: suspend () -> Unit): Boolean = try {
    save()
    true
} catch (e: IOException) {
    Log.e(TAG, "Could not $what", e)
    false
}

/** Saves something the user just changed, and tells them if that failed. */
suspend fun Context.saveOrWarn(save: suspend () -> Unit) {
    if (!trySaving("save a change", save)) Toast.makeText(this, R.string.save_failed, Toast.LENGTH_LONG).show()
}

/** Keeps trying to read, instead of ending the process with the error. */
fun <T> Flow<T>.retryReading(): Flow<T> = retryWhen { cause, _ ->
    if (cause !is IOException) return@retryWhen false
    Log.e(TAG, "Could not read, trying again", cause)
    delay(RETRY_READ_MILLIS)
    true
}
