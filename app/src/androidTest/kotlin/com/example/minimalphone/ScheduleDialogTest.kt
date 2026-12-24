package com.example.minimalphone

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.ui.SchedulesScreen
import com.example.minimalphone.ui.theme.FocusLiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek

/** Runs on Android because a text field inside a dialog never settles under Robolectric. */
@RunWith(AndroidJUnit4::class)
class ScheduleDialogTest {
    @get:Rule val compose = createComposeRule()

    private fun click(text: String) = compose.onNodeWithText(text).performClick()

    @Test
    fun a_schedule_can_be_added_and_needs_a_name() {
        val saved = mutableListOf<FocusSchedule>()
        compose.setContent { FocusLiteTheme { SchedulesScreen(FocusSettings(), { saved += it }, {}, {}) } }
        compose.onNodeWithText("Work").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement(" ")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement(" Deep work ")
        compose.onNodeWithText("Save").assertIsEnabled()
        click("From 09:00")
        click("Set time")
        click("To 17:00")
        click("Cancel")
        click("Save")
        val schedule = saved.single()
        assertEquals("Deep work", schedule.name)
        assertEquals(540 to 1_020, schedule.startMinute to schedule.endMinute)
        assertEquals(5, schedule.days.size)
    }

    @Test
    fun a_saved_schedule_can_be_deleted() {
        val deleted = mutableListOf<String>()
        val schedule = FocusSchedule("7", "Rest", 600, 660, setOf(DayOfWeek.SATURDAY))
        val settings = FocusSettings(schedules = listOf(schedule))
        compose.setContent { FocusLiteTheme { SchedulesScreen(settings, {}, { deleted += it }, {}) } }
        click("Rest")
        click("Delete")
        assertEquals(listOf("7"), deleted)
    }
}
