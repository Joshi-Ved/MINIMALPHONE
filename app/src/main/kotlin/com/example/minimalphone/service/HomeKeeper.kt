package com.example.minimalphone.service

import android.app.role.RoleManager
import android.content.Context
import com.example.minimalphone.domain.repository.SettingsRepository
import com.example.minimalphone.domain.usecase.HomeCommitment
import kotlinx.coroutines.flow.first

/** Tracks when FocusLite became the home screen, so it can stay for its first full day. */
class HomeKeeper(private val context: Context, private val settingsRepository: SettingsRepository) {

    /** Whether FocusLite is the phone's chosen home screen right now. */
    fun isDefaultHome(): Boolean {
        val roles = context.getSystemService(Context.ROLE_SERVICE) as RoleManager
        return roles.isRoleAvailable(RoleManager.ROLE_HOME) && roles.isRoleHeld(RoleManager.ROLE_HOME)
    }

    /** Returns true if FocusLite has just become the home screen, which starts its first day. */
    suspend fun beginIfNew(): Boolean {
        val now = System.currentTimeMillis()
        val since = settingsRepository.observeSettings().first().homeSinceMillis
        if (!isDefaultHome() || since != null && since <= now) return false
        settingsRepository.setHomeSince(now)
        return true
    }

    /** After the first day, forgets a home screen that was switched away, so a new choice counts afresh. */
    suspend fun forgetIfLeft() {
        val since = settingsRepository.observeSettings().first().homeSinceMillis ?: return
        if (!isDefaultHome() && !HomeCommitment.isActive(since, System.currentTimeMillis())) {
            settingsRepository.setHomeSince(null)
        }
    }

    /** True if another home screen was picked before the first day was over. */
    suspend fun leftEarly(): Boolean {
        val since = settingsRepository.observeSettings().first().homeSinceMillis
        return HomeCommitment.isActive(since, System.currentTimeMillis()) && !isDefaultHome()
    }
}
