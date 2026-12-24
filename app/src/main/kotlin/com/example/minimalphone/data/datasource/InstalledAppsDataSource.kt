package com.example.minimalphone.data.datasource

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import com.example.minimalphone.domain.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** Reads installed apps from Android, and notices when apps are installed, updated or removed. */
class InstalledAppsDataSource(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    private class Cached<T>(val generation: Int, val loadedAtMillis: Long, val value: T)

    /** Goes up each time an app is installed, updated or removed. */
    private val _generation = MutableStateFlow(0)
    val generation: StateFlow<Int> = _generation.asStateFlow()

    @Volatile private var appsCache: Cached<List<InstalledApp>>? = null
    @Volatile private var essentialCache: Cached<EssentialPackages>? = null

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = _generation.update { it + 1 }
        }
        // Lives as long as the process, like this data source.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** Cached: this is read several times a minute, and loading every label is slow. */
    suspend fun getLaunchableApps(): List<InstalledApp> {
        val generation = _generation.value
        appsCache?.takeIf { it.generation == generation }?.let { return it.value }
        return withContext(Dispatchers.IO) {
            loadLaunchableApps().also { appsCache = Cached(generation, System.currentTimeMillis(), it) }
        }
    }

    /** Packages that may never be blocked. Cached for a minute, or until an app changes. */
    suspend fun getEssentialPackages(): EssentialPackages {
        val generation = _generation.value
        val now = System.currentTimeMillis()
        essentialCache
            // The default dialer or keyboard can change without any package changing.
            ?.takeIf { it.generation == generation && now - it.loadedAtMillis in 0..ESSENTIAL_TTL_MILLIS }
            ?.let { return it.value }
        return withContext(Dispatchers.IO) {
            loadEssentialPackages().also { essentialCache = Cached(generation, now, it) }
        }
    }

    /** Phone, messages, camera and browser, where the phone has them. */
    suspend fun suggestFavourites(): List<String> = withContext(Dispatchers.IO) {
        listOfNotNull(
            defaultDialer(),
            Telephony.Sms.getDefaultSmsPackage(context),
            resolveDefault(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
            defaultBrowser(),
        ).distinct()
    }

    /** The browser that opens web links, or null if there is none or the phone asks each time. */
    suspend fun defaultBrowser(): String? = withContext(Dispatchers.IO) {
        resolveDefault(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))
    }

    private fun loadLaunchableApps(): List<InstalledApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val resolveInfos = packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)

        // Only apps with a launcher icon. getLaunchIntentForPackage would also return hidden system
        // screens, such as Samsung's in-call screen, which must never be blocked.
        return resolveInfos
            .mapNotNull { resolveInfo ->
                val packageName = resolveInfo.activityInfo?.packageName ?: return@mapNotNull null
                if (packageName == context.packageName) return@mapNotNull null
                InstalledApp(
                    packageName = packageName,
                    label = resolveInfo.loadLabel(packageManager).toString(),
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun loadEssentialPackages(): EssentialPackages {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homeApps = packagesFor(homeIntent)
        @Suppress("DEPRECATION")
        val otherHomeScreens = packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_ALL)
            .map { it.activityInfo }
            // Settings has a stand-in home screen that the phone shows while it starts up.
            .filter { it.packageName != context.packageName && it.packageName != "com.android.settings" }
            .map { it.packageName to (it.targetActivity ?: it.name) }
            .toSet()
        val dialers = packagesFor(Intent(Intent.ACTION_DIAL), systemOnly = true) + listOfNotNull(defaultDialer())
        val callApps = dialers + CALL_SCREENS
        val settings = packagesFor(Intent(Settings.ACTION_SETTINGS), systemOnly = true)
        val keyboards = (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .enabledInputMethodList.map { it.packageName }

        return EssentialPackages(
            homeApps = homeApps,
            otherHomeScreens = otherHomeScreens,
            callApps = callApps,
            all = homeApps + callApps + settings + keyboards + ALWAYS_ESSENTIAL + context.packageName,
        )
    }

    private fun packagesFor(intent: Intent, systemOnly: Boolean = false): Set<String> {
        @Suppress("DEPRECATION")
        return packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .mapNotNull { it.activityInfo }
            .filter { !systemOnly || it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
            .map { it.packageName }
            .toSet()
    }

    private fun resolveDefault(intent: Intent): String? {
        @Suppress("DEPRECATION")
        val resolved = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        // "android" is the system's app chooser, meaning no default is set.
        return resolved?.activityInfo?.packageName?.takeIf { it != "android" }
    }

    private fun defaultDialer(): String? =
        (context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager)?.defaultDialerPackage

    private companion object {
        const val ESSENTIAL_TTL_MILLIS = 60_000L

        /** Some makers show calls in a separate app from the dialer. */
        val CALL_SCREENS = setOf("com.samsung.android.incallui", "com.android.incallui")

        val ALWAYS_ESSENTIAL = setOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.emergency",
        )
    }
}

/** Apps that must never be blocked, or the phone could not make calls or be used at all. */
class EssentialPackages(
    val homeApps: Set<String>,
    /** Package and class name of each launcher's home screen, apart from FocusLite's own. */
    val otherHomeScreens: Set<Pair<String, String>>,
    val callApps: Set<String>,
    val all: Set<String>,
)
