package com.example.minimalphone

import android.app.AppOpsManager
import android.app.Application
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Looper
import android.os.Process
import org.robolectric.Shadows.shadowOf
import java.io.File

/** Runs waiting main-thread work until [condition] holds, as repositories do slow work on other threads. */
fun eventually(what: String, timeoutMillis: Long = 15_000L, condition: () -> Boolean) {
    val until = System.nanoTime() + timeoutMillis * 1_000_000L
    while (true) {
        shadowOf(Looper.getMainLooper()).idle()
        if (condition()) return
        if (System.nanoTime() > until) throw AssertionError("Timed out waiting: $what")
        Thread.sleep(5)
    }
}

/** Installs an app whose main screen answers [filters], a plain launcher icon by default. */
fun Application.installApp(
    name: String,
    label: String = name,
    system: Boolean = false,
    filters: List<IntentFilter> = listOf(filter(Intent.ACTION_MAIN, Intent.CATEGORY_LAUNCHER)),
) {
    val app = ApplicationInfo().apply {
        packageName = name
        nonLocalizedLabel = label
        if (system) flags = flags or ApplicationInfo.FLAG_SYSTEM
    }
    val packages = shadowOf(packageManager)
    packages.installPackage(PackageInfo().apply { packageName = name; applicationInfo = app })
    val screen = ComponentName(name, "$name.Main")
    packages.addOrUpdateActivity(
        ActivityInfo().apply {
            packageName = name
            this.name = screen.className
            applicationInfo = app
            nonLocalizedLabel = label
            exported = true
        },
    )
    filters.forEach { packages.addIntentFilterForActivity(screen, it) }
}

fun filter(action: String, vararg categories: String) =
    IntentFilter(action).apply { categories.forEach(::addCategory) }

fun Context.setUsageAccess(allowed: Boolean) = shadowOf(getSystemService(AppOpsManager::class.java)).setMode(
    AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName,
    if (allowed) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_IGNORED,
)

fun Context.addUsageEvent(name: String, timeMillis: Long, type: Int) =
    shadowOf(getSystemService(UsageStatsManager::class.java)).addEvent(name, timeMillis, type)

/** Makes every later save fail with an IOException, as on a full disk. What was saved before stays readable. */
fun Context.fillStorage() = listOf("focuslite_settings", "focuslite_history").forEach { name ->
    // DataStore writes to this file first. A folder with something in it can be neither written nor removed.
    File(filesDir, "datastore/$name.preferences_pb.tmp/full").mkdirs()
}
