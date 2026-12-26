package com.example.minimalphone

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import com.example.minimalphone.domain.model.BlockKind
import com.example.minimalphone.domain.model.BlockReason
import com.example.minimalphone.domain.model.ClockStyle
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.HomeSettings
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.service.FocusGuard
import com.example.minimalphone.ui.block.BlockActivity
import com.example.minimalphone.ui.block.BlockedScreen
import com.example.minimalphone.ui.block.PauseScreen
import com.example.minimalphone.ui.clock.Clock
import com.example.minimalphone.ui.home.HomeActivity
import com.example.minimalphone.ui.home.AppActions
import com.example.minimalphone.ui.home.HomeBackground
import com.example.minimalphone.ui.home.HomeScreen
import com.example.minimalphone.ui.home.HomeUiState
import com.example.minimalphone.ui.home.HomeUsage
import com.example.minimalphone.ui.theme.FocusLiteTheme
import com.example.minimalphone.util.todayStamp
import com.example.minimalphone.viewmodel.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.time.DayOfWeek
import java.time.LocalDate

/** The launcher, the clocks and the screens that cover a blocked app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1200dp")
class HomeAndBlockTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application get() = compose.activity.application
    private val insta = InstalledApp("insta", "Instagram")
    private val maps = InstalledApp("maps", "Maps")
    private val done = mutableListOf<String>()

    private fun show(content: @Composable () -> Unit) = compose.setContent { FocusLiteTheme { content() } }
    private fun seen(text: String) = compose.onNodeWithText(text, substring = true).assertIsDisplayed()

    /** What Android does when a screen that is already open is opened again. */
    private fun ComponentActivity.receive(intent: Intent) {
        ReflectionHelpers.callInstanceMethod<Unit>(this, "onNewIntent", ClassParameter.from(Intent::class.java, intent))
    }

    private fun showHome(settings: FocusSettings = FocusSettings(), usage: HomeUsage = HomeUsage.Ready(30), listOpen: Boolean = false) =
        show {
            HomeScreen(
                state = HomeUiState(settings, listOf(insta, maps), listOf(maps), usage, blockable = setOf("insta", "maps")),
                appListOpen = listOpen,
                onAppListOpenChange = { done += "list $it" },
                actions = AppActions(
                    open = { done += "open $it" },
                    toggleFavourite = { done += "favourite $it" },
                    setLimit = { name, minutes -> done += "limit $name $minutes" },
                    showInfo = { done += "info $it" },
                ),
                onSearchWeb = { done += "web $it" },
                onLockPhone = { done += "lock" },
                onOpenScreen = { done += "screen $it" },
            )
        }

    @Test fun `home shows time left today and opens favourites, all apps and focus`() {
        showHome(FocusSettings(dailyLimitMinutes = 60))
        seen("30m today · 30m left")
        compose.onNodeWithText("Maps").performClick()
        compose.onNodeWithText("All apps").performClick()
        compose.onNodeWithText("Focus").performClick()
        assertEquals(listOf("open maps", "list true", "screen ${Screen.FOCUS}"), done)
    }

    private fun hold(name: String) = compose.onNodeWithText(name).performTouchInput { longClick() }

    @Test fun `touching and holding an app offers favourites, a limit and app info`() {
        showHome(FocusSettings(appLimits = mapOf("maps" to 45)), HomeUsage.Ready(90, mapOf("maps" to 40)))
        hold("Maps")
        compose.onNodeWithText("Remove from favourites").performClick()
        hold("Maps")
        compose.onNodeWithText("App info").performClick()
        hold("Maps")
        compose.onNodeWithText("Change limit").performClick()
        seen("45m a day")
        compose.onNodeWithContentDescription("5 minutes less").performClick()
        compose.onNodeWithText("Lock for today").performClick()
        assertEquals(listOf("favourite maps", "info maps", "limit maps 40"), done)
    }

    @Test fun `a locked app's limit cannot be changed from the home screen`() {
        showHome(FocusSettings(lockedDay = todayStamp(), lockedPackages = setOf("maps"), appLimits = mapOf("maps" to 5)))
        hold("Maps")
        seen("App info")
        compose.onNodeWithText("Change limit").assertDoesNotExist()
    }

    @Test fun `home says when the limit is reached and an app is locked`() {
        showHome(FocusSettings(dailyLimitMinutes = 10, lockedDay = todayStamp(), lockedPackages = setOf("maps")))
        seen("limit reached")
        seen("Locked today")
    }

    @Test fun `home without usage access offers to set it up`() {
        showHome(usage = HomeUsage.NoAccess)
        compose.onNodeWithText("Set up screen-time tracking").performClick()
        assertEquals(listOf("screen ${Screen.TODAY}"), done)
    }

    @Test fun `home gestures do what was set up`() {
        showHome(FocusSettings(home = HomeSettings(swipeLeftPackage = "l", swipeRightPackage = "r", doubleTapToLock = true)))
        fun gesture(from: Offset, to: Offset) = compose.onRoot().performTouchInput { swipe(from, to, 200) }
        val middle = Offset(200f, 60f)
        gesture(Offset(350f, 60f), Offset(50f, 60f))
        gesture(Offset(50f, 60f), Offset(350f, 60f))
        gesture(Offset(200f, 500f), Offset(200f, 100f))
        compose.onRoot().performTouchInput { doubleClick(middle) }
        compose.onRoot().performTouchInput { longClick(middle) }
        assertEquals(listOf("open l", "open r", "list true", "lock", "screen ${Screen.HOME_SETUP}"), done)
    }

    @Test fun `the app list opens a clear match by itself and offers Google for the rest`() {
        showHome(listOpen = true)
        val field = compose.onNode(hasSetTextAction())
        field.performTextInput("inst")
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals("open insta", done.last())
        field.performTextInput("ead of this")
        compose.onNodeWithText("Search Google for", substring = true).performClick()
        assertEquals("web instead of this", done.last())
        field.performImeAction()
        assertEquals("web instead of this", done.last())
        compose.onNodeWithContentDescription("Close app list").performClick()
        assertEquals("list false", done.last())
    }

    @Test fun `every clock draws in both hour formats`() {
        val styles = ClockStyle.entries
        var index by mutableIntStateOf(0)
        // The Swiss clock redraws every frame while showing seconds, so it would never become idle.
        show { Clock(styles[index / 2], use24Hour = index % 2 == 0, showSeconds = styles[index / 2] != ClockStyle.ANALOG_SWISS) }
        for (i in 0 until styles.size * 2) {
            compose.runOnUiThread { index = i }
            compose.waitForIdle()
            compose.onNodeWithContentDescription(":", substring = true).assertExists(styles[i / 2].name)
        }
    }

    @Test fun `the plain background shows its content`() {
        show { HomeBackground(onWallpaper = false, visible = true) { Text("inside") } }
        seen("inside")
    }

    private fun showBlocked(kind: BlockKind, settings: FocusSettings = FocusSettings(), host: String? = null, name: String = "insta") = show {
        BlockedScreen("Instagram", name, BlockReason(kind, "Bedtime"), settings, { done += "leave" }, host, { done += "tab" })
    }

    @Test fun `a locked app says when it opens again and leads home`() {
        showBlocked(BlockKind.APP_LIMIT)
        seen("Instagram is locked for today")
        seen("Opens again in")
        compose.onNodeWithText("Go to home screen").performClick()
        compose.onNodeWithText("Open a new tab").performClick()
        assertEquals(listOf("leave", "tab"), done)
    }

    @Test fun `a locked website names both the site and its app`() {
        showBlocked(BlockKind.APP_LIMIT, host = "instagram.com")
        seen("instagram.com is locked for today")
        seen("You've used all of today's time for Instagram")
    }

    @Test fun `the daily limit screen names the limit`() {
        showBlocked(BlockKind.DAILY_LIMIT, FocusSettings(dailyLimitMinutes = 90))
        seen("1h 30m screen-time limit")
    }

    @Test fun `a focus session shows its countdown`() {
        showBlocked(BlockKind.FOCUS_SESSION, FocusSettings(focusSession = FocusSession(System.currentTimeMillis(), 25, 5, 1)))
        seen("You're focusing")
        seen(" left")
    }

    @Test fun `a schedule shows its name and end`() {
        val allDay = FocusSchedule("1", "Bedtime", 0, 1_439, DayOfWeek.entries.toSet())
        showBlocked(BlockKind.SCHEDULE, FocusSettings(schedules = listOf(allDay)))
        seen("Bedtime")
        seen("Until 23:59")
    }

    @Test fun `ended sessions and schedules say so`() {
        var kind by mutableStateOf(BlockKind.SCHEDULE)
        show { BlockedScreen("Instagram", "insta", BlockReason(kind, "Bedtime"), FocusSettings(), {}) }
        seen("This schedule has ended")
        compose.runOnUiThread { kind = BlockKind.FOCUS_SESSION }
        seen("This round is over")
        compose.runOnUiThread { kind = BlockKind.BLOCK_LIST }
        seen("on your block list")
    }

    @Test fun `removal explains whether the app or FocusLite is kept`() {
        var name by mutableStateOf("insta")
        show { BlockedScreen("Instagram", name, BlockReason(BlockKind.REMOVAL), FocusSettings(), {}) }
        seen("It can't be uninstalled until midnight")
        compose.runOnUiThread { name = app.packageName }
        seen("FocusLite can't be removed or turned off")
    }

    @Test fun `the pause opens the app only after ten seconds`() {
        show { PauseScreen("Instagram", { done += "open" }, { done += "leave" }) }
        compose.onNodeWithText("Open Instagram in", substring = true).assertIsNotEnabled()
        compose.mainClock.advanceTimeBy(11_000)
        compose.onNodeWithText("Open Instagram").assertIsEnabled().performClick()
        compose.onNodeWithText("Not now").performClick()
        assertEquals(listOf("open", "leave"), done)
    }

    @Test fun `the block activity shows the request, takes a new one and closes when hidden`() {
        val first = BlockActivity.intent(app, "insta", BlockReason(BlockKind.BLOCK_LIST))
        ActivityScenario.launch<BlockActivity>(first).use { scenario ->
            compose.waitUntil(15_000) { runCatching { seen("on your block list") }.isSuccess }
            val site = FocusGuard.SiteBlock("insta", "www.instagram.com", BlockReason(BlockKind.BLOCK_LIST))
            scenario.onActivity { it.receive(BlockActivity.siteIntent(app, site, "browser")) }
            compose.waitUntil(15_000) { runCatching { seen("instagram.com is blocked") }.isSuccess }
            compose.onNodeWithText("Go to home screen").performClick()
            scenario.onActivity { assertTrue(it.isFinishing) }
        }
    }

    @Test fun `the block activity closes at once without a request`() {
        ActivityScenario.launch<BlockActivity>(Intent(app, BlockActivity::class.java)).use {
            assertEquals(Lifecycle.State.DESTROYED, it.state)
        }
    }

    @Test fun `the home activity loads and shows the date`() {
        ActivityScenario.launch(HomeActivity::class.java).use {
            val day = LocalDate.now().dayOfMonth.toString()
            compose.waitUntil(15_000) { runCatching { seen("$day ") }.isSuccess }
        }
    }

    @Test fun `the main activity opens the requested screen, also when already open`() {
        ActivityScenario.launch<MainActivity>(MainActivity.intent(app, Screen.TODAY)).use { scenario ->
            compose.waitUntil(15_000) { runCatching { seen("Lock at the daily limit") }.isSuccess }
            scenario.onActivity { it.receive(MainActivity.intent(app, Screen.STATS)) }
            compose.waitUntil(15_000) { runCatching { seen("Current streak") }.isSuccess }
        }
    }
}
