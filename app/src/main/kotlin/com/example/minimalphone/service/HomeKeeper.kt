package com.example.minimalphone.service

import android.app.role.RoleManager
import android.content.Context
import com.example.minimalphone.domain.repository.SettingsRepository
import com.example.minimalphone.util.trySaving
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
        val settings = settingsRepository.observeSettings().first()
        val since = settings.homeSinceMillis
        val alreadyBegun = since != null && (since <= now || settings.homeKeptUntil(now) != null)
        if (!isDefaultHome() || alreadyBegun) return false
        return trySaving("start the first home day") { settingsRepository.setHomeSince(now) }
    }

    /** After the first day, forgets a home screen that was switched away, so a new choice counts afresh. */
    suspend fun forgetIfLeft() {
        val settings = settingsRepository.observeSettings().first()
        if (settings.homeSinceMillis != null && !isDefaultHome() && settings.homeKeptUntil() == null) {
            trySaving("forget the home screen") { settingsRepository.setHomeSince(null) }
        }
    }

    /** True if another home screen was picked before the first day was over. */
    suspend fun leftEarly(): Boolean =
        settingsRepository.observeSettings().first().homeKeptUntil() != null && !isDefaultHome()
}
