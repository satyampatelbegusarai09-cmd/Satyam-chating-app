package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "satyam_chating_prefs")

data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val expiresAtEpochSec: Long
)

data class AppSettingsState(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val notificationsEnabled: Boolean = true,
    val messageAlertsEnabled: Boolean = true,
    val contactAlertsEnabled: Boolean = true,
    val showOnlineStatus: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val showPhoneToContacts: Boolean = false
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val MESSAGE_ALERTS = booleanPreferencesKey("message_alerts")
        val CONTACT_ALERTS = booleanPreferencesKey("contact_alerts")
        val SHOW_ONLINE = booleanPreferencesKey("show_online")
        val READ_RECEIPTS = booleanPreferencesKey("read_receipts")
        val SHOW_PHONE = booleanPreferencesKey("show_phone")

        val ACCESS_TOKEN = stringPreferencesKey("session_access_token")
        val REFRESH_TOKEN = stringPreferencesKey("session_refresh_token")
        val USER_ID = stringPreferencesKey("session_user_id")
        val EXPIRES_AT = longPreferencesKey("session_expires_at")
    }

    val settingsFlow: Flow<AppSettingsState> = context.dataStore.data.map { prefs ->
        AppSettingsState(
            themeMode = runCatching {
                AppThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: AppThemeMode.SYSTEM.name)
            }.getOrDefault(AppThemeMode.SYSTEM),
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            messageAlertsEnabled = prefs[Keys.MESSAGE_ALERTS] ?: true,
            contactAlertsEnabled = prefs[Keys.CONTACT_ALERTS] ?: true,
            showOnlineStatus = prefs[Keys.SHOW_ONLINE] ?: true,
            readReceiptsEnabled = prefs[Keys.READ_RECEIPTS] ?: true,
            showPhoneToContacts = prefs[Keys.SHOW_PHONE] ?: false
        )
    }

    val sessionFlow: Flow<StoredSession?> = context.dataStore.data.map { prefs ->
        val token = prefs[Keys.ACCESS_TOKEN]
        val userId = prefs[Keys.USER_ID]
        if (token.isNullOrBlank() || userId.isNullOrBlank()) {
            null
        } else {
            StoredSession(
                accessToken = token,
                refreshToken = prefs[Keys.REFRESH_TOKEN] ?: "",
                userId = userId,
                expiresAtEpochSec = prefs[Keys.EXPIRES_AT] ?: 0L
            )
        }
    }

    suspend fun getSession(): StoredSession? = sessionFlow.first()

    suspend fun saveSession(accessToken: String, refreshToken: String, userId: String, expiresInSec: Long) {
        val expiresAt = (System.currentTimeMillis() / 1000L) + expiresInSec
        context.dataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = accessToken
            prefs[Keys.REFRESH_TOKEN] = refreshToken
            prefs[Keys.USER_ID] = userId
            prefs[Keys.EXPIRES_AT] = expiresAt
        }
    }

    suspend fun clearSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.EXPIRES_AT)
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateNotificationSettings(enabled: Boolean, messages: Boolean, contacts: Boolean) {
        context.dataStore.edit {
            it[Keys.NOTIFICATIONS_ENABLED] = enabled
            it[Keys.MESSAGE_ALERTS] = messages
            it[Keys.CONTACT_ALERTS] = contacts
        }
    }

    suspend fun updatePrivacySettings(showOnline: Boolean, readReceipts: Boolean, showPhone: Boolean) {
        context.dataStore.edit {
            it[Keys.SHOW_ONLINE] = showOnline
            it[Keys.READ_RECEIPTS] = readReceipts
            it[Keys.SHOW_PHONE] = showPhone
        }
    }
}
