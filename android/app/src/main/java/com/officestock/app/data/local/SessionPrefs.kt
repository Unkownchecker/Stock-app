package com.officestock.app.data.local

import android.content.Context
import com.officestock.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SessionState(
    val serverUrl: String = "",
    val officeAccessKey: String = "",
    val authToken: String = "",
    val staffId: String = "",
    val staffName: String = "",
    val staffRole: String = "STAFF",
    val officeName: String = "My Office",
    val allowPinlessStaff: Boolean = true,
    val lastSyncAt: Long = 0L
) {
    val isPaired: Boolean get() = serverUrl.isNotBlank() && officeAccessKey.isNotBlank()
    val isLoggedIn: Boolean get() = isPaired && authToken.isNotBlank() && staffId.isNotBlank()
    val isAdmin: Boolean get() = staffRole == "ADMIN"
}

class SessionPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("officestock_session", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadFromPrefs())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private fun loadFromPrefs(): SessionState {
        val defaultUrl = BuildConfig.DEFAULT_WORKER_URL.trim()
        val storedUrl = prefs.getString("server_url", null) ?: defaultUrl
        return SessionState(
            serverUrl = storedUrl,
            officeAccessKey = prefs.getString("office_key", "") ?: "",
            authToken = prefs.getString("auth_token", "") ?: "",
            staffId = prefs.getString("staff_id", "") ?: "",
            staffName = prefs.getString("staff_name", "") ?: "",
            staffRole = prefs.getString("staff_role", "STAFF") ?: "STAFF",
            officeName = prefs.getString("office_name", "My Office") ?: "My Office",
            allowPinlessStaff = prefs.getBoolean("allow_pinless", true),
            lastSyncAt = prefs.getLong("last_sync_at", 0L)
        )
    }

    fun saveConnection(serverUrl: String, officeAccessKey: String) {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        val cleanKey = officeAccessKey.trim()
        prefs.edit()
            .putString("server_url", cleanUrl)
            .putString("office_key", cleanKey)
            .apply()
        _state.value = _state.value.copy(serverUrl = cleanUrl, officeAccessKey = cleanKey)
    }

    fun saveSession(
        authToken: String,
        staffId: String,
        staffName: String,
        staffRole: String,
        officeName: String,
        allowPinlessStaff: Boolean
    ) {
        prefs.edit()
            .putString("auth_token", authToken)
            .putString("staff_id", staffId)
            .putString("staff_name", staffName)
            .putString("staff_role", staffRole)
            .putString("office_name", officeName)
            .putBoolean("allow_pinless", allowPinlessStaff)
            .apply()
        _state.value = _state.value.copy(
            authToken = authToken,
            staffId = staffId,
            staffName = staffName,
            staffRole = staffRole,
            officeName = officeName,
            allowPinlessStaff = allowPinlessStaff
        )
    }

    fun updateOfficeSettings(officeName: String, allowPinlessStaff: Boolean) {
        prefs.edit()
            .putString("office_name", officeName)
            .putBoolean("allow_pinless", allowPinlessStaff)
            .apply()
        _state.value = _state.value.copy(
            officeName = officeName,
            allowPinlessStaff = allowPinlessStaff
        )
    }

    fun updateLastSyncAt(serverTime: Long) {
        prefs.edit().putLong("last_sync_at", serverTime).apply()
        _state.value = _state.value.copy(lastSyncAt = serverTime)
    }

    fun clearSessionOnly() {
        prefs.edit()
            .remove("auth_token")
            .remove("staff_id")
            .remove("staff_name")
            .remove("staff_role")
            .apply()
        _state.value = _state.value.copy(
            authToken = "",
            staffId = "",
            staffName = "",
            staffRole = "STAFF"
        )
    }

    fun resetAll() {
        prefs.edit().clear().apply()
        _state.value = SessionState(serverUrl = BuildConfig.DEFAULT_WORKER_URL.trim())
    }
}
