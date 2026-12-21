package com.tesoreria.escolar.data.local

import com.russhwolf.settings.Settings
import com.tesoreria.escolar.domain.model.SessionMode
import com.tesoreria.escolar.domain.model.UserSession

class SessionStorage(private val settings: Settings) {
    fun loadSession(): UserSession {
        val modeCode = settings.getStringOrNull(KEY_MODE)
        val mode = SessionMode.entries.firstOrNull { it.name == modeCode } ?: SessionMode.UNSET
        val lastSync = settings.getLongOrNull(KEY_LAST_SYNC)
        return UserSession(
            mode = mode,
            userId = settings.getStringOrNull(KEY_USER_ID),
            email = settings.getStringOrNull(KEY_EMAIL),
            displayName = settings.getStringOrNull(KEY_DISPLAY_NAME),
            lastSyncEpochMs = lastSync
        )
    }

    fun saveSession(session: UserSession) {
        settings.putString(KEY_MODE, session.mode.name)
        if (session.userId != null) settings.putString(KEY_USER_ID, session.userId) else settings.remove(KEY_USER_ID)
        if (session.email != null) settings.putString(KEY_EMAIL, session.email) else settings.remove(KEY_EMAIL)
        if (session.displayName != null) settings.putString(KEY_DISPLAY_NAME, session.displayName) else settings.remove(KEY_DISPLAY_NAME)
        if (session.lastSyncEpochMs != null) settings.putLong(KEY_LAST_SYNC, session.lastSyncEpochMs) else settings.remove(KEY_LAST_SYNC)
    }

    fun updateLastSync(epochMs: Long) {
        settings.putLong(KEY_LAST_SYNC, epochMs)
    }

    fun clearAccountKeepGuest() {
        settings.putString(KEY_MODE, SessionMode.GUEST.name)
        settings.remove(KEY_USER_ID)
        settings.remove(KEY_EMAIL)
        settings.remove(KEY_DISPLAY_NAME)
    }

    private companion object {
        const val KEY_MODE = "session_mode"
        const val KEY_USER_ID = "session_user_id"
        const val KEY_EMAIL = "session_email"
        const val KEY_DISPLAY_NAME = "session_display_name"
        const val KEY_LAST_SYNC = "session_last_sync_ms"
    }
}
