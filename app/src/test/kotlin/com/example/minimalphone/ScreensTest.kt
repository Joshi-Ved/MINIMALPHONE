package com.example.minimalphone

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.ClockStyle
import com.example.minimalphone.domain.model.DailyRecord
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.HomeSettings
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.ui.AppLimitsScreen
import com.example.minimalphone.ui.AppNavigation
import com.example.minimalphone.ui.AppSelectionScreen
import com.example.minimalphone.ui.ClockPickerScreen
import com.example.minimalphone.ui.DashboardScreen
import com.example.minimalphone.ui.FavouritesScreen
import com.example.minimalphone.ui.FocusScreen
import com.example.minimalphone.ui.HomeSwitchScreen
import com.example.minimalphone.ui.LimitDialog
import com.example.minimalphone.ui.MinuteSlider
import com.example.minimalphone.ui.SchedulesScreen
import com.example.minimalphone.ui.SetLimitScreen
import com.example.minimalphone.ui.StatsScreen
import com.example.minimalphone.ui.SwipeAppScreen
import com.example.minimalphone.ui.distractingSummary
import com.example.minimalphone.ui.rememberAccessibilityRequest
import com.example.minimalphone.ui.state.AppUiState
import com.example.minimalphone.ui.state.SetupStatus
import com.example.minimalphone.ui.theme.FocusLiteTheme
import com.example.minimalphone.util.todayStamp
import com.example.minimalphone.viewmodel.FocusViewModel
import com.example.minimalphone.viewmodel.Screen
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The app's own screens. The tall display keeps every row on screen, so tests need not scroll. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp")
class ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val apps = listOf(InstalledApp("insta", "Instagram"), InstalledApp("maps", "Maps"))
    private val today = LocalDate.now()
    private var backs = 0

    private fun show(content: @Composable () -> Unit) = compose.setContent { FocusLiteTheme { content() } }
    private fun click(text: String) = compose.onNodeWithText(text).performClick()
    private fun seen(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    @Test fun `app limits lists limited apps first and saves a new limit`() {
        val saved = mutableListOf<Pair<String, Int?>>()
        val state = AppUiState(
            blockableApps = apps, usage = usageOf("insta" to 12), settings = FocusSettings(appLimits = mapOf("insta" to 45)),
        )
        show { AppLimitsScreen(state, { name, minutes -> saved += name to minutes }, { backs++ }) }
        seen("12m used of 45m")
        click("Maps")
        seen("30m a day")
        click("Set limit")
        click("Instagram")
        click("Remove limit")
        assertEquals(listOf("maps" to 30, "insta" to null), saved)
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, backs)
    }

    @Test fun `a limit already used up warns that the app locks right now`() {
        val state = AppUiState(blockableApps = apps, usage = usageOf("maps" to 90))
        show { AppLimitsScreen(state, { _, _ -> }, {}) }
        click("Maps")
        compose.onNodeWithText("will lock right now until midnight", substring = true).assertIsDisplayed()
        seen("Lock for today")
        click("Cancel")
    }

    @Test fun `a locked app cannot be edited`() {
        val settings = FocusSettings(lockedDay = todayStamp(), lockedPackages = setOf("insta"))
        show { AppLimitsScreen(AppUiState(blockableApps = apps, settings = settings), { _, _ -> }, {}) }
        seen("Locked until midnight")
        compose.onNodeWithText("Instagram").assertIsNotEnabled()
    }

    @Test fun `app limits explains missing usage access and filters by name`() {
        val state = AppUiState(blockableApps = apps, setup = SetupStatus(usageAccess = false))
        show { AppLimitsScreen(state, { _, _ -> }, {}) }
        seen("Limits need usage access. Allow it from the Today tab.")
        compose.onNode(hasSetTextAction()).performTextInput("map")
        seen("Maps")
        compose.onNodeWithText("Instagram").assertDoesNotExist()
        compose.onNodeWithContentDescription("Clear search").performClick()
        seen("Instagram")
    }

    @Test fun `distracting apps reports ticks and mode changes`() {
        val events = mutableListOf<Any>()
        show { AppSelectionScreen(apps, FocusSettings(blockedPackages = setOf("insta")), { events += it }, { events += it }, {}) }
        click("Maps")
        click("Allow only ticked")
        assertEquals(listOf<Any>("maps", AppBlockMode.ALLOW_ONLY_WHITELIST), events)
        assertEquals("1 app", distractingSummary(FocusSettings(blockedPackages = setOf("insta"))))
        assertEquals("None chosen", distractingSummary(FocusSettings()))
        assertEquals("All except 0", distractingSummary(FocusSettings(blockMode = AppBlockMode.ALLOW_ONLY_WHITELIST)))
    }

    @Test fun `focus starts with the chosen plan`() {
        var plan: Triple<Int, Int, Int>? = null
        var opened: Screen? = null
        val switched = mutableListOf<String>()
        show {
            FocusScreen(
                state = AppUiState(),
                onStart = { focus, rest, rounds -> plan = Triple(focus, rest, rounds) },
                onEnd = {},
                onOpen = { opened = it },
                onPauseChange = { switched += "pause $it" },
                onAlwaysBlockChange = { switched += "always $it" },
            )
        }
        click("45 min")
        click("2")
        click("10 min")
        click("Start 1h 40m session")
        assertEquals(Triple(45, 10, 2), plan)
        seen("Nothing is blocked until you choose some")
        click("Choose apps")
        assertEquals(Screen.BLOCK_LIST, opened)
        click("Pause before opening")
        click("Always block")
        assertEquals(listOf("pause true", "always true"), switched)
    }

    @Test fun `a running session ends only after confirming`() {
        var ended = 0
        val session = FocusSession(System.currentTimeMillis(), 25, 5, 2)
        show { FocusScreen(AppUiState(settings = FocusSettings(focusSession = session)), { _, _, _ -> }, { ended++ }, {}, {}, {}) }
        seen("Focus 1 of 2")
        click("End session")
        click("Keep going")
        assertEquals(0, ended)
        click("End session")
        compose.onAllNodesWithText("End session")[1].performClick()
        assertEquals(1, ended)
    }

    @Test fun `the daily limit is saved as shown`() {
        var saved = 0
        show { SetLimitScreen(135, { saved = it }, {}) }
        seen("2h 15m")
        click("Save limit")
        assertEquals(135, saved)
    }

    @Test fun `the buttons beside the slider step to the next round value and stop at the ends`() {
        var minutes by mutableIntStateOf(37)
        show { MinuteSlider(minutes, { minutes = it }, step = 15, max = 60, label = "Limit") }
        fun step(name: String) = compose.onNodeWithContentDescription("15 minutes $name")
        step("less").performClick()
        assertEquals(30, minutes)
        step("less").performClick()
        step("less").assertIsNotEnabled()
        repeat(3) { step("more").performClick() }
        assertEquals(60, minutes)
        step("more").assertIsNotEnabled()
    }

    @Test fun `a limit promises only what works without accessibility`() {
        var accessibility by mutableStateOf(false)
        val app = InstalledApp("com.instagram.android", "Instagram")
        show { LimitDialog(app, null, 0, accessibility, protectLocks = true, {}, {}) }
        compose.onNodeWithText("Until then", substring = true).assertDoesNotExist()
        accessibility = true
        seen("Until then, its website is blocked too, and it and FocusLite can't be uninstalled.")
    }

    @Test fun `ticked apps come first, without moving while they are tapped`() {
        var settings by mutableStateOf(FocusSettings(blockedPackages = setOf("maps")))
        show { AppSelectionScreen(apps, settings, { settings = settings.copy(blockedPackages = settings.blockedPackages + it) }, {}, {}) }
        fun top(name: String) = compose.onNodeWithText(name).fetchSemanticsNode().positionInRoot.y
        assertTrue(top("Maps") < top("Instagram"))
        click("Instagram")
        assertTrue(top("Maps") < top("Instagram"))
        compose.onNode(hasSetTextAction()).performTextInput("zzz")
        seen("No app matches “zzz”.")
    }

    @Test fun `tapping a most used app sets its limit, unless it is essential or locked`() {
        val saved = mutableListOf<Pair<String, Int?>>()
        val all = apps + InstalledApp("dialer", "Phone")
        val state = AppUiState(
            apps = all, blockableApps = apps, weekByPackage = all.associate { it.packageName to 7_200_000L },
            settings = FocusSettings(lockedDay = todayStamp(), lockedPackages = setOf("maps")),
        )
        show { StatsScreen(state, {}, { name, minutes -> saved += name to minutes }, {}) }
        compose.onNodeWithText("Phone").assertIsNotEnabled()
        compose.onNodeWithText("Maps").assertIsNotEnabled()
        click("Instagram")
        compose.onNodeWithContentDescription("5 minutes more").performClick()
        click("Set limit")
        assertEquals(listOf("insta" to 35), saved)
    }

    // The dialog has a text field, which never settles under Robolectric. See ScheduleDialogTest in androidTest.
    @Test fun `saved schedules show their times and days, and can be switched off`() {
        val saved = mutableListOf<FocusSchedule>()
        val weekend = FocusSchedule("7", "Rest", 600, 660, setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
        val oneDay = FocusSchedule("8", "Gym", 700, 760, setOf(DayOfWeek.MONDAY), enabled = false)
        show { SchedulesScreen(FocusSettings(schedules = listOf(weekend, oneDay)), { saved += it }, {}, {}) }
        seen("10:00 to 11:00, weekends")
        compose.onNode(hasText("11:40 to 12:40", substring = true)).assertIsDisplayed()
        compose.onNodeWithContentDescription("Rest").performClick()
        assertEquals(listOf(weekend.copy(enabled = false)), saved)
    }

    @Test fun `stats ask for access, and with it show the week, streaks and top apps`() {
        val history = (1L..3L).map { DailyRecord(today.minusDays(it), 30, 1, 60) } + DailyRecord(today, 90, 2, 120)
        var loads = 0
        val state = AppUiState(history = history, apps = apps, weekByPackage = mapOf("insta" to 7_200_000L, "maps" to 1_000L))
        show { StatsScreen(state, { loads++ }, { _, _ -> }, {}) }
        seen("1h 30m")
        seen("Today · 2 unlocks")
        seen("Current streak")
        compose.onAllNodesWithText("3 days").assertCountEquals(2)
        seen("Instagram")
        compose.onNodeWithText("Maps").assertDoesNotExist()
        val yesterday = today.minusDays(1).dayOfWeek.name.lowercase().replaceFirstChar(Char::uppercase)
        compose.onNodeWithContentDescription("$yesterday, 30m").performClick()
        compose.onNodeWithText("1 unlock", substring = true).assertIsDisplayed()
        assertEquals(1, loads)
    }

    @Test fun `stats without access offer the settings page and have no data`() {
        var opened = 0
        show { StatsScreen(AppUiState(setup = SetupStatus(usageAccess = false)), {}, { _, _ -> }, { opened++ }) }
        seen("No data")
        click("Allow usage access")
        assertEquals(1, opened)
    }

    @Test fun `the system home screen cannot be chosen during the first day`() {
        var opened = 0
        val first = AppUiState(settings = FocusSettings(homeSinceMillis = System.currentTimeMillis()))
        show { HomeSwitchScreen(first, { opened++ }, {}) }
        compose.onNodeWithText("System").assertIsNotEnabled()
        assertEquals(0, opened)
    }

    @Test fun `FocusLite can be chosen when it is not the home screen`() {
        var opened = 0
        show { HomeSwitchScreen(AppUiState(setup = SetupStatus(defaultHome = false)), { opened++ }, {}) }
        click("System")
        assertEquals("already in use", 0, opened)
        click("FocusLite")
        assertEquals(1, opened)
    }

    @Test fun `the clock picker marks the clock in use and changes options`() {
        var home = HomeSettings(clockStyle = ClockStyle.ANALOG_HANDS)
        show { ClockPickerScreen(home, { home = it(home) }, {}) }
        compose.onNodeWithText("In use").assertIsNotEnabled()
        click("Show seconds")
        click("Show date")
        click("24-hour time")
        assertEquals(HomeSettings(ClockStyle.ANALOG_HANDS, use24Hour = false, showSeconds = true, showDate = false), home)
    }

    @Test fun `favourites stop at the maximum and drop uninstalled apps`() {
        val many = (1..8).map { InstalledApp("p$it", "App $it") }
        var home = HomeSettings(favourites = many.take(7).map { it.packageName } + "gone")
        show { FavouritesScreen(AppUiState(apps = many, settings = FocusSettings(home = home)), { home = it(home) }, {}) }
        seen("7 of 7. They appear in the order you tick them.")
        compose.onNodeWithText("App 8").assertIsNotEnabled()
        click("App 1")
        assertEquals((2..7).map { "p$it" }, home.favourites)
    }

    @Test fun `a swipe can be given an app or nothing, and closes the screen`() {
        val chosen = mutableListOf<String?>()
        show { SwipeAppScreen("Swipe left opens", apps, "maps", { chosen += it }, { backs++ }) }
        click("Instagram")
        click("Nothing")
        assertEquals(listOf("insta", null), chosen)
        assertEquals(2, backs)
    }

    @Test fun `every screen opens from the tabs and settings rows`() {
        val app: Application = compose.activity.application
        app.setUsageAccess(true)
        app.installApp("insta", "Instagram")
        val viewModel = FocusViewModel(app)
        show { AppNavigation(viewModel) }
        fun at(screen: Screen) = eventually("$screen opens") { viewModel.uiState.value.screen == screen }
        fun openAndReturn(tab: Screen, vararg rows: Pair<String, Screen>) = rows.forEach { (row, screen) ->
            click(row)
            at(screen)
            compose.onNodeWithContentDescription("Back").performClick()
            at(tab)
        }
        openAndReturn(Screen.TODAY, "Daily limit" to Screen.SET_LIMIT, "App limits" to Screen.APP_LIMITS)
        eventually("the first reading") { viewModel.uiState.value.usage != null }
        openAndReturn(Screen.TODAY, "Choose distracting apps" to Screen.BLOCK_LIST)
        click("Focus")
        at(Screen.FOCUS)
        openAndReturn(Screen.FOCUS, "Choose apps" to Screen.BLOCK_LIST, "Schedules" to Screen.SCHEDULES)
        click("Pause before opening")
        eventually("the pause is on") { viewModel.uiState.value.settings.pauseEnabled }
        click("Settings")
        at(Screen.SETTINGS)
        openAndReturn(Screen.SETTINGS, "Clock" to Screen.CLOCK, "Switch home screen" to Screen.HOME_SWITCH)
        click("Prevent uninstalling")
        seen("Allow accessibility access?")
        click("Not now")
        click("Favourites, wallpaper and gestures")
        at(Screen.HOME_SETUP)
        listOf("Favourite apps" to Screen.FAVOURITES, "Swipe left" to Screen.SWIPE_LEFT, "Swipe right" to Screen.SWIPE_RIGHT)
            .forEach { (row, screen) ->
                click(row)
                at(screen)
                compose.onNodeWithContentDescription("Back").performClick()
                at(Screen.HOME_SETUP)
            }
        click("Show my wallpaper")
        eventually("the wallpaper is off") { !viewModel.uiState.value.settings.home.showWallpaper }
        click("Use a plain black wallpaper")
        seen("Replace your wallpaper?")
        click("Cancel")
        compose.onNodeWithContentDescription("Back").performClick()
        click("Stats")
        at(Screen.STATS)
        compose.onAllNodes(hasText("Focus")).onFirst().performClick()
        at(Screen.FOCUS)
        click("Today")
        at(Screen.TODAY)
        seen("Unlocks")
        seen("Finish setting up")
        click("Use as home screen")
        at(Screen.HOME_SWITCH)
        assertNull(viewModel.uiState.value.settings.focusSession)
    }

    @Test fun `accessibility opens only after agreeing, and can be turned off again`() {
        var opened = 0
        var turnedOff = 0
        var isOn by mutableStateOf(false)
        show { Button(onClick = rememberAccessibilityRequest(isOn, { opened++ }, { turnedOff++ })) { Text("Accessibility") } }
        click("Accessibility")
        seen("Nothing it reads is stored or leaves your phone.")
        seen("Payment apps such as Google Pay may refuse to pay while this is on. Blocking apps works without it.")
        click("Not now")
        compose.onNodeWithText("Agree").assertDoesNotExist()
        assertEquals(0, opened)
        click("Accessibility")
        click("Agree")
        assertEquals(1, opened)

        isOn = true
        click("Accessibility")
        click("Keep on")
        assertEquals(0, turnedOff)
        click("Accessibility")
        click("Turn off")
        assertEquals(1, turnedOff)
        assertEquals(1, opened)
    }

    @Test fun `accessibility and the home screen are optional, so their absence is not listed as unfinished setup`() {
        val viewModel = FocusViewModel(ApplicationProvider.getApplicationContext())
        show { DashboardScreen(AppUiState(setup = SetupStatus(accessibility = false, defaultHome = false)), viewModel) }
        compose.onNodeWithText("Finish setting up").assertDoesNotExist()
    }
}
