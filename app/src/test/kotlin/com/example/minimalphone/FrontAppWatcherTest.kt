package com.example.minimalphone

import android.app.Application
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.FrontScreen
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.service.FocusGuard
import com.example.minimalphone.service.FrontAppWatcher
import com.example.minimalphone.service.PausePasses
import com.example.minimalphone.ui.block.BlockActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/** Blocking without the accessibility service. */
@RunWith(RobolectricTestRunner::class)
class FrontAppWatcherTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val usage = FakeUsageRepository()
    private val settings = FakeSettingsRepository(FocusSettings(blockedPackages = setOf("social"), premiumEnabled = true))
    private val apps = FakeAppsRepository(listOf(InstalledApp("social", "Social"), InstalledApp("maps", "Maps")))
    private val passes = PausePasses()
    private val notCovered = mutableListOf<String>()
    private val watcher = FrontAppWatcher(app, settings, usage, FocusGuard(settings, usage, apps, passes)) { name, _ ->
        notCovered += name
    }

    private fun open(name: String?) { usage.front = name?.let { FrontScreen(it, "Main") } }
    private fun look(): Long = runBlocking { watcher.check() }
    private fun coveredBy() = shadowOf(app).nextStartedActivity?.component?.className
    private fun letPass(seconds: Long) = ShadowSystemClock.advanceBy(Duration.ofSeconds(seconds))

    @Test fun `covers a blocked app and leaves others alone`() {
        open("maps")
        look()
        assertNull(coveredBy())
        open("social")
        look()
        assertEquals(BlockActivity::class.java.name, coveredBy())
    }

    @Test fun `tries again after three seconds, and then asks for a notification once`() {
        open("social")
        look()
        look()
        coveredBy()
        assertNull("not every second", coveredBy())
        repeat(3) {
            letPass(3)
            look()
        }
        assertEquals(listOf("social"), notCovered)
    }

    @Test fun `once the block screen is in front, a new visit starts afresh`() {
        repeat(3) {
            open("social")
            look()
            open(app.packageName)
            look()
        }
        assertEquals(emptyList<String>(), notCovered)
    }

    @Test fun `a limit takes effect in the middle of use`() {
        settings.state.value = FocusSettings(appLimits = mapOf("social" to 1))
        usage.today = usageOf("social" to 0)
        open("social")
        look()
        assertNull(coveredBy())
        usage.today = usageOf("social" to 1)
        letPass(31)
        look()
        assertEquals(BlockActivity::class.java.name, coveredBy())
    }

    @Test fun `the pause shows on opening, and not again after it was waited out`() {
        settings.state.value = FocusSettings(blockedPackages = setOf("social"), pauseEnabled = true)
        open("social")
        look()
        assertEquals(BlockActivity::class.java.name, coveredBy())
        open(app.packageName)
        look()
        passes.grant("social")
        open("social")
        look()
        assertNull(coveredBy())
    }

    @Test fun `rests while the screen is off, without usage access and when nothing can be blocked`() {
        open("social")
        settings.state.value = FocusSettings()
        assertEquals(3_000L, look())
        settings.state.value = FocusSettings(blockedPackages = setOf("social"), premiumEnabled = true)
        usage.hasAccess = false
        assertEquals(3_000L, look())
        usage.hasAccess = true
        shadowOf(app.getSystemService(PowerManager::class.java)).turnScreenOn(false)
        assertEquals(3_000L, look())
        assertNull(coveredBy())
        shadowOf(app.getSystemService(PowerManager::class.java)).turnScreenOn(true)
        assertEquals(1_000L, look())
        assertEquals(BlockActivity::class.java.name, coveredBy())
    }
}
