/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.forecastMainActivity

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.BuildConfig
import fr.matthstudio.themeteo.DefaultScreen
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.PolicyUpdateInfo
import fr.matthstudio.themeteo.SearchState
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.UserSettings
import fr.matthstudio.themeteo.WeatherDataState
import fr.matthstudio.themeteo.WeatherParser
import fr.matthstudio.themeteo.WeatherService
import fr.matthstudio.themeteo.data.BentoCardType
import fr.matthstudio.themeteo.data.ForecastTechnicalInfo
import fr.matthstudio.themeteo.data.GpsCoordinates
import fr.matthstudio.themeteo.data.SavedLocation
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.ThemeMode
import fr.matthstudio.themeteo.data.UserLocationsRepository
import fr.matthstudio.themeteo.data.UserSettingsRepository
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.data.sameCoordinatesAs
import fr.matthstudio.themeteo.matchesLocation
import fr.matthstudio.themeteo.emagram.EmagramRepository
import fr.matthstudio.themeteo.emagram.EmagramSounding
import fr.matthstudio.themeteo.rainMapActivity.RadarPreviewData
import fr.matthstudio.themeteo.rainMapActivity.RadarRepository
import fr.matthstudio.themeteo.telemetry.TelemetryManager
import fr.matthstudio.themeteo.utilClasses.EnvironmentalUIModel
import fr.matthstudio.themeteo.utilClasses.FullSunCalculator
import fr.matthstudio.themeteo.utilClasses.FullSunData
import fr.matthstudio.themeteo.utilClasses.MoonCalculator
import fr.matthstudio.themeteo.utilClasses.MoonData
import fr.matthstudio.themeteo.utilClasses.mapToEnvironmentalUI
import fr.matthstudio.themeteo.widget.WidgetUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Calendar
import fr.matthstudio.themeteo.utilClasses.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * Ce ViewModel sert d'intermédiaire entre l'UI (WeatherScreen) et la logique de données (WeatherCache).
 * Il expose les états de l'application de manière simple et réactive pour que l'UI puisse les afficher.
 * Il gère également la logique de recherche de villes.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class) // Nécessaire pour l'opérateur debounce et flatMapLatest
