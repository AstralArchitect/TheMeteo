/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.data

import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.matthstudio.themeteo.DefaultScreen
import fr.matthstudio.themeteo.LocationIdentifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ForecastType {
    DETERMINISTIC,
    ENSEMBLE
}

enum class TemperatureUnit {
    CELSIUS,
    FAHRENHEIT,
    KELVIN
}

enum class WindUnit {
    KPH,
    MPH,
    MS,
    KTS
}

enum class ThemeMode {
    FIXED,
    SYSTEM,
    WEATHER
}

class UserSettingsRepository(private val dataStore: DataStore<Preferences>) {

    // 1. Définir les clés pour chaque paramètre
    private object PreferencesKeys {
        val MODEL = stringPreferencesKey("user_model")
        val ROUND_TO_INT = booleanPreferencesKey("round_to_int")
        val DEFAULT_LOCATION = stringPreferencesKey("default_location")
        val DEFAULT_SCREEN = intPreferencesKey("default_screen")
        val ENABLE_MODEL_FALLBACK = booleanPreferencesKey("enable_model_fallback")
        val ENABLE_ANIMATED_ICONS = booleanPreferencesKey("enable_animated_icons")
        val FIREBASE_CONSENT = stringPreferencesKey("firebase_consent")
        val GCU_CONSENT = booleanPreferencesKey("gcu_consent")
        val LAST_GCU_UPDATE = stringPreferencesKey("last_gcu_update")
        val LAST_PRIVACY_POLICY_UPDATE = stringPreferencesKey("last_privacy_policy_update")
        val HAS_OPENED_APP_ONCE = booleanPreferencesKey("has_opened_app_once")
        val FORECAST_TYPE = intPreferencesKey("forecast_type")
        val TEMPERATURE_UNIT = intPreferencesKey("temperature_unit")
        val WIND_UNIT = intPreferencesKey("wind_unit")
        val BENTO_CARDS_ORDER = stringPreferencesKey("bento_cards_order")
        val USE_EUR_AQI = booleanPreferencesKey("use_eur_aqi")
        val BACKGROUND_LOCATION_ASKED = booleanPreferencesKey("background_location_asked")
        val THEME_MODE = intPreferencesKey("theme_mode")
        val ENABLE_RAIN_NOTIFICATIONS = booleanPreferencesKey("enable_rain_notifications")
        val ENABLE_VIGILANCE_NOTIFICATIONS = booleanPreferencesKey("enable_vigilance_notifications")
        val ENABLE_DURATION_EXTENSION = booleanPreferencesKey("enable_duration_extension")
        val EXPERT_MODE = booleanPreferencesKey("expert_mode")
        val INITIAL_LOCATION_CONFIGURED = booleanPreferencesKey("initial_location_configured")
    }

    private val safeJson = Json { ignoreUnknownKeys = true }

    // 2. Exposer les paramètres sous forme de Flow pour une observation en temps réel

