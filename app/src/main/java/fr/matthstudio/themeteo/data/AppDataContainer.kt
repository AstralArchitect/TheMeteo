/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.data

import android.app.Application
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import fr.matthstudio.themeteo.WeatherParser
import fr.matthstudio.themeteo.WeatherService
import fr.matthstudio.themeteo.emagram.EmagramRepository
import fr.matthstudio.themeteo.rainMapActivity.RadarRepository
import fr.matthstudio.themeteo.telemetry.TelemetryManager
import fr.matthstudio.themeteo.telemetry.TelemetryManagerImpl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")
private val Context.alertPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "alerts")
private val Context.userStatsDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_stats")

/**
 * Conteneur de dépendances pour l'application. Il fournit les repositories et le cache.
 */
interface AppContainer {
    val userLocationsRepository: UserLocationsRepository
    val userSettingsRepository: UserSettingsRepository
    val userStatsRepository: UserStatsRepository
    val alertStateRepository: AlertStateRepository
    val locationProvider: LocationProvider // Ajout du LocationProvider
    val telemetryManager: TelemetryManager
    val vigilanceDomainProvider: VigilanceDomainProvider
    val weatherService: WeatherService
    val weatherParser: WeatherParser
    val radarRepository: RadarRepository
    val emagramRepository: EmagramRepository
}

class AppDataContainer(private val context: Context) : AppContainer {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val alertDataStore: DataStore<Preferences>
        get() = context.alertPreferencesDataStore

    override val userLocationsRepository: UserLocationsRepository by lazy {
        UserLocationsRepository(context.dataStore)
    }
    override val userSettingsRepository: UserSettingsRepository by lazy {
        UserSettingsRepository(context.dataStore)
    }
    override val userStatsRepository: UserStatsRepository by lazy {
        UserStatsRepository(context.userStatsDataStore)
    }
    override val alertStateRepository: AlertStateRepository by lazy {
        AlertStateRepository(alertDataStore)
    }
    // Ajout de l'instance du LocationProvider
    override val locationProvider: LocationProvider by lazy {
        LocationProvider(context)
    }
    override val telemetryManager: TelemetryManager by lazy {
        TelemetryManagerImpl(context)
    }

    override val vigilanceDomainProvider: VigilanceDomainProvider by lazy {
        VigilanceDomainProvider(context)
    }

    override val weatherService: WeatherService by lazy {
        WeatherService(
            telemetryManager = telemetryManager,
            appContext = context.applicationContext,
            externalVigilanceDomainProvider = vigilanceDomainProvider
        )
    }

    override val weatherParser: WeatherParser by lazy {
        WeatherParser(context.applicationContext as Application, applicationScope)
    }

    override val radarRepository: RadarRepository by lazy {
        RadarRepository(context.applicationContext)
    }

    override val emagramRepository: EmagramRepository by lazy {
        EmagramRepository(weatherService, context.applicationContext)
    }
}