class WeatherViewModel(
    private val weatherParser: WeatherParser,
    private val userLocationsRepository: UserLocationsRepository,
    private val userSettingsRepository: UserSettingsRepository,
    private val appContext: Application,
    private val telemetryManager: TelemetryManager
) : ViewModel() {

    val weatherService: WeatherService = (appContext as TheMeteo).container.weatherService
    private val radarRepository: RadarRepository = (appContext as TheMeteo).container.radarRepository
    private val emagramRepository: EmagramRepository = (appContext as TheMeteo).container.emagramRepository

    // --- 1. ÉTATS PRINCIPAUX EXPOSÉS À L'UI VIA APPSTATEMANAGER ---

    /**
     * Expose la localisation actuellement sélectionnée depuis AppStateManager.
     */
    val selectedLocation: StateFlow<LocationIdentifier> = AppStateManager.selectedLocation

    /**
     * Un flux qui émet toutes les secondes pour les mises à jour en temps réel.
     */
    private val ticker = flow {
        while (true) {
            emit(Unit)
            kotlinx.coroutines.delay(1_000.milliseconds)
        }
    }

    /**
     * Données solaires calculées centralement dans AppStateManager.
     */
    val sunData: StateFlow<FullSunData?> = AppStateManager.sunData

    /**
     * Données lunaires calculées centralement dans AppStateManager.
     */
    val moonData: StateFlow<MoonData?> = AppStateManager.moonData

    private val defaultUserSettings = UserSettings(true, LocationIdentifier.CurrentUserLocation, DefaultScreen.FORECAST_MAIN, true, TemperatureUnit.CELSIUS, WindUnit.KPH, "PENDING", false, null, null, false, true, false, ThemeMode.FIXED, true, true, false)

    /**
     * Expose les paramètres utilisateur depuis AppStateManager.
     */
    val userSettings: StateFlow<UserSettings> = AppStateManager.userSettings.map {
        it ?: defaultUserSettings
    }.stateIn(viewModelScope, SharingStarted.Eagerly, defaultUserSettings)

    /**
     * Expose les positions enregistrées par l'utilisateur depuis le WeatherCache.
     */
    val savedLocations: StateFlow<List<SavedLocation>> = AppStateManager.savedLocations

    /**
     * Expose la position GPS actuelle depuis AppStateManager.
     */
    val userLocation: StateFlow<GpsCoordinates?> = AppStateManager.currentGpsPosition

    /**
     * Expose le nom de la ville actuelle depuis AppStateManager.
     */
    val currentCityName: StateFlow<String?> = AppStateManager.currentCityName

    /**
     * Expose si la permission de localisation est accordée depuis AppStateManager.
     */
    val isLocationPermissionGranted: StateFlow<Boolean> = AppStateManager.isLocationPermissionGranted

    private val _optimisticBentoCardsOrder = MutableStateFlow<List<BentoCardType>?>(null)

    /**
     * Expose l'ordre des cartes Bento avec mise à jour optimiste pour éviter
     * tout clignotement entre le relâchement du drag et la persistance DataStore.
     */
    val bentoCardsOrder: StateFlow<List<BentoCardType>> = combine(
        userSettingsRepository.bentoCardsOrder,
        _optimisticBentoCardsOrder
    ) { savedOrder, optimisticOrder ->
        val isFoss = BuildConfig.BUILD_TYPE == "foss"
        val normalizedSaved = BentoCardType.normalizeOrder(savedOrder, isFoss)
        if (optimisticOrder != null) {
            val normalizedOptimistic = BentoCardType.normalizeOrder(optimisticOrder, isFoss)
            if (normalizedSaved == normalizedOptimistic) {
                _optimisticBentoCardsOrder.compareAndSet(optimisticOrder, null)
                normalizedSaved
            } else {
                normalizedOptimistic
            }
        } else {
            normalizedSaved
        }
    }.distinctUntilChanged().stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        BentoCardType.normalizeOrder(BentoCardType.entries, BuildConfig.BUILD_TYPE == "foss")
    )

    /**
     * Met à jour l'ordre des cartes Bento de manière optimiste puis persiste dans DataStore.
     */
    fun updateBentoCardsOrder(newOrder: List<BentoCardType>) {
        val normalized = BentoCardType.normalizeOrder(newOrder, BuildConfig.BUILD_TYPE == "foss")
        _optimisticBentoCardsOrder.value = normalized
        viewModelScope.launch {
            try {
                userSettingsRepository.updateBentoCardsOrder(normalized)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e("WeatherViewModel", "Erreur lors de la sauvegarde de l'ordre des cartes", e)
                _optimisticBentoCardsOrder.compareAndSet(normalized, null)
            }
        }
    }

    /**
     * Variable servant à forcer le rafraichissement, elle est incrémentée à chaque appel de refresh()
     */
    data class RefreshEvent(
        val counter: Int,
        val forceRefresh: Boolean,
        val timestamp: Long = System.currentTimeMillis()
    )

    private val _refreshEvent = MutableStateFlow(RefreshEvent(counter = 0, forceRefresh = false))
    val refreshEvent: StateFlow<RefreshEvent> = _refreshEvent.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val refreshCounter: StateFlow<Int> = _refreshEvent.map { it.counter }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val _locationSettingsException = MutableStateFlow<Exception?>(null)
    val locationSettingsException: StateFlow<Exception?> = _locationSettingsException.asStateFlow()

    private val _shouldShowPolicyUpdateDialog = MutableStateFlow(false)
    val shouldShowPolicyUpdateDialog: StateFlow<Boolean> = _shouldShowPolicyUpdateDialog.asStateFlow()

    private var remotePolicyUpdateInfo: PolicyUpdateInfo? = null

    private fun resolveCoords(location: LocationIdentifier, gpsCoords: GpsCoordinates?): GpsCoordinates? {
        val raw = when (location) {
            is LocationIdentifier.Saved -> GpsCoordinates(location.location.latitude, location.location.longitude)
            is LocationIdentifier.CurrentUserLocation -> gpsCoords
        } ?: return null

        // Arrondit les coordonnées à 3 décimales (~100m) pour filtrer le bruit des mises à jour GPS fréquentes (5s)
        val roundedLat = (raw.latitude * 1000.0).roundToInt() / 1000.0
        val roundedLon = (raw.longitude * 1000.0).roundToInt() / 1000.0
        return GpsCoordinates(roundedLat, roundedLon)
    }

    private data class LoadKey(val coords: GpsCoordinates, val refreshCounter: Int)

    private val _activeLoadsCount = MutableStateFlow(0)
    private val _completedShortTermKey = MutableStateFlow<LoadKey?>(null)
    private val _completedDailyKey = MutableStateFlow<LoadKey?>(null)
    private val _completedRainWithinHourKey = MutableStateFlow<LoadKey?>(null)
    private var lastDecodedRadarPreview: RadarPreviewData? = null

    private fun <T> Flow<T>.trackCoreLoad(
        key: LoadKey,
        completedKeyFlow: MutableStateFlow<LoadKey?>
    ): Flow<T> = flow {
        _activeLoadsCount.update { it + 1 }
        if (completedKeyFlow.value == key) {
            completedKeyFlow.value = null
        }
        try {
            collect { emit(it) }
            completedKeyFlow.value = key
        } finally {
            _activeLoadsCount.update { (it - 1).coerceAtLeast(0) }
        }
    }

    private fun <T> trackCoreLoadWithObservation(
        key: LoadKey,
        completedKeyFlow: MutableStateFlow<LoadKey?>,
        upstream: (onInitialLoadComplete: () -> Unit) -> Flow<T>
    ): Flow<T> = flow {
        var initialDone = false
        _activeLoadsCount.update { it + 1 }
        if (completedKeyFlow.value == key) {
            completedKeyFlow.value = null
        }
        val markInitialDone = {
            if (!initialDone) {
                initialDone = true
                completedKeyFlow.value = key
                _activeLoadsCount.update { (it - 1).coerceAtLeast(0) }
            }
        }
        try {
            upstream(markInitialDone).collect { emit(it) }
            markInitialDone()
        } finally {
            if (!initialDone) {
                _activeLoadsCount.update { (it - 1).coerceAtLeast(0) }
            }
        }
    }

    private fun <T> Flow<T>.trackAuxiliaryLoad(): Flow<T> = flow {
        _activeLoadsCount.update { it + 1 }
        try {
            collect { emit(it) }
        } finally {
            _activeLoadsCount.update { (it - 1).coerceAtLeast(0) }
        }
    }

    private suspend fun <T> withAuxiliaryLoad(block: suspend () -> T): T {
        _activeLoadsCount.update { it + 1 }
        return try {
            block()
        } finally {
            _activeLoadsCount.update { (it - 1).coerceAtLeast(0) }
        }
    }

    /**
     * Indique si la localisation actuelle ou sélectionnée est située dans le domaine de France
     * (défini par les métadonnées AROME). Conditionne l'affichage de la carte rain radar dans le forecast.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val isRainRadarAvailable: StateFlow<Boolean> = combine(
        selectedLocation,
        AppStateManager.currentGpsPosition,
        refreshCounter
    ) { loc, gps, _ ->
        resolveCoords(loc, gps)
    }.distinctUntilChanged().flatMapLatest { coords ->
        if (coords != null) {
            flow {
                emit(weatherService.isPointInFranceDomain(coords.latitude, coords.longitude))
            }.trackAuxiliaryLoad()
        } else {
            flowOf(false)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        run {
            val initialCoords = resolveCoords(AppStateManager.selectedLocation.value, AppStateManager.currentGpsPosition.value)
            if (initialCoords != null) {
                weatherService.isPointInFranceDomainSync(initialCoords.latitude, initialCoords.longitude)
            } else {
                false
            }
        }
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val isEmagramAvailable: StateFlow<Boolean> = combine(
        selectedLocation,
        AppStateManager.currentGpsPosition,
        refreshCounter
    ) { loc, gps, _ ->
        resolveCoords(loc, gps)
    }.distinctUntilChanged().flatMapLatest { coords ->
        if (coords != null) {
            flow {
                emit(emagramRepository.isAvailableAt(coords.latitude, coords.longitude))
            }.trackAuxiliaryLoad()
        } else {
            flowOf(false)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        run {
            val initialCoords = resolveCoords(AppStateManager.selectedLocation.value, AppStateManager.currentGpsPosition.value)
            if (initialCoords != null) {
                emagramRepository.isAvailableAtSync(initialCoords.latitude, initialCoords.longitude)
            } else {
                false
            }
        }
    )

    private val _isEmagramLoading = MutableStateFlow(false)
    val isEmagramLoading: StateFlow<Boolean> = _isEmagramLoading.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val emagramSounding: StateFlow<EmagramSounding?> = combine(
        selectedLocation,
        AppStateManager.currentGpsPosition,
        _refreshEvent,
        isEmagramAvailable
    ) { loc, gps, refresh, available ->
        Triple(resolveCoords(loc, gps), refresh, available)
    }.distinctUntilChanged().flatMapLatest { (coords, refresh, available) ->
        if (coords != null && available) {
            flow {
                val cached = emagramRepository.getCachedSounding(coords.latitude, coords.longitude)
                if (cached != null && !refresh.forceRefresh) {
                    _isEmagramLoading.value = false
                    emit(cached)
                } else {
                    _isEmagramLoading.value = true
                    emit(cached)
                    val loaded = emagramRepository.loadSounding(
                        lat = coords.latitude,
                        lon = coords.longitude,
                        forceRefresh = refresh.forceRefresh
                    )
                    _isEmagramLoading.value = false
                    emit(loaded)
                }
            }.trackAuxiliaryLoad()
        } else {
            _isEmagramLoading.value = false
            flowOf(null)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val next24hForecast: StateFlow<WeatherDataState> = combine(
        selectedLocation,
        AppStateManager.currentGpsPosition,
        _refreshEvent
    ) { loc, gps, refresh ->
        Triple(resolveCoords(loc, gps), refresh.counter, refresh.forceRefresh)
    }.distinctUntilChanged().flatMapLatest { (coords, counter, force) ->
        if (coords != null) {
            trackCoreLoadWithObservation(LoadKey(coords, counter), _completedShortTermKey) { onInitialLoadComplete ->
                flow {
                    val zoneId = weatherParser.resolveLocationZoneId(coords.latitude, coords.longitude)
                    emit(zoneId)
                }.flatMapLatest { zoneId ->
                    weatherParser.getShortTerm(
                        LocalDateTime.now(zoneId).withMinute(0).withSecond(0).withNano(0),
                        24,
                        coords.latitude,
                        coords.longitude,
                        forceRefresh = force,
                        keepObserving = true,
                        onInitialLoadComplete = onInitialLoadComplete,
                        requireFullDaysFromJPlus1 = false
                    )
                }
            }
        } else {
            flowOf(WeatherDataState.Loading)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        WeatherDataState.Loading
    )

    /**
     * État "Nuit" centralisé depuis AppStateManager.
     */
    val isNight: StateFlow<Boolean> = AppStateManager.isNight

    @OptIn(ExperimentalCoroutinesApi::class)
    val dailyForecast: StateFlow<WeatherDataState> = combine(
        selectedLocation,
        AppStateManager.currentGpsPosition,
        _refreshEvent
    ) { loc, gps, refresh ->
        Triple(resolveCoords(loc, gps), refresh.counter, refresh.forceRefresh)
    }.distinctUntilChanged().flatMapLatest { (coords, counter, force) ->
        if (coords != null) {
            trackCoreLoadWithObservation(LoadKey(coords, counter), _completedDailyKey) { onInitialLoadComplete ->
                flow {
                    val zoneId = weatherParser.resolveLocationZoneId(coords.latitude, coords.longitude)
                    emit(zoneId)
                }.flatMapLatest { zoneId ->
                    weatherParser.getDaily(
                        LocalDate.now(zoneId),
                        8,
                        coords.latitude,
                        coords.longitude,
                        forceRefresh = force,
                        keepObserving = true,
                        onInitialLoadComplete = onInitialLoadComplete
                    )
                }
            }
        } else {
            flowOf(WeatherDataState.Loading)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        WeatherDataState.Loading
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val forecastTechnicalInfo: StateFlow<ForecastTechnicalInfo?> = combine(
        selectedLocation,
        AppStateManager.currentGpsPosition,
        _refreshEvent
    ) { loc, gps, refresh ->
        val raw = when (loc) {
            is LocationIdentifier.Saved -> GpsCoordinates(loc.location.latitude, loc.location.longitude)
            is LocationIdentifier.CurrentUserLocation -> gps
        }
        Triple(resolveCoords(loc, gps), raw, refresh)
    }.distinctUntilChanged { old, new ->
        old.first == new.first &&
            old.third.counter == new.third.counter &&
            old.third.forceRefresh == new.third.forceRefresh
    }.flatMapLatest { (rounded, raw, refresh) ->
        val target = raw ?: rounded
        if (target != null) {
            flow {
                emit(weatherParser.getTechnicalInfo(target.latitude, target.longitude, forceRefresh = refresh.forceRefresh))
            }.trackAuxiliaryLoad()
        } else {
            flowOf(null)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    /**
     * Flow de WeatherDataState pour les données de qualité de l'air à la localisation selectionnée.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val airQualityResponse: StateFlow<WeatherDataState> = combine(
        selectedLocation,
        AppStateManager.currentGpsPosition,
        refreshCounter
    ) { loc, gps, counter ->
        Pair(resolveCoords(loc, gps), counter)
    }.distinctUntilChanged().flatMapLatest { (coords, _) ->
        if (coords != null) {
            flow {
                val airQuality = weatherService.getAirQuality(coords.latitude, coords.longitude, appContext)
                val airQualityForecast = weatherService.getAirQualityForecast(coords.latitude, coords.longitude, appContext)
                val pollen = weatherService.getPollenForecast(coords.latitude, coords.longitude, appContext)
                if (airQuality != null || airQualityForecast != null || pollen != null) {
                    emit(WeatherDataState.SuccessAirQuality(Triple(airQuality, airQualityForecast, pollen)))
                } else {
                    emit(WeatherDataState.Error("Air quality unavailable"))
                }
            }.trackAuxiliaryLoad()
        } else {
            flowOf(WeatherDataState.Error("GPS position unavailable"))
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        WeatherDataState.Loading
    )

    /**
     * Données environnementales formatées pour l'UI.
     */
    val environmentalData: StateFlow<EnvironmentalUIModel?> = combine(
        airQualityResponse,
        userSettings,
        selectedLocation,
        AppStateManager.currentGpsPosition,
        sunData
    ) { state, settings, loc, gps, sun ->
        if (state is WeatherDataState.SuccessAirQuality) {
            val coords = resolveCoords(loc, gps)
            val zoneId = coords?.let { weatherParser.resolveLocationZoneIdCached(it.latitude, it.longitude) }
                ?: sun?.zoneId
                ?: ZoneId.systemDefault()
            mapToEnvironmentalUI(state.data.first, state.data.second, state.data.third, settings.useEurAqi, zoneId)
        } else {
            null
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    /**
     * Flow de WeatherDataState pour les vigilances à la localisation selectionnée.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val weatherVigilanceInfo: StateFlow<WeatherDataState> = combine(
        selectedLocation,
        AppStateManager.currentGpsPosition,
        refreshCounter
    ) { loc, gps, counter ->
        Pair(resolveCoords(loc, gps), counter)
    }.distinctUntilChanged().flatMapLatest { (coords, _) ->
        if (coords != null) {
            flow {
                val vigilance = weatherService.getVigilanceForLocation(coords.latitude, coords.longitude)
                if (vigilance != null) {
                    emit(WeatherDataState.SuccessVigilance(vigilance))
                } else {
                    emit(WeatherDataState.Error("Vigilance unavailable"))
                }
            }.trackAuxiliaryLoad()
        } else {
            flowOf(WeatherDataState.Error("GPS position unavailable"))
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        WeatherDataState.Loading
    )

    private fun getMillisToNextFiveMinuteMark(): Long {
        val now = Calendar.getInstance()
        val minute = now.get(Calendar.MINUTE)
        val second = now.get(Calendar.SECOND)
        val millis = now.get(Calendar.MILLISECOND)

        // Nombre de minutes à ajouter pour atteindre le prochain multiple de 5.
        val minutesToNextBoundary = 5 - (minute % 5)

        // On convertit tout en millisecondes et on soustrait le temps déjà écoulé dans la minute courante
        return (minutesToNextBoundary * 60 * 1000L) - (second * 1000L) - millis
    }

    val fiveMinuteTicker: StateFlow<Long> = flow {
        // 1. Émission initiale immédiate au lancement
        emit(System.currentTimeMillis())

        while (true) {
            val delayMillis = getMillisToNextFiveMinuteMark()

            delay(delayMillis.milliseconds)

            emit(System.currentTimeMillis())
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = System.currentTimeMillis()
    )

    private suspend fun awaitAllWeatherDownloadsComplete(expectedKey: LoadKey) {
        val allIdleFlow = combine(
            _completedShortTermKey,
            _completedDailyKey,
            _completedRainWithinHourKey,
            _activeLoadsCount,
            _isRefreshing
        ) { shortKey, dailyKey, rainKey, activeCount, refreshing ->
            shortKey == expectedKey &&
                dailyKey == expectedKey &&
                rainKey == expectedKey &&
                activeCount == 0 &&
                !refreshing
        }.distinctUntilChanged()

        while (true) {
            allIdleFlow.first { it }
            // Short settle delay so any BentoCard (Vigilance, AirQuality, Pollen) that just
            // entered composition after layout also starts and completes before radar downloads.
            delay(250.milliseconds)
            if (
                _completedShortTermKey.value == expectedKey &&
                _completedDailyKey.value == expectedKey &&
                _completedRainWithinHourKey.value == expectedKey &&
                _activeLoadsCount.value == 0 &&
                !_isRefreshing.value
            ) {
                return
            }
        }
    }

    private val currentLoadKey: Flow<LoadKey?> = combine(
        selectedLocation,
        AppStateManager.currentGpsPosition,
        refreshCounter
    ) { loc, gps, counter ->
        resolveCoords(loc, gps)?.let { LoadKey(it, counter) }
    }.distinctUntilChanged()

    /**
     * Affiche immédiatement la dernière carte radar depuis le cache si disponible.
     * En mode économie d'énergie, aucun téléchargement réseau n'est jamais lancé (lecture cache uniquement).
     * Sinon, attend que toutes les autres données météo soient téléchargées avant de télécharger la dernière image.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val latestRadarPreview: StateFlow<RadarPreviewData?> = combine(
        currentLoadKey,
        isRainRadarAvailable,
        fiveMinuteTicker,
        AppStateManager.isBatterySaverActive,
        radarRepository.cacheVersion
    ) { loadKey, radarAvailable, ticker, isBatterySaver, cacheVersion ->
        RadarPreviewRequest(loadKey, radarAvailable, ticker, isBatterySaver, cacheVersion)
    }.distinctUntilChanged().flatMapLatest { request ->
        val loadKey = request.loadKey
        if (!request.radarAvailable || loadKey == null || BuildConfig.BUILD_TYPE == "foss") {
            flowOf(null)
        } else {
            flow<RadarPreviewData?> {
                try {
                    val cached = radarRepository.fetchLatestRadarFrame(
                        maxCandidates = 3,
                        cacheOnly = true,
                        existingPreview = lastDecodedRadarPreview
                    )
                    if (cached != null) {
                        lastDecodedRadarPreview = cached
                    }

                    if (request.isBatterySaver) {
                        emit(cached ?: lastDecodedRadarPreview?.takeIf { radarRepository.isLatestSlotTimestamp(it.timestamp) })
                        return@flow
                    }

                    if (cached != null) {
                        emit(cached)
                    }

                    if (loadKey.refreshCounter == 0 && cached != null && radarRepository.isLatestSlotTimestamp(cached.timestamp)) {
                        return@flow
                    }

                    awaitAllWeatherDownloadsComplete(loadKey)

                    if (AppStateManager.isBatterySaverActive.value) {
                        return@flow
                    }

                    val fresh = radarRepository.fetchLatestRadarFrame(
                        maxCandidates = 4,
                        forceRefreshMetadata = loadKey.refreshCounter > 0,
                        cacheOnly = false,
                        existingPreview = lastDecodedRadarPreview
                    )
                    if (fresh != null) {
                        lastDecodedRadarPreview = fresh
                        emit(fresh)
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Log.w("WeatherViewModel", "Failed to load latest radar preview: ${e.message}")
                }
            }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    private data class RadarPreviewRequest(
        val loadKey: LoadKey?,
        val radarAvailable: Boolean,
        val ticker: Long,
        val isBatterySaver: Boolean,
        val cacheVersion: Long
    )

    /**
     * Flow de WeatherDataState pour la pluie dans l'heure à la localisation selectionnée.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val rainWithinHour: StateFlow<WeatherDataState> = combine(
        selectedLocation,
        AppStateManager.currentGpsPosition,
        refreshCounter,
        fiveMinuteTicker
    ) { loc, gps, counter, ticker ->
        Triple(resolveCoords(loc, gps), counter, ticker)
    }.distinctUntilChanged().flatMapLatest { (coords, counter, _) ->
        if (coords != null) {
            flow {
                val rain = weatherService.getRainWithinHour(coords.latitude, coords.longitude)
                if (rain != null) {
                    emit(WeatherDataState.SuccessRainWithinHour(rain))
                } else {
                    emit(WeatherDataState.Error("Rain info unavailable"))
                }
            }.trackCoreLoad(LoadKey(coords, counter), _completedRainWithinHourKey)
        } else {
            flowOf(WeatherDataState.Error("GPS position unavailable"))
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        WeatherDataState.Loading
    )

    // --- 2. GESTION DE LA RECHERCHE DE VILLES (GEOCODING) ---

    // Le terme de recherche entré par l'utilisateur.
    private val _searchQuery = MutableStateFlow("")

    /**
     * État de la recherche de villes, réactif au changement de _searchQuery.
     * Utilise flatMapLatest pour annuler les recherches précédentes si l'utilisateur continue de taper.
     */
    val searchState: StateFlow<SearchState> = _searchQuery
        .debounce(300.milliseconds)
        .flatMapLatest { query ->
            if (query.length >= 2) {
                flow<SearchState> {
                    Log.d("WeatherViewModel", "Recherche lancée pour : $query")
                    emit(SearchState.Loading)
                    val results = weatherService.searchCity(query)
                    if (results == null) {
                        emit(SearchState.Error("Erreur réseau"))
                    } else if (results.isEmpty()) {
                        emit(SearchState.Empty)
                    } else {
                        emit(SearchState.Success(results))
                    }
                }
            } else {
                kotlinx.coroutines.flow.flowOf(SearchState.Idle)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SearchState.Idle
        )


    init {
        // Vérification des mises à jour des politiques
        viewModelScope.launch {
            checkPolicyUpdates()
        }
        refreshLocation()
    }

    private suspend fun checkPolicyUpdates() = withAuxiliaryLoad {
        val remoteInfo = weatherService.getPolicyUpdateInfo() ?: return@withAuxiliaryLoad

        if (remoteInfo.isUpdateRequired(BuildConfig.VERSION_CODE)) {
            val isAvailable = fr.matthstudio.themeteo.utilClasses.AppUpdateHelper.isPlayStoreUpdateAvailable(appContext)
            if (isAvailable) {
                AppStateManager.updateIsForcedUpdateRequired(true)
            } else {
                Log.d("WeatherViewModel", "Update is required by policy, but Play Store has no update available yet. Allowing current version.")
                AppStateManager.updateIsForcedUpdateRequired(false)
            }
        } else {
            AppStateManager.updateIsForcedUpdateRequired(false)
        }

        val resolved = remoteInfo.getPolicyForVersion(BuildConfig.VERSION_CODE) ?: return@withAuxiliaryLoad

        AppStateManager.updateResolvedPolicyInfo(resolved)
        remotePolicyUpdateInfo = remoteInfo

        val currentSettings = AppStateManager.userSettings.filterNotNull().first()

        if (!currentSettings.hasOpenedAppOnce) {
            userSettingsRepository.updateLastGcuUpdate(resolved.lastGcuUpdate)
            userSettingsRepository.updateLastPrivacyPolicyUpdate(resolved.lastPrivacyPolicyUpdate)
            userSettingsRepository.updateHasOpenedAppOnce(true)
        } else {
            val lastGcu = currentSettings.lastGcuUpdate
            val lastPriv = currentSettings.lastPrivacyPolicyUpdate

            val gcuChanged = lastGcu == null || resolved.lastGcuUpdate > lastGcu
            val privacyChanged = lastPriv == null || resolved.lastPrivacyPolicyUpdate > lastPriv

            if (gcuChanged || privacyChanged) {
                _shouldShowPolicyUpdateDialog.value = true
            }
        }
    }

    fun acceptPolicyUpdates() {
        viewModelScope.launch {
            val resolved = remotePolicyUpdateInfo?.getPolicyForVersion(BuildConfig.VERSION_CODE) ?: return@launch
            userSettingsRepository.updateLastGcuUpdate(resolved.lastGcuUpdate)
            userSettingsRepository.updateLastPrivacyPolicyUpdate(resolved.lastPrivacyPolicyUpdate)
            _shouldShowPolicyUpdateDialog.value = false
        }
    }

    fun markBackgroundLocationAsked() {
        viewModelScope.launch {
            userSettingsRepository.updateBackgroundLocationAsked(true)
        }
    }

    // --- 3. ACTIONS INITIÉES PAR L'UI ---

    /**
     * Met à jour la requête de recherche, ce qui déclenchera la recherche via le Flow collecté dans le `init`.
     */
    fun searchCity(query: String) {
        _searchQuery.value = query
    }

    /**
     * Efface la recherche et les résultats.
     */
    fun clearSearch() {
        _searchQuery.value = ""
    }

    private data class SunMoonCacheKey(
        val lat: Double,
        val lon: Double,
        val zoneId: ZoneId,
        val date: LocalDate
    )

    private var lastFullSunMoonKey: SunMoonCacheKey? = null
    private var fullSunMoonJob: Job? = null

    /**
     * Recalcule les positions astronomiques (Soleil & Lune) dans le fuseau horaire du lieu.
     * Lorsque [onlyCurrentPosition] est vrai et que le lieu, le fuseau et la date n'ont pas changé,
     * seules les positions instantanées sont recalculées (évite les 1440 itérations lunaires à chaque seconde).
     */
    fun recalculateSunMoonNow(onlyCurrentPosition: Boolean = false) {
        val location = AppStateManager.selectedLocation.value
        val coords = when (location) {
            is LocationIdentifier.Saved -> GpsCoordinates(location.location.latitude, location.location.longitude)
            is LocationIdentifier.CurrentUserLocation -> AppStateManager.currentGpsPosition.value
        } ?: return

        val lat = (coords.latitude * 1000.0).roundToInt() / 1000.0
        val lon = (coords.longitude * 1000.0).roundToInt() / 1000.0

        val savedTz = (location as? LocationIdentifier.Saved)?.location?.timezone
        val cachedTz = weatherService.getCachedTimezone(lat, lon)
        val immediateZoneStr = savedTz ?: cachedTz
        val immediateZone = immediateZoneStr?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            ?: ZoneId.systemDefault()

        val todayInZone = LocalDate.now(immediateZone)
        val cacheKey = SunMoonCacheKey(lat, lon, immediateZone, todayInZone)
        val existingSun = AppStateManager.sunData.value
        val existingMoon = AppStateManager.moonData.value

        if (onlyCurrentPosition &&
            lastFullSunMoonKey == cacheKey &&
            existingSun != null &&
            existingMoon != null &&
            existingSun.zoneId == immediateZone &&
            existingMoon.zoneId == immediateZone &&
            immediateZoneStr != null
        ) {
            val nowInZone = LocalDateTime.now(immediateZone)
            val sunPos = FullSunCalculator(lat, lon, immediateZone).getCurrentPosition(nowInZone)
            val moonPos = MoonCalculator(lat, lon, immediateZone).getMoonPosition(nowInZone)
            AppStateManager.updateSunData(existingSun.copy(currentPosition = sunPos))
            AppStateManager.updateIsNight(sunPos.elevation <= 0.0)
            AppStateManager.updateMoonData(existingMoon.copy(currentPosition = moonPos))
            return
        }

        if (fullSunMoonJob?.isActive == true && onlyCurrentPosition) {
            return
        }

        fullSunMoonJob?.cancel()
        fullSunMoonJob = viewModelScope.launch {
            val resolvedTzStr = immediateZoneStr ?: withAuxiliaryLoad {
                weatherService.getTimezoneFromCoords(lat, lon, appContext)
            }
            val targetZone = resolvedTzStr?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: immediateZone

            if (resolvedTzStr != null && location is LocationIdentifier.Saved && location.location.timezone != resolvedTzStr) {
                userLocationsRepository.updateLocationTimezone(
                    location.location.latitude,
                    location.location.longitude,
                    resolvedTzStr
                )
                AppStateManager.updateSelectedLocation(
                    LocationIdentifier.Saved(location.location.copy(timezone = resolvedTzStr))
                )
            }

            val targetDate = LocalDate.now(targetZone)
            val (sunData, moonData) = withContext(Dispatchers.Default) {
                val sunCalc = FullSunCalculator(lat, lon, targetZone)
                val sData = sunCalc.getCompleteSunData(targetDate)

                val moonCalc = MoonCalculator(lat, lon, targetZone)
                val currentPos = moonCalc.getMoonPosition(LocalDateTime.now(targetZone))
                val dailyEvents = moonCalc.getDailyEvents(targetDate)
                val mData = MoonData(
                    dailyEvents = dailyEvents,
                    currentPosition = currentPos,
                    zoneId = targetZone,
                    isNorthernHemisphere = lat >= 0.0
                )
                Pair(sData, mData)
            }

            lastFullSunMoonKey = SunMoonCacheKey(lat, lon, targetZone, targetDate)
            if (AppStateManager.selectedLocation.value.matchesLocation(location)) {
                AppStateManager.updateSunData(sunData)
                AppStateManager.updateIsNight(sunData.currentPosition.elevation <= 0.0)
                AppStateManager.updateMoonData(moonData)
            }
        }
    }

    /**
     * Méthode appelée par l'UI pour demander un changement de localisation.
     * Le ViewModel transmet cette demande au WeatherCache, qui est la source de vérité.
     */
    fun selectLocation(location: LocationIdentifier) {
        if (!AppStateManager.selectedLocation.value.matchesLocation(location)) {
            AppStateManager.updateSelectedLocation(location)
        }
    }

    /**
     * Méthode appelée par l'UI pour supprimer une localisation.
     */
     fun removeLocation(location: SavedLocation) {
        viewModelScope.launch {
            val remaining = userLocationsRepository.removeLocation(location)
            val fallback = remaining.firstOrNull()?.let { LocationIdentifier.Saved(it) }
                ?: LocationIdentifier.CurrentUserLocation
            val targetId = LocationIdentifier.Saved(location)
            if (AppStateManager.selectedLocation.value.matchesLocation(targetId)) {
                AppStateManager.updateSelectedLocation(fallback)
            }
            val currentDefault = userSettingsRepository.defaultLocation.first()
            if (currentDefault != null && currentDefault.matchesLocation(targetId)) {
                userSettingsRepository.updateDefaultLocation(fallback)
                WidgetUtils.updateAllWidgets(appContext)
            }
        }
    }

    /**
     * Méthode appelée par l'UI pour ajouter une nouvelle localisation.
     */
     fun addLocation(location: SavedLocation) {
        viewModelScope.launch {
            userLocationsRepository.addLocation(location)
        }
    }

    /**
     * Méthode appelée par l'UI pour réorganiser les lieux.
     */
    fun reorderLocations(newList: List<SavedLocation>) {
        viewModelScope.launch {
            userLocationsRepository.reorderLocations(newList)
        }
    }

    /**
     * Méthode appelée par l'UI pour renommer un lieu.
     */
    fun renameLocation(location: SavedLocation, newName: String) {
        viewModelScope.launch {
            val renamed = userLocationsRepository.renameLocation(location, newName) ?: return@launch
            val oldId = LocationIdentifier.Saved(location)
            val newId = LocationIdentifier.Saved(renamed)
            if (AppStateManager.selectedLocation.value.matchesLocation(oldId)) {
                AppStateManager.updateSelectedLocation(newId)
            }
            val currentDefault = userSettingsRepository.defaultLocation.first()
            if (currentDefault != null && currentDefault.matchesLocation(oldId)) {
                userSettingsRepository.updateDefaultLocation(newId)
            }
            WidgetUtils.updateAllWidgets(appContext)
        }
    }

    fun addLocationFromMap(coords: GpsCoordinates, name: String) {
        viewModelScope.launch {
            val newLocation = SavedLocation(
                name = name,
                latitude = coords.latitude,
                longitude = coords.longitude,
                country = "Unknown"
            )
            val saved = userLocationsRepository.addLocation(newLocation)
            selectLocation(LocationIdentifier.Saved(saved))
        }
    }

    /**
     * Méthode pour définir la position par défaut
     */
    fun setDefaultLocation(location: LocationIdentifier) {
        viewModelScope.launch {
            userSettingsRepository.updateDefaultLocation(location)
            WidgetUtils.updateAllWidgets(appContext)
        }
    }

    /**
     * Retourne un Flow de WeatherDataState pour une période précise.
     * Applique la règle de la journée complète (24/24) à partir de J+1.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getForecastForRange(startDateTime: LocalDateTime, endDateTime: LocalDateTime): Flow<WeatherDataState> {
        val reqDate = startDateTime.toLocalDate()
        return combine(
            selectedLocation,
            AppStateManager.currentGpsPosition,
            refreshCounter
        ) { loc, gps, counter ->
            Pair(resolveCoords(loc, gps), counter)
        }.distinctUntilChanged().flatMapLatest { (coords, _) ->
            if (coords == null) {
                flowOf(WeatherDataState.Loading)
            } else {
                val durationInHours = Duration.between(startDateTime, endDateTime).toHours().coerceAtLeast(1)
                val lat = coords.latitude
                val lon = coords.longitude

                flow {
                    emit(weatherParser.resolveLocationZoneId(lat, lon))
                }.flatMapLatest { zoneId ->
                    val today = LocalDate.now(zoneId)
                    val daysDiff = ChronoUnit.DAYS.between(today, reqDate)

                    if (daysDiff < 3) {
                        weatherParser.getShortTerm(startDateTime, durationInHours.toInt(), lat, lon, keepObserving = true).flatMapLatest { shortState ->
                            val canUseShort = if (daysDiff <= 0L) {
                                shortState is WeatherDataState.SuccessShortTermHourly && shortState.data.size >= 12
                            } else {
                                shortState is WeatherDataState.SuccessShortTermHourly &&
                                    shortState.data.size >= WeatherParser.expectedHoursInLocalDay(reqDate, zoneId)
                            }
                            if (canUseShort) {
                                flowOf(shortState)
                            } else {
                                weatherParser.getMediumTerm(startDateTime, endDateTime, lat, lon).flatMapLatest { medState ->
                                    if (medState is WeatherDataState.SuccessMediumTermHourly && medState.data.size >= 8) {
                                        flowOf(medState)
                                    } else {
                                        weatherParser.getLongTerm(reqDate, reqDate, lat, lon)
                                    }
                                }
                            }
                        }
                    } else {
                        weatherParser.getMediumTerm(startDateTime, endDateTime, lat, lon).flatMapLatest { medState ->
                            if (medState is WeatherDataState.SuccessMediumTermHourly && medState.data.size >= 8) {
                                flowOf(medState)
                            } else {
                                weatherParser.getLongTerm(reqDate, reqDate, lat, lon)
                            }
                        }
                    }
                }
            }
        }
    }

    private var lastRefreshTimestamp: Long = System.currentTimeMillis()
    private var lastLoadedDate: LocalDate = LocalDate.now()

    /**
     * Rafraîchit uniquement la localisation GPS lors du retour au premier plan,
     * sans forcer le retéléchargement si les coordonnées arrondies (~100m) n'ont pas changé.
     */
    suspend fun refreshLocationInternal(): GpsCoordinates? {
        val app = appContext as? TheMeteo
        val granted = app?.container?.locationProvider?.checkLocationPermission()
            ?: AppStateManager.isLocationPermissionGranted.value
        AppStateManager.updateLocationPermission(granted)
        if (granted && app != null && AppStateManager.selectedLocation.value is LocationIdentifier.CurrentUserLocation) {
            val coords = app.container.locationProvider.getCurrentLocation()
            if (coords != null) {
                AppStateManager.updateGpsPosition(coords)
                return coords
            }
        }
        return AppStateManager.currentGpsPosition.value
    }

    fun refreshLocation() {
        viewModelScope.launch {
            refreshLocationInternal()
        }
    }

    fun onResume() {
        viewModelScope.launch {
            refreshLocationInternal()
            recalculateSunMoonNow()
            val now = LocalDate.now()
            val isDateChanged = now != lastLoadedDate
            val isStale = (System.currentTimeMillis() - lastRefreshTimestamp) > 15 * 60 * 1000L
            if (isDateChanged || isStale) {
                refresh(force = false)
            }
        }
    }

    fun consumeLocationSettingsException() {
        _locationSettingsException.value = null
    }

    fun refresh(force: Boolean = true) {
        viewModelScope.launch {
            if (force) {
                _isRefreshing.value = true
            }
            try {
                withAuxiliaryLoad {
                    weatherParser.clearCacheTimes()
                    val gps = refreshLocationInternal()
                    val coords = resolveCoords(AppStateManager.selectedLocation.value, gps)
                    recalculateSunMoonNow()

                    if (force && coords != null) {
                        try {
                            weatherParser.forceRefreshAll(coords.latitude, coords.longitude)
                        } catch (e: Exception) {
                            Log.e("WeatherViewModel", "forceRefreshAll failed", e)
                        }
                    }

                    _refreshEvent.value = RefreshEvent(
                        counter = _refreshEvent.value.counter + 1,
                        forceRefresh = false
                    )
                    lastRefreshTimestamp = System.currentTimeMillis()
                    lastLoadedDate = LocalDate.now()
                }
            } finally {
                if (force) {
                    _isRefreshing.value = false
                }
            }
        }
    }

    // --- 4. NETTOYAGE ---

    override fun onCleared() {
        super.onCleared()
    }
}