    /**
     * Flow indiquant si la décision de localisation initiale (GPS -> Position actuelle, sinon Paris) a été effectuée.
     */
    val initialLocationConfigured: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.INITIAL_LOCATION_CONFIGURED]
            ?: (preferences[PreferencesKeys.DEFAULT_LOCATION] != null)
    }

    /**
     * Flow pour savoir si la permission de localisation en arrière-plan a déjà été demandée.
     */
    val backgroundLocationAsked: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.BACKGROUND_LOCATION_ASKED] ?: false
    }

    /**
     * Flow pour le mode de thème (FIXED, SYSTEM, WEATHER).
     */
    val themeMode: Flow<ThemeMode> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.THEME_MODE]?.let { index ->
            ThemeMode.entries.getOrNull(index)
        } ?: (if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) ThemeMode.FIXED else ThemeMode.SYSTEM)
    }

    /**
     * Flow pour l'activation des notifications de pluie.
     */
    val enableRainNotifications: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ENABLE_RAIN_NOTIFICATIONS] ?: true
    }

    /**
     * Flow pour l'activation des notifications de vigilance.
     */
    val enableVigilanceNotifications: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ENABLE_VIGILANCE_NOTIFICATIONS] ?: true
    }

    /**
     * Flow pour l'utilisation de l'indice européen (EUR_AQI) ou l'indice universel (UAQI).
     */
    val useEurAqi: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.USE_EUR_AQI] ?: true
    }

    /**
     * Flow pour l'ordre des cartes Bento.
     */
    val bentoCardsOrder: Flow<List<BentoCardType>> = dataStore.data.map { preferences ->
        val data = preferences[PreferencesKeys.BENTO_CARDS_ORDER]
        if (data != null) {
            try {
                safeJson.decodeFromString<List<BentoCardType>>(data)
            } catch (e: Exception) {
                BentoCardType.entries
            }
        } else {
            BentoCardType.entries
        }
    }

    /**
     * Flow pour l'unité de température (CELSIUS, FAHRENHEIT, KELVIN).
     */
    val temperatureUnit: Flow<TemperatureUnit> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.TEMPERATURE_UNIT]?.let { index ->
            TemperatureUnit.entries.getOrNull(index)
        } ?: TemperatureUnit.CELSIUS
    }

    /**
     * Flow pour l'unité de vent (KPH, MPH).
     */
    val windUnit: Flow<WindUnit> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.WIND_UNIT]?.let { index ->
            WindUnit.entries.getOrNull(index)
        } ?: WindUnit.KPH
    }

    /**
     * Flow pour le type de prévision (DETERMINISTIC ou ENSEMBLE).
     */
    val forecastType: Flow<ForecastType> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.FORECAST_TYPE]?.let { index ->
            ForecastType.entries.getOrNull(index)
        } ?: ForecastType.DETERMINISTIC
    }

    /**
     * Flow pour le consentement Firebase (PENDING, GRANTED, DENIED).
     */
    val firebaseConsent: Flow<String> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.FIREBASE_CONSENT] ?: "PENDING"
    }

    /**
     * Flow pour l'acceptation des CGU.
     */
    val gcuAccepted: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.GCU_CONSENT] ?: false
    }

    /**
     * Flow pour la date de la dernière mise à jour des CGU acceptée.
     */
    val lastGcuUpdate: Flow<String?> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.LAST_GCU_UPDATE]
    }

    /**
     * Flow pour la date de la dernière mise à jour de la politique de confidentialité.
     */
    val lastPrivacyPolicyUpdate: Flow<String?> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.LAST_PRIVACY_POLICY_UPDATE]
    }

    /**
     * Flow pour savoir si l'application a déjà été ouverte une fois.
     */
    val hasOpenedAppOnce: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.HAS_OPENED_APP_ONCE] ?: false
    }

    /**
     * Flow pour l'activation des icônes animées.
     */
    val enableAnimatedIcons: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ENABLE_ANIMATED_ICONS] ?: true
    }

    /**
     * Flow pour l'activation du mode expert.
     */
    val expertMode: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPERT_MODE] ?: false
    }

    /**
     * Flow pour l'activation de l'extension de durée de prévision.
     */
    val enableDurationExtension: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ENABLE_DURATION_EXTENSION] ?: false
    }

    /**
     * Flow pour l'activation du fallback de modèle (complétion des données).
     */
    val enableModelFallback: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ENABLE_MODEL_FALLBACK] ?: true
    }

    /**
     * Flow pour le modèle météo sélectionné.
     * Fournit null si aucune n'est définie.
     */
    val model: Flow<String?> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.MODEL]
    }

    /**
     * Flow pour le réglage d'arrondi des températures.
     * La valeur par défaut est `true`.
     */
    val roundToInt: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ROUND_TO_INT] ?: true
    }

    /**
     * Flow pour la localisation par défaut.
     * Fournit null si aucune n'est définie.
     */
    val defaultLocation: Flow<LocationIdentifier?> = dataStore.data.map { preferences ->
        val data = preferences[PreferencesKeys.DEFAULT_LOCATION] ?: return@map null
        try {
            safeJson.decodeFromString<LocationIdentifier>(data)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Flow pour l'activité par défaut.
     * Fournit une valeur par défaut si aucune n'est définie.
     */
    val defaultScreen: Flow<DefaultScreen?> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.DEFAULT_SCREEN]?.let { index ->
            DefaultScreen.entries.getOrNull(index)
        }
    }

    // 3. Fonctions pour mettre à jour les paramètres

    /**
     * Met à jour le modèle météo enregistré.
     */
    suspend fun updateModel(newModel: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MODEL] = newModel
        }
    }

    /**
     * Met à jour le paramètre d'arrondi des températures.
     */
    suspend fun updateRoundToInt(shouldRound: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ROUND_TO_INT] = shouldRound
        }
    }

    /**
     * Met à jour la localisation par défaut.
     */
    suspend fun updateDefaultLocation(newLocation: LocationIdentifier) {
        dataStore.edit {
            preferences ->
            preferences[PreferencesKeys.DEFAULT_LOCATION] = Json.encodeToString(newLocation)
        }
    }

    /**
     * Met à jour le paramètre d'activation de l'extension de durée.
     */
    suspend fun updateEnableDurationExtension(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ENABLE_DURATION_EXTENSION] = enabled
        }
    }

    /**
     * Met à jour le paramètre d'activation du fallback de modèle.
     */
    suspend fun updateEnableModelFallback(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ENABLE_MODEL_FALLBACK] = enabled
        }
    }

    /**
     * Met à jour le paramètre d'activation des icônes animées.
     */
    suspend fun updateEnableAnimatedIcons(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ENABLE_ANIMATED_ICONS] = enabled
        }
    }

    /**
     * Met à jour le paramètre d'activation du mode expert.
     */
    suspend fun updateExpertMode(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPERT_MODE] = enabled
        }
    }

    /**
     * Met à jour le consentement Firebase.
     */
    suspend fun updateFirebaseConsent(consent: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FIREBASE_CONSENT] = consent
        }
    }

    /**
     * Met à jour l'acceptation des CGU.
     */
    suspend fun updateGcuAccepted(accepted: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.GCU_CONSENT] = accepted
        }
    }

    /**
     * Met à jour la date de la dernière mise à jour des CGU.
     */
    suspend fun updateLastGcuUpdate(date: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_GCU_UPDATE] = date
        }
    }

    /**
     * Met à jour la date de la dernière mise à jour de la politique de confidentialité.
     */
    suspend fun updateLastPrivacyPolicyUpdate(date: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_PRIVACY_POLICY_UPDATE] = date
        }
    }

    /**
     * Met à jour le flag indiquant si l'application a déjà été ouverte une fois.
     */
    suspend fun updateHasOpenedAppOnce(hasOpened: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_OPENED_APP_ONCE] = hasOpened
        }
    }

    /**
     * Met à jour l'activité par défaut.
     */
    suspend fun updateDefaultActivity(newScreen: DefaultScreen) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DEFAULT_SCREEN] = newScreen.ordinal
        }
    }

    /**
     * Met à jour le type de prévision.
     */
    suspend fun updateForecastType(type: ForecastType) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FORECAST_TYPE] = type.ordinal
        }
    }

    /**
     * Met à jour l'unité de température.
     */
    suspend fun updateTemperatureUnit(unit: TemperatureUnit) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.TEMPERATURE_UNIT] = unit.ordinal
        }
    }

    /**
     * Met à jour l'unité de vent.
     */
    suspend fun updateWindUnit(unit: WindUnit) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.WIND_UNIT] = unit.ordinal
        }
    }

    /**
     * Met à jour l'utilisation de l'indice européen.
     */
    suspend fun updateUseEurAqi(useEurAqi: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_EUR_AQI] = useEurAqi
        }
    }

    /**
     * Met à jour le flag indiquant si la permission de localisation en arrière-plan a été demandée.
     */
    suspend fun updateBackgroundLocationAsked(asked: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.BACKGROUND_LOCATION_ASKED] = asked
        }
    }

    /**
     * Met à jour le mode de thème.
     */
    suspend fun updateThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME_MODE] = mode.ordinal
        }
    }

    /**
     * Met à jour l'activation des notifications de pluie.
     */
    suspend fun updateEnableRainNotifications(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ENABLE_RAIN_NOTIFICATIONS] = enabled
        }
    }

    /**
     * Met à jour l'activation des notifications de vigilance.
     */
    suspend fun updateEnableVigilanceNotifications(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ENABLE_VIGILANCE_NOTIFICATIONS] = enabled
        }
    }

    /**
     * Met à jour l'ordre des cartes Bento.
     */
    suspend fun updateBentoCardsOrder(newOrder: List<BentoCardType>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.BENTO_CARDS_ORDER] = Json.encodeToString(newOrder)
        }
    }

    /**
     * Enregistre si la décision de localisation initiale a été effectuée.
     */
    suspend fun setInitialLocationConfigured(configured: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.INITIAL_LOCATION_CONFIGURED] = configured
        }
    }
}
