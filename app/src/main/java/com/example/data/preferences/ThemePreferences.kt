package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "danaflow_prefs")

enum class ThemeMode(val labelId: String) {
    SYSTEM("Ikuti Sistem"),
    LIGHT("Mode Terang"),
    DARK("Mode Gelap");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: LIGHT
    }
}

class ThemePreferences(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val pendingUsernameKey = stringPreferencesKey("pending_username")

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        ThemeMode.fromRaw(prefs[themeModeKey])
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[themeModeKey] = mode.name
        }
    }

    suspend fun setPendingUsername(username: String) {
        val clean = username.trim().removePrefix("@").take(40)
        context.dataStore.edit { prefs ->
            if (clean.isNotEmpty()) {
                prefs[pendingUsernameKey] = clean
            } else {
                prefs.remove(pendingUsernameKey)
            }
        }
    }

    suspend fun consumePendingUsername(): String? {
        val prefs = context.dataStore.data.first()
        val value = prefs[pendingUsernameKey]
        if (!value.isNullOrBlank()) {
            context.dataStore.edit { it.remove(pendingUsernameKey) }
        }
        return value?.takeIf { it.isNotBlank() }
    }
}
