package com.example.minimalphone

import android.app.role.RoleManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.usecase.HomeCommitment
import com.example.minimalphone.service.HomeKeeper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@Suppress("DEPRECATION")
@RunWith(RobolectricTestRunner::class)
class HomeKeeperTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val roles = shadowOf(context.getSystemService(RoleManager::class.java))
    private val settings = FakeSettingsRepository()
    private val keeper = HomeKeeper(context, settings)
    private val now = System.currentTimeMillis()

    private fun beHome(held: Boolean) {
        roles.addAvailableRole(RoleManager.ROLE_HOME)
        if (held) roles.addHeldRole(RoleManager.ROLE_HOME)
        else if (keeper.isDefaultHome()) roles.removeHeldRole(RoleManager.ROLE_HOME)
    }
    private fun since(millis: Long?) { settings.state.value = FocusSettings(homeSinceMillis = millis) }

    @Test fun `is the home screen only while holding the home role`() {
        assertFalse(keeper.isDefaultHome())
        beHome(true)
        assertTrue(keeper.isDefaultHome())
        beHome(false)
        assertFalse(keeper.isDefaultHome())
    }

    @Test fun `the first day starts once`() = runBlocking {
        assertFalse("not the home screen yet", keeper.beginIfNew())
        beHome(true)
        assertTrue(keeper.beginIfNew())
        assertNotNull(settings.current.homeSinceMillis)
        assertFalse(keeper.beginIfNew())
    }

    @Test fun `a start time in the future, after the clock was set back, starts afresh`() = runBlocking {
        beHome(true)
        since(now + 1_000_000L)
        assertTrue(keeper.beginIfNew())
        assertTrue(settings.current.homeSinceMillis!! < now + 1_000_000L)
    }

    @Test fun `leaving counts as early only during the first day`() = runBlocking {
        beHome(false)
        since(now - 1_000L)
        assertTrue(keeper.leftEarly())
        since(now - HomeCommitment.DAY_MILLIS - 1_000L)
        assertFalse(keeper.leftEarly())
        since(null)
        assertFalse(keeper.leftEarly())
    }

    @Test fun `a home screen left after the first day is forgotten, and one left early is not`() = runBlocking {
        beHome(false)
        since(now - 1_000L)
        keeper.forgetIfLeft()
        assertEquals(now - 1_000L, settings.current.homeSinceMillis)
        since(now - HomeCommitment.DAY_MILLIS - 1_000L)
        keeper.forgetIfLeft()
        assertNull(settings.current.homeSinceMillis)
    }
}
