package com.example.minimalphone

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.minimalphone.ui.home.HomeActivity
import com.example.minimalphone.viewmodel.Screen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What only a real Android system can show: the app starts, stores a change, and works as a launcher. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun a_setting_changed_on_screen_is_saved() {
        val settings = context.appContainer.settingsRepository
        runBlocking { settings.setPauseEnabled(false) }
        ActivityScenario.launch<MainActivity>(MainActivity.intent(context, Screen.SETTINGS)).use {
            compose.waitUntilAtLeastOneExists(hasText("Pause before opening"), 15_000)
            compose.onNodeWithText("Pause before opening").performScrollTo().performClick()
            compose.waitUntil(15_000) { runBlocking { settings.observeSettings().first().pauseEnabled } }
        }
        runBlocking { settings.setPauseEnabled(false) }
    }

    @Test
    fun the_home_screen_opens_and_lists_installed_apps() {
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasText("All apps"), 15_000)
        }
        assertTrue(runBlocking { context.appContainer.appsRepository.getLaunchableApps() }.isNotEmpty())
    }
}
