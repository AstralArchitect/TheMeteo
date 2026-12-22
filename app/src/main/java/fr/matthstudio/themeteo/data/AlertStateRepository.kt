/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class VigilanceAlertState(
    val departmentCode: String = "",
    val maxColorId: Int = 1,
    val phenomenonLevels: Map<String, Int> = emptyMap()
)

class AlertStateRepository(private val dataStore: DataStore<Preferences>) {

    private val safeJson = Json { ignoreUnknownKeys = true }

    private object PreferencesKeys {
        val LAST_VIGILANCE_LEVELS = stringPreferencesKey("last_vigilance_levels")
        val LAST_VIGILANCE_STATES = stringPreferencesKey("last_vigilance_states")
        val LAST_RAIN_NOTIFICATIONS = stringPreferencesKey("last_rain_notifications")
        val LAST_RAIN_DISMISSALS = stringPreferencesKey("last_rain_dismissals")
    }

    /**
     * Map of LocationIdentifier (as string) to last notified maxColorId (Int) — legacy read-only compatibility
     */
    val lastVigilanceLevels: Flow<Map<String, Int>> = dataStore.data.map { preferences ->
        val data = preferences[PreferencesKeys.LAST_VIGILANCE_LEVELS] ?: return@map emptyMap()
        try {
            safeJson.decodeFromString<Map<String, Int>>(data)
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /**
     * Map of LocationIdentifier (as string) to per-department & per-phenomenon vigilance alert state.
     */
    val lastVigilanceStates: Flow<Map<String, VigilanceAlertState>> = dataStore.data.map { preferences ->
        val modern = preferences[PreferencesKeys.LAST_VIGILANCE_STATES]?.let { raw ->
            try {
                safeJson.decodeFromString<Map<String, VigilanceAlertState>>(raw)
            } catch (e: Exception) {
                null
            }
        }
        if (modern != null) return@map modern

        val legacy = preferences[PreferencesKeys.LAST_VIGILANCE_LEVELS]?.let { raw ->
            try {
                safeJson.decodeFromString<Map<String, Int>>(raw)
            } catch (e: Exception) {
                emptyMap()
            }
        } ?: emptyMap()
        legacy.mapValues { (_, level) ->
            VigilanceAlertState(departmentCode = "", maxColorId = level, phenomenonLevels = emptyMap())
        }
    }

    /**
     * Map of LocationIdentifier (as string) to last notification timestamp (Long)
     */
    val lastRainNotifications: Flow<Map<String, Long>> = dataStore.data.map { preferences ->
        val data = preferences[PreferencesKeys.LAST_RAIN_NOTIFICATIONS] ?: return@map emptyMap()
        try {
            safeJson.decodeFromString<Map<String, Long>>(data)
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /**
     * Map of LocationIdentifier (as string) to last rain notification dismissal timestamp (Long)
     */
    val lastRainDismissals: Flow<Map<String, Long>> = dataStore.data.map { preferences ->
        val data = preferences[PreferencesKeys.LAST_RAIN_DISMISSALS] ?: return@map emptyMap()
        try {
            safeJson.decodeFromString<Map<String, Long>>(data)
        } catch (e: Exception) {
            emptyMap()
        }
    }

    suspend fun updateVigilanceLevel(locationKey: String, level: Int) {
        dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.LAST_VIGILANCE_LEVELS]?.let {
                try { safeJson.decodeFromString<Map<String, Int>>(it) } catch (e: Exception) { emptyMap() }
            } ?: emptyMap()
            val next = current + (locationKey to level)
            preferences[PreferencesKeys.LAST_VIGILANCE_LEVELS] = safeJson.encodeToString(next)
        }
    }

    suspend fun updateVigilanceStates(updates: Map<String, VigilanceAlertState>) {
        if (updates.isEmpty()) return
        dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.LAST_VIGILANCE_STATES]?.let {
                try { safeJson.decodeFromString<Map<String, VigilanceAlertState>>(it) } catch (e: Exception) { emptyMap() }
            } ?: preferences[PreferencesKeys.LAST_VIGILANCE_LEVELS]?.let { raw ->
                try {
                    safeJson.decodeFromString<Map<String, Int>>(raw)
                        .mapValues { (_, lvl) -> VigilanceAlertState(departmentCode = "", maxColorId = lvl) }
                } catch (e: Exception) {
                    emptyMap()
                }
            } ?: emptyMap()
            val next = current + updates
            preferences[PreferencesKeys.LAST_VIGILANCE_STATES] = safeJson.encodeToString(next)
        }
    }

    suspend fun updateRainNotificationTime(locationKey: String, timestamp: Long) {
        updateRainNotificationTimes(listOf(locationKey), timestamp)
    }

    suspend fun updateRainNotificationTimes(locationKeys: Collection<String>, timestamp: Long) {
        if (locationKeys.isEmpty()) return
        dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.LAST_RAIN_NOTIFICATIONS]?.let {
                try { safeJson.decodeFromString<Map<String, Long>>(it) } catch (e: Exception) { emptyMap() }
            } ?: emptyMap()
            val next = current.toMutableMap()
            locationKeys.forEach { key -> next[key] = timestamp }
            preferences[PreferencesKeys.LAST_RAIN_NOTIFICATIONS] = safeJson.encodeToString(next)
        }
    }

    suspend fun updateRainDismissalTime(locationKey: String, timestamp: Long) {
        dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.LAST_RAIN_DISMISSALS]?.let {
                try { safeJson.decodeFromString<Map<String, Long>>(it) } catch (e: Exception) { emptyMap() }
            } ?: emptyMap()
            val next = current + (locationKey to timestamp)
            preferences[PreferencesKeys.LAST_RAIN_DISMISSALS] = safeJson.encodeToString(next)
        }
    }

    suspend fun clearRainDismissal(locationKey: String) {
        dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.LAST_RAIN_DISMISSALS]?.let {
                try { safeJson.decodeFromString<Map<String, Long>>(it) } catch (e: Exception) { emptyMap() }
            } ?: return@edit
            if (locationKey in current) {
                preferences[PreferencesKeys.LAST_RAIN_DISMISSALS] = safeJson.encodeToString(current - locationKey)
            }
        }
    }

    suspend fun clearExpiredRainDismissals(nowMs: Long, cooldownMs: Long) {
        dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.LAST_RAIN_DISMISSALS]?.let {
                try { safeJson.decodeFromString<Map<String, Long>>(it) } catch (e: Exception) { emptyMap() }
            } ?: return@edit
            val active = current.filterValues { dismissedAt -> nowMs - dismissedAt < cooldownMs }
            if (active.size != current.size) {
                preferences[PreferencesKeys.LAST_RAIN_DISMISSALS] = safeJson.encodeToString(active)
            }
        }
    }
}
