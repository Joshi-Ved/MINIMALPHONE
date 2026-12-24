package com.example.minimalphone.ui.block

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.minimalphone.appContainer
import com.example.minimalphone.domain.model.BlockKind
import com.example.minimalphone.domain.model.BlockReason
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.service.FocusGuard
import com.example.minimalphone.ui.theme.FocusLiteTheme
import com.example.minimalphone.util.goHome
import com.example.minimalphone.util.launchApp
import com.example.minimalphone.util.openWebPage

/** Covers a blocked app. Every way out leads to the home screen, never back to the app. */
class BlockActivity : ComponentActivity() {

    /** [host] and [browser] are set when a website is blocked rather than an app. */
    private data class Request(
        val packageName: String,
        val reason: BlockReason,
        val host: String?,
        val browser: String?,
    )

    private var request by mutableStateOf<Request?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        request = intent.toRequest() ?: run {
            finish()
            return
        }

        setContent {
            FocusLiteTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    BackHandler(onBack = ::leave)
                    val settings by appContainer.settingsRepository.observeSettings()
                        .collectAsStateWithLifecycle(FocusSettings())
                    request?.let { (packageName, reason, host, browser) ->
                        key(packageName, reason, host) {
                            if (reason.kind == BlockKind.PAUSE) {
                                PauseScreen(
                                    appName = appName(packageName),
                                    onOpen = { openAfterPause(packageName) },
                                    onLeave = ::leave,
                                )
                            } else {
                                BlockedScreen(
                                    appName = appName(packageName),
                                    host = host,
                                    packageName = packageName,
                                    reason = reason,
                                    settings = settings,
                                    onLeave = ::leave,
                                    onNewTab = browser?.let { { openNewTab(it) } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.toRequest()?.let { request = it }
    }

    override fun onStop() {
        super.onStop()
        // A block screen left behind would show an old reason the next time it is seen.
        if (!isChangingConfigurations) finish()
    }

    private fun leave() {
        goHome()
        finish()
    }

    /** Without this, the browser would keep reopening on the blocked page. */
    private fun openNewTab(browser: String) {
        if (!openWebPage("https://www.google.com", browser)) goHome()
        finish()
    }

    private fun openAfterPause(packageName: String) {
        appContainer.pausePasses.grant(packageName)
        if (!launchApp(packageName)) goHome()
        finish()
    }

    private fun appName(packageName: String): String = runCatching {
        packageManager.getApplicationInfo(packageName, 0).loadLabel(packageManager).toString()
    }.getOrDefault("This app")

    private fun Intent.toRequest(): Request? {
        val packageName = getStringExtra(EXTRA_PACKAGE) ?: return null
        val kind = BlockKind.entries.firstOrNull { it.name == getStringExtra(EXTRA_KIND) } ?: return null
        val reason = BlockReason(kind, getStringExtra(EXTRA_SCHEDULE).orEmpty())
        return Request(packageName, reason, getStringExtra(EXTRA_HOST), getStringExtra(EXTRA_BROWSER))
    }

    companion object {
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_SCHEDULE = "schedule"
        private const val EXTRA_HOST = "host"
        private const val EXTRA_BROWSER = "browser"

        /** Returns an intent that covers a blocked website open in [browser]. */
        fun siteIntent(context: Context, site: FocusGuard.SiteBlock, browser: String): Intent =
            intent(context, site.packageName, site.reason)
                .putExtra(EXTRA_HOST, site.host.removePrefix("www.").removePrefix("m."))
                .putExtra(EXTRA_BROWSER, browser)

        /** Returns an intent that covers [packageName] and shows [reason]. */
        fun intent(context: Context, packageName: String, reason: BlockReason): Intent =
            Intent(context, BlockActivity::class.java)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_KIND, reason.kind.name)
                .putExtra(EXTRA_SCHEDULE, reason.scheduleName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
