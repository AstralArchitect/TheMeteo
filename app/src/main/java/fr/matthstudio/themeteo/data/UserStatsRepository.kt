/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.YearMonth

data class UserStats(
    val totalChecks: Int = 0,
    val monthlyChecks: Int = 0,
    val maxTempSeenCelsius: Float? = null,
    val maxTempCity: String? = null,
    val minTempSeenCelsius: Float? = null,
    val minTempCity: String? = null,
    val maxWindGustSeenMs: Float? = null,
    val maxWindCity: String? = null,
    val iconBouncesCount: Int = 0
)

/**
 * Stocke localement quelques statistiques ludiques sur l'utilisation de l'application.
 * Aucune donnée n'est envoyée sur un serveur.
 */
class UserStatsRepository(private val dataStore: DataStore<Preferences>) {

    private object Keys {
        val TOTAL_CHECKS = intPreferencesKey("total_checks")
        val MONTHLY_CHECKS = intPreferencesKey("monthly_checks")
        val MONTHLY_KEY = stringPreferencesKey("monthly_key")
        val MAX_TEMP = floatPreferencesKey("max_temp_seen_c")
        val MAX_TEMP_CITY = stringPreferencesKey("max_temp_city")
        val MIN_TEMP = floatPreferencesKey("min_temp_seen_c")
        val MIN_TEMP_CITY = stringPreferencesKey("min_temp_city")
        val MAX_WIND_GUST = floatPreferencesKey("max_wind_gust_ms")
        val MAX_WIND_CITY = stringPreferencesKey("max_wind_city")
        val ICON_BOUNCES = intPreferencesKey("icon_bounces_count")
    }

    val stats: Flow<UserStats> = dataStore.data.map { prefs ->
        val currentMonthKey = YearMonth.now().toString()
        val storedMonth = prefs[Keys.MONTHLY_KEY]
        val monthlyChecks = if (storedMonth == currentMonthKey) {
            prefs[Keys.MONTHLY_CHECKS] ?: 0
        } else {
            0
        }

        UserStats(
            totalChecks = prefs[Keys.TOTAL_CHECKS] ?: 0,
            monthlyChecks = monthlyChecks,
            maxTempSeenCelsius = prefs[Keys.MAX_TEMP],
            maxTempCity = prefs[Keys.MAX_TEMP_CITY],
            minTempSeenCelsius = prefs[Keys.MIN_TEMP],
            minTempCity = prefs[Keys.MIN_TEMP_CITY],
            maxWindGustSeenMs = prefs[Keys.MAX_WIND_GUST],
            maxWindCity = prefs[Keys.MAX_WIND_CITY],
            iconBouncesCount = prefs[Keys.ICON_BOUNCES] ?: 0
        )
    }

    suspend fun recordAppCheck() {
        val currentMonthKey = YearMonth.now().toString()
        dataStore.edit { prefs ->
            prefs[Keys.TOTAL_CHECKS] = (prefs[Keys.TOTAL_CHECKS] ?: 0) + 1
            if (prefs[Keys.MONTHLY_KEY] == currentMonthKey) {
                prefs[Keys.MONTHLY_CHECKS] = (prefs[Keys.MONTHLY_CHECKS] ?: 0) + 1
            } else {
                prefs[Keys.MONTHLY_KEY] = currentMonthKey
                prefs[Keys.MONTHLY_CHECKS] = 1
            }
        }
    }

    suspend fun recordWeatherObservation(
        tempCelsius: Float,
        windGustMs: Float,
        cityName: String?
    ) {
        if (!tempCelsius.isFinite() || !windGustMs.isFinite()) return

        dataStore.edit { prefs ->
            val currentMax = prefs[Keys.MAX_TEMP]
            if (currentMax == null || tempCelsius > currentMax) {
                prefs[Keys.MAX_TEMP] = tempCelsius
                if (!cityName.isNullOrBlank()) {
                    prefs[Keys.MAX_TEMP_CITY] = cityName
                }
            }

            val currentMin = prefs[Keys.MIN_TEMP]
            if (currentMin == null || tempCelsius < currentMin) {
                prefs[Keys.MIN_TEMP] = tempCelsius
                if (!cityName.isNullOrBlank()) {
                    prefs[Keys.MIN_TEMP_CITY] = cityName
                }
            }

            val currentMaxWind = prefs[Keys.MAX_WIND_GUST]
            if (windGustMs >= 0f && (currentMaxWind == null || windGustMs > currentMaxWind)) {
                prefs[Keys.MAX_WIND_GUST] = windGustMs
                if (!cityName.isNullOrBlank()) {
                    prefs[Keys.MAX_WIND_CITY] = cityName
                }
            }
        }
    }

    suspend fun incrementIconBounce() {
        dataStore.edit { prefs ->
            prefs[Keys.ICON_BOUNCES] = (prefs[Keys.ICON_BOUNCES] ?: 0) + 1
        }
    }

    suspend fun resetStats() {
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
