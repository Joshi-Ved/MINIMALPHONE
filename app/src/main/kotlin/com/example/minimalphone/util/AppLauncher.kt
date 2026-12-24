package com.example.minimalphone.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Opens an app like its launcher icon would. Returns false if it is gone or disabled. */
fun Context.launchApp(packageName: String): Boolean {
    val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
    return try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

/** Searches Google in [browser], or in whichever app handles web links if that is null. */
fun Context.searchGoogle(query: String, browser: String?): Boolean {
    val url = Uri.parse("https://www.google.com/search").buildUpon().appendQueryParameter("q", query).build()
    return openWebPage(url.toString(), browser)
}

/** Opens [url] in [browser], or in the default app if that is null. Returns false if nothing can open it. */
fun Context.openWebPage(url: String, browser: String?): Boolean {
    return try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(browser).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

/** Shows the phone's home screen, whichever launcher that is. */
fun Context.goHome() {
    startActivity(
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
