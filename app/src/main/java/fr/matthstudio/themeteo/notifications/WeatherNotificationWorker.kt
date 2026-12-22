/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.notifications

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.ShortTermStepUI
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.data.AlertStateRepository
import fr.matthstudio.themeteo.data.GpsCoordinates
import fr.matthstudio.themeteo.data.VigilanceAlertState
import fr.matthstudio.themeteo.forecastMainActivity.PrecipitationAlertPhase
import fr.matthstudio.themeteo.forecastMainActivity.resolvePrecipitationAlertPhase
import java.time.Duration
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import fr.matthstudio.themeteo.utilClasses.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class WeatherNotificationWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    private val app = context.applicationContext as TheMeteo
    private val weatherService = app.container.weatherService
    private val weatherParser = app.container.weatherParser
    private val notificationHelper = NotificationHelper(context)

    override suspend fun doWork(): Result {
        val isFollowUp = inputData.getBoolean(KEY_IS_FOLLOW_UP, false)
        val isRainWakeUp = inputData.getBoolean(KEY_IS_RAIN_WAKEUP, false)
        val nowMs = System.currentTimeMillis()
        Log.d("WeatherWorker", "Starting background weather check (isFollowUp=$isFollowUp, isRainWakeUp=$isRainWakeUp)")

        val userSettings = app.container.userSettingsRepository
        val enableVigilance = userSettings.enableVigilanceNotifications.first()
        val enableRain = userSettings.enableRainNotifications.first()
        val alertState = app.container.alertStateRepository

        alertState.clearExpiredRainDismissals(nowMs, DISMISS_COOLDOWN_MS)

        if (!enableRain) {
            notificationHelper.cancelAllRainNotifications()
            cancelFollowUpWork(applicationContext)
            cancelWakeUpWork(applicationContext)
        }

        if (!enableVigilance && !enableRain) {
            Log.d("WeatherWorker", "All weather notifications disabled; cancelling work")
            cancelWork(applicationContext)
            return Result.success()
        }

        val rainSleeping = isRainSleeping(applicationContext, nowMs)
        if (isRainWakeUp && !rainSleeping) {
            ensureWorkScheduled(applicationContext, enableRain = enableRain, enableVigilance = enableVigilance)
        }

        if (rainSleeping && enableRain) {
            cancelFollowUpWork(applicationContext)
            if (!enableVigilance) {
                Log.d("WeatherWorker", "Rain worker is sleeping until ${getRainSleepUntilMs(applicationContext)}; skipping run")
                return Result.success()
            } else {
                updateWorkInterval(applicationContext, 60L)
            }
        }

        val userLocations = app.container.userLocationsRepository

        // Résout la position GPS à la demande si la permission est accordée
        val currentGpsCoords: GpsCoordinates? = if (app.container.locationProvider.checkLocationPermission()) {
            app.container.locationProvider.getCurrentLocation()?.also {
                AppStateManager.updateGpsPosition(it)
            } ?: AppStateManager.currentGpsPosition.value
        } else {
            AppStateManager.currentGpsPosition.value
        }

        // 1. Collect locations
        val savedLocations = userLocations.savedLocations.first()
        val defaultLocation = userSettings.defaultLocation.first() ?: LocationIdentifier.CurrentUserLocation

        val allLocations = mutableListOf<LocationIdentifier>()
        if (currentGpsCoords != null) {
            allLocations.add(LocationIdentifier.CurrentUserLocation)
        }
        savedLocations.forEach { allLocations.add(LocationIdentifier.Saved(it)) }

        // 2. Fetch data and analyze
        // En suivi ciblé pluie (follow-up), on ne télécharge que la pluie.
        // En exécution périodique, on vérifie aussi la vigilance au moins toutes les ~55 min
        // même lorsque l'intervalle pluie est passé à 15 min.
        if (!isFollowUp && !isRainWakeUp && enableVigilance) {
            val lastVigilanceCheck = getLastVigilanceCheckTime(applicationContext)
            val intervalMinutes = getScheduledIntervalMinutes(applicationContext)
            if (intervalMinutes >= 60L || (nowMs - lastVigilanceCheck >= VIGILANCE_MIN_INTERVAL_MS)) {
                checkVigilance(allLocations, currentGpsCoords, alertState)
                setLastVigilanceCheckTime(applicationContext, nowMs)
            }
        }
        if (enableRain && !rainSleeping) {
            checkRain(defaultLocation, currentGpsCoords, alertState)
        }

        return Result.success()
    }

    private fun resolveCoords(
        location: LocationIdentifier,
        currentGpsCoords: GpsCoordinates?
    ): GpsCoordinates? = when (location) {
        is LocationIdentifier.CurrentUserLocation -> currentGpsCoords
        is LocationIdentifier.Saved -> GpsCoordinates(location.location.latitude, location.location.longitude)
    }

    private fun roundedKey(coords: GpsCoordinates): Pair<Int, Int> {
        return Pair((coords.latitude * 100.0).roundToInt(), (coords.longitude * 100.0).roundToInt())
    }

    private suspend fun checkVigilance(
        locations: List<LocationIdentifier>,
        currentGpsCoords: GpsCoordinates?,
        alertStateRepository: AlertStateRepository
    ) {
        val lastStates = alertStateRepository.lastVigilanceStates.first()
        val parisZone = ZoneId.of("Europe/Paris")
        val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        val grouped = LinkedHashMap<Pair<Int, Int>, MutableList<Pair<LocationIdentifier, GpsCoordinates>>>()
        for (location in locations) {
            val coords = resolveCoords(location, currentGpsCoords) ?: continue
            grouped.getOrPut(roundedKey(coords)) { mutableListOf() }.add(location to coords)
        }

        val stateUpdates = LinkedHashMap<String, VigilanceAlertState>()

        for ((_, groupEntries) in grouped) {
            val (primaryLocation, coords) = groupEntries.first()
            // Utilise le cache partagé (1 seul téléchargement national pour toutes les villes françaises)
            val vigilance = weatherService.getVigilanceForLocation(coords.latitude, coords.longitude) ?: continue
            val currentPhenomena = vigilance.alerts.associate { it.phenomenonId to it.maxColorId }
            val nextState = VigilanceAlertState(
                departmentCode = vigilance.departmentCode,
                maxColorId = vigilance.maxColorId,
                phenomenonLevels = currentPhenomena
            )

            for ((location, _) in groupEntries) {
                val locationKey = Json.encodeToString(location)
                val prev = lastStates[locationKey]
                val deptChanged = prev != null && prev.departmentCode.isNotEmpty() && prev.departmentCode != vigilance.departmentCode
                val baselineMax = if (prev == null || deptChanged) 1 else prev.maxColorId
                val baselinePhenomena = if (prev == null || deptChanged) emptyMap() else prev.phenomenonLevels

                val escalatedAlert = vigilance.alerts
                    .filter { alert ->
                        alert.maxColorId >= 2 && alert.maxColorId > (baselinePhenomena[alert.phenomenonId] ?: 1)
                    }
                    .maxByOrNull { it.maxColorId }
                val shouldNotify = vigilance.maxColorId >= 2 && (vigilance.maxColorId > baselineMax || escalatedAlert != null)

                if (shouldNotify) {
                    val mainAlert = escalatedAlert ?: vigilance.alerts.maxByOrNull { it.maxColorId }
                    val notifyLevel = mainAlert?.maxColorId ?: vigilance.maxColorId
                    val locName = when (location) {
                        is LocationIdentifier.CurrentUserLocation -> applicationContext.getString(R.string.current_location)
                        is LocationIdentifier.Saved -> location.location.name
                    }
                    val phenomenonName = applicationContext.getString(mapPhenomenonIdToName(mainAlert?.phenomenonId ?: ""))
                    val title = "${getVigilanceLevelName(notifyLevel, true).replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }} : ${phenomenonName.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }}"

                    val relevantStep = mainAlert?.steps?.firstOrNull { it.colorId == notifyLevel }
                        ?: mainAlert?.steps?.firstOrNull()

                    val text = if (relevantStep != null) {
                        try {
                            val start = OffsetDateTime.parse(relevantStep.beginTime).atZoneSameInstant(parisZone).format(timeFormatter)
                            val end = OffsetDateTime.parse(relevantStep.endTime).atZoneSameInstant(parisZone).format(timeFormatter)
                            applicationContext.getString(R.string.vigilance_duration, start, end, locName)
                        } catch (e: Exception) {
                            ""
                        }
                    } else ""

                    val posted = notificationHelper.showVigilanceNotification(
                        title = title,
                        message = text,
                        level = notifyLevel,
                        location = location,
                        locationKey = locationKey
                    )
                    if (posted) {
                        stateUpdates[locationKey] = nextState
                    }
                } else if (prev == null || deptChanged || prev.maxColorId != nextState.maxColorId || prev.phenomenonLevels != nextState.phenomenonLevels) {
                    stateUpdates[locationKey] = nextState
                }
            }
            // Keep reference clear if primaryLocation wasn't used directly beyond groupEntries
            @Suppress("UNUSED_EXPRESSION")
            primaryLocation
        }

        alertStateRepository.updateVigilanceStates(stateUpdates)
    }

    private suspend fun checkRain(
        defaultLocation: LocationIdentifier,
        currentGpsCoords: GpsCoordinates?,
        alertStateRepository: AlertStateRepository
    ) {
        val targets = mutableListOf<LocationIdentifier>()
        targets.add(defaultLocation)
        if (defaultLocation !is LocationIdentifier.CurrentUserLocation && currentGpsCoords != null) {
            targets.add(LocationIdentifier.CurrentUserLocation)
        }

        val lastNotifications = alertStateRepository.lastRainNotifications.first()
        val lastDismissals = alertStateRepository.lastRainDismissals.first()
        val nowMs = System.currentTimeMillis()
        val nowUtc = LocalDateTime.now(ZoneOffset.UTC)
        val currentHourUtc = nowUtc.withMinute(0).withSecond(0).withNano(0)

        var isRainSoonInAnyLocation = false
        var minFollowUpDelayMs: Long? = null
        val activeNotifiedLocationKeys = HashSet<String>()

        // Deduplicate network fetches by rounded coordinates while preserving all matching target keys
        val groupedTargets = LinkedHashMap<Pair<Int, Int>, MutableList<Pair<LocationIdentifier, GpsCoordinates>>>()
        for (location in targets) {
            val coords = resolveCoords(location, currentGpsCoords) ?: continue
            groupedTargets.getOrPut(roundedKey(coords)) { mutableListOf() }.add(location to coords)
        }

        fun considerFollowUp(delayMs: Long) {
            val clamped = delayMs.coerceAtLeast(MIN_FOLLOW_UP_DELAY_MS)
            val current = minFollowUpDelayMs
            if (current == null || clamped < current) {
                minFollowUpDelayMs = clamped
            }
        }

        for ((_, groupEntries) in groupedTargets) {
            val (location, coords) = groupEntries.first()
            val groupKeys = groupEntries.map { Json.encodeToString(it.first) }
            val locationKey = groupKeys.first()

            val canSendNotification = groupKeys.any { key ->
                val lastNotifTime = lastNotifications[key] ?: 0L
                val lastDismissTime = lastDismissals[key] ?: 0L
                val isDismissedAfterNotif = lastDismissTime > lastNotifTime
                if (isDismissedAfterNotif) {
                    nowMs - lastDismissTime >= DISMISS_COOLDOWN_MS
                } else {
                    nowMs - lastNotifTime >= UPDATE_MIN_INTERVAL_MS
                }
            }

            val zoneId = weatherParser.resolveLocationZoneId(coords.latitude, coords.longitude)
            val nowZdt = ZonedDateTime.now(zoneId)

            val locationStr = if (location is LocationIdentifier.Saved) {
                location.location.name
            } else {
                applicationContext.getString(R.string.current_location)
            }

            // 1. Vérification Météo-France "Pluie dans l'heure" (données fraîches sans cache RAM périmé)
            val rainWithinHour = weatherService.getRainWithinHour(
                lat = coords.latitude,
                lon = coords.longitude,
                forceRefresh = true
            )
            val parsedMfSlots: List<Pair<ZonedDateTime, Int>> = rainWithinHour
                ?.takeIf { it.properties.rainProductAvailable == 1 }
                ?.properties
                ?.forecast
                ?.mapNotNull { slot ->
                    try {
                        val localZdt = OffsetDateTime.parse(slot.time).atZoneSameInstant(zoneId)
                        localZdt to slot.rainIntensity
                    } catch (e: Exception) {
                        null
                    }
                }
                ?.takeIf { slots ->
                    slots.isNotEmpty() && !slots.last().first.isBefore(nowZdt.minusMinutes(10))
                }
                ?: emptyList()

            val hasValidMfForecast = parsedMfSlots.isNotEmpty()
            val shortForecast = weatherParser.getCachedOrFetchShortTerm(coords.latitude, coords.longitude)

            fun findNearestStepUtc(steps: List<ShortTermStepUI>?, targetUtc: LocalDateTime): ShortTermStepUI? {
                if (steps.isNullOrEmpty()) return null
                val targetHour = targetUtc.withMinute(0).withSecond(0).withNano(0)
                return steps.find { it.time.withMinute(0).withSecond(0).withNano(0) == targetHour }
                    ?: steps.minByOrNull { abs(Duration.between(it.time, targetUtc).toMinutes()) }
                        ?.takeIf { abs(Duration.between(it.time, targetUtc).toMinutes()) <= 90 }
            }

            fun phaseStrings(phase: PrecipitationAlertPhase): Triple<Int, Int, Int> = when (phase) {
                PrecipitationAlertPhase.SNOW -> Triple(R.string.snow_alert_title, R.string.snow_ongoing, R.string.snow_at_format)
                PrecipitationAlertPhase.MIXED -> Triple(R.string.mixed_alert_title, R.string.mixed_ongoing, R.string.mixed_at_format)
                PrecipitationAlertPhase.FREEZING_RAIN -> Triple(R.string.freezing_rain_alert_title, R.string.freezing_rain_ongoing, R.string.freezing_rain_at_format)
                PrecipitationAlertPhase.RAIN -> Triple(R.string.rain_alert_title, R.string.rain_ongoing, R.string.rain_at_format)
            }

            if (hasValidMfForecast) {
                val currentSlot = parsedMfSlots.lastOrNull { (time, _) ->
                    !time.isAfter(nowZdt) && !time.isBefore(nowZdt.minusMinutes(15))
                } ?: parsedMfSlots.firstOrNull { (time, _) ->
                    !time.isBefore(nowZdt.minusMinutes(15)) && !time.isAfter(nowZdt.plusMinutes(5))
                }

                val isRainingNow = currentSlot != null && currentSlot.second > 1

                if (isRainingNow) {
                    isRainSoonInAnyLocation = true
                    activeNotifiedLocationKeys.add(locationKey)

                    val endSlot = parsedMfSlots.firstOrNull { (time, intensity) ->
                        time.isAfter(nowZdt) && intensity <= 1
                    }
                    val msUntilEnd = endSlot?.let {
                        Duration.between(nowZdt, it.first).toMillis()
                    }
                    val timeoutMs = (msUntilEnd ?: ONGOING_RAIN_TIMEOUT_MS)
                        .coerceIn(10 * 60 * 1000L, 40 * 60 * 1000L)

                    if (canSendNotification) {
                        val phase = resolvePrecipitationAlertPhase(findNearestStepUtc(shortForecast?.steps, currentHourUtc))
                        val (titleRes, ongoingRes, _) = phaseStrings(phase)
                        val message = "${applicationContext.getString(ongoingRes)} ($locationStr)"
                        val posted = notificationHelper.showRainNotification(
                            title = applicationContext.getString(titleRes),
                            message = message,
                            locationKey = locationKey,
                            location = location,
                            timeoutAfterMs = timeoutMs
                        )
                        if (posted) {
                            alertStateRepository.updateRainNotificationTimes(groupKeys, nowMs)
                        }
                    }

                    // Planifie une revérification à la fin prévue (ou 15 min max) pour nettoyer/mettre à jour
                    val endFollowUpMs = (msUntilEnd ?: (15 * 60 * 1000L)).coerceAtMost(15 * 60 * 1000L)
                    considerFollowUp(endFollowUpMs)
                    continue
                }

                // Pas de pluie en cours : cherche le premier créneau STRICTEMENT futur avec pluie
                val nextFutureMfRain = parsedMfSlots.firstOrNull { (time, intensity) ->
                    time.isAfter(nowZdt) && intensity > 1
                }

                if (nextFutureMfRain != null) {
                    isRainSoonInAnyLocation = true
                    activeNotifiedLocationKeys.add(locationKey)

                    val msUntilRain = Duration.between(nowZdt, nextFutureMfRain.first).toMillis()
                    // Expire automatiquement 5 min après l'heure annoncée si Doze empêche le rafraîchissement
                    val timeoutMs = (msUntilRain + 5 * 60 * 1000L)
                        .coerceIn(10 * 60 * 1000L, 45 * 60 * 1000L)

                    if (canSendNotification) {
                        val targetUtc = nextFutureMfRain.first.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
                        val phase = resolvePrecipitationAlertPhase(findNearestStepUtc(shortForecast?.steps, targetUtc))
                        val (titleRes, _, atFormatRes) = phaseStrings(phase)
                        val timeStr = String.format("%02d:%02d", nextFutureMfRain.first.hour, nextFutureMfRain.first.minute)
                        val message = applicationContext.getString(atFormatRes, "$timeStr ($locationStr)")
                        val posted = notificationHelper.showRainNotification(
                            title = applicationContext.getString(titleRes),
                            message = message,
                            locationKey = locationKey,
                            location = location,
                            timeoutAfterMs = timeoutMs
                        )
                        if (posted) {
                            alertStateRepository.updateRainNotificationTimes(groupKeys, nowMs)
                        }
                    }

                    // Revérifie à l'heure prévue (plafonné à 15 min) pour basculer vers "Pluie en cours" ou annuler
                    considerFollowUp(msUntilRain.coerceAtMost(15 * 60 * 1000L))
                    continue
                }
            }

            // 2. Vérification court terme (AROME / IFS) sur 6h via le cache partagé.
            // Si Météo-France a déjà confirmé l'absence de pluie dans l'heure, on ne regarde qu'après son horizon.
            if (shortForecast != null) {
                if (!hasValidMfForecast) {
                    val currentStep = shortForecast.steps.find {
                        it.time.withMinute(0).withSecond(0).withNano(0) == currentHourUtc
                    }
                    if (currentStep != null && currentStep.precipitation > 0.1f) {
                        isRainSoonInAnyLocation = true
                        activeNotifiedLocationKeys.add(locationKey)

                        if (canSendNotification) {
                            val phase = resolvePrecipitationAlertPhase(currentStep)
                            val (titleRes, ongoingRes, _) = phaseStrings(phase)
                            val message = "${applicationContext.getString(ongoingRes)} ($locationStr)"
                            val posted = notificationHelper.showRainNotification(
                                title = applicationContext.getString(titleRes),
                                message = message,
                                locationKey = locationKey,
                                location = location,
                                timeoutAfterMs = ONGOING_RAIN_TIMEOUT_MS
                            )
                            if (posted) {
                                alertStateRepository.updateRainNotificationTimes(groupKeys, nowMs)
                            }
                        }

                        considerFollowUp(15 * 60 * 1000L)
                        continue
                    }
                }

                val minStepUtc = if (hasValidMfForecast) {
                    parsedMfSlots.last().first.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
                } else {
                    nowUtc
                }

                val nextRainStep = shortForecast.steps.firstOrNull { step ->
                    step.time.plusHours(1).isAfter(minStepUtc) &&
                        step.time.isBefore(nowUtc.plusHours(6)) &&
                        step.precipitation > 0.1f
                }

                if (nextRainStep != null) {
                    activeNotifiedLocationKeys.add(locationKey)

                    val stepStartZdt = nextRainStep.time.atZone(ZoneOffset.UTC)
                        .withZoneSameInstant(zoneId)
                    val minStepZdt = minStepUtc.atZone(ZoneOffset.UTC)
                        .withZoneSameInstant(zoneId)
                    val localTime = if (stepStartZdt.isBefore(minStepZdt)) minStepZdt else stepStartZdt
                    val msUntilRain = Duration.between(nowZdt, localTime).toMillis().coerceAtLeast(0L)

                    // Bascule en mode 15 min dès que la pluie approche à moins de 2h
                    // pour affiner avec le radar Météo-France avant qu'elle n'arrive.
                    if (msUntilRain <= 2 * 60 * 60 * 1000L) {
                        isRainSoonInAnyLocation = true
                    }

                    // Expire juste après l'heure prévue (ou 65 min max) pour ne jamais rester périmée
                    val timeoutMs = minOf(msUntilRain + 5 * 60 * 1000L, 65 * 60 * 1000L)
                        .coerceAtLeast(10 * 60 * 1000L)

                    if (canSendNotification) {
                        val phase = resolvePrecipitationAlertPhase(nextRainStep)
                        val (titleRes, _, atFormatRes) = phaseStrings(phase)
                        val timeStr = String.format("%02d:%02d", localTime.hour, localTime.minute)
                        val message = applicationContext.getString(atFormatRes, "$timeStr ($locationStr)")
                        val posted = notificationHelper.showRainNotification(
                            title = applicationContext.getString(titleRes),
                            message = message,
                            locationKey = locationKey,
                            location = location,
                            timeoutAfterMs = timeoutMs
                        )
                        if (posted) {
                            alertStateRepository.updateRainNotificationTimes(groupKeys, nowMs)
                        }
                    }

                    // Planifie une revérification juste quand la pluie entre dans la fenêtre 1h Météo-France
                    val followUpMs = if (msUntilRain > 55 * 60 * 1000L) {
                        msUntilRain - 50 * 60 * 1000L
                    } else {
                        msUntilRain.coerceAtMost(15 * 60 * 1000L)
                    }
                    considerFollowUp(followUpMs)
                    continue
                }
            }

            // Aucune pluie en cours ni prévue dans les 6h pour cette localisation : annule la notification si présente
            notificationHelper.cancelRainNotification(locationKey)
        }

        // Supprime toute notification de pluie devenue obsolète (ancienne localisation ou sans tag)
        notificationHelper.cancelStaleRainNotifications(activeNotifiedLocationKeys)

        // Ajustement dynamique de l'intervalle WorkManager + suivi ciblé :
        // Si de la pluie est détectée dans les 2h -> intervalle court de 15 min (minimum WorkManager)
        // Si aucune pluie proche -> retour à l'intervalle normal de 60 min
        if (isRainSoonInAnyLocation) {
            updateWorkInterval(applicationContext, 15)
        } else {
            updateWorkInterval(applicationContext, 60)
        }

        val nextFollowUp = minFollowUpDelayMs
        if (nextFollowUp != null) {
            scheduleRainFollowUp(applicationContext, nextFollowUp)
        } else {
            cancelFollowUpWork(applicationContext)
        }
    }

    companion object {
        const val WORK_NAME = "WeatherAlertWork"
        private const val WORK_NAME_RAIN_FOLLOWUP = "WeatherRainFollowUpWork"
        private const val WORK_NAME_RAIN_WAKEUP = "WeatherRainWakeUpWork"
        private const val KEY_IS_FOLLOW_UP = "is_follow_up"
        private const val KEY_IS_RAIN_WAKEUP = "is_rain_wakeup"
        private const val PREFS_NAME = "weather_worker_prefs"
        private const val KEY_INTERVAL_MINUTES = "interval_minutes"
        private const val KEY_LAST_VIGILANCE_CHECK_MS = "last_vigilance_check_ms"
        private const val KEY_RAIN_SLEEP_UNTIL_MS = "rain_sleep_until_ms"

        const val DISMISS_COOLDOWN_MS = 6 * 60 * 60 * 1000L
        private const val UPDATE_MIN_INTERVAL_MS = 60 * 1000L
        private const val ONGOING_RAIN_TIMEOUT_MS = 30 * 60 * 1000L
        private const val MIN_FOLLOW_UP_DELAY_MS = 5 * 60 * 1000L
        private const val VIGILANCE_MIN_INTERVAL_MS = 55 * 60 * 1000L

        @Volatile
        private var currentScheduledIntervalMinutes: Long = -1L

        fun getScheduledIntervalMinutes(context: Context): Long {
            if (currentScheduledIntervalMinutes != -1L) {
                return currentScheduledIntervalMinutes
            }
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            currentScheduledIntervalMinutes = prefs.getLong(KEY_INTERVAL_MINUTES, 60L)
            return currentScheduledIntervalMinutes
        }

        fun getRainSleepUntilMs(context: Context): Long {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getLong(KEY_RAIN_SLEEP_UNTIL_MS, 0L)
        }

        fun isRainSleeping(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
            val sleepUntil = getRainSleepUntilMs(context)
            if (sleepUntil <= 0L) return false
            if (sleepUntil <= nowMs) {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .remove(KEY_RAIN_SLEEP_UNTIL_MS)
                    .apply()
                return false
            }
            return true
        }

        suspend fun enterRainSleep(context: Context, sleepUntilMs: Long) {
            val app = context.applicationContext as? TheMeteo ?: return
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putLong(KEY_RAIN_SLEEP_UNTIL_MS, sleepUntilMs).apply()

            cancelFollowUpWork(context)

            val enableVigilance = app.container.userSettingsRepository.enableVigilanceNotifications.first()
            val enableRain = app.container.userSettingsRepository.enableRainNotifications.first()

            if (!enableVigilance) {
                try {
                    WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
                } catch (e: Throwable) {
                    Log.e("WeatherWorker", "Failed cancelling periodic work for rain sleep: ${e.message}")
                }
                currentScheduledIntervalMinutes = -1L
                if (enableRain) {
                    val delayMs = (sleepUntilMs - System.currentTimeMillis()).coerceAtLeast(60_000L)
                    scheduleRainWakeUp(context, delayMs, ExistingWorkPolicy.REPLACE)
                }
            } else {
                updateWorkInterval(context, 60L)
            }
        }

        private fun getLastVigilanceCheckTime(context: Context): Long {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getLong(KEY_LAST_VIGILANCE_CHECK_MS, 0L)
        }

        private fun setLastVigilanceCheckTime(context: Context, timestampMs: Long) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putLong(KEY_LAST_VIGILANCE_CHECK_MS, timestampMs).apply()
        }

        fun ensureWorkScheduled(
            context: Context,
            enableRain: Boolean = true,
            enableVigilance: Boolean = true
        ) {
            if (!enableRain && !enableVigilance) {
                cancelWork(context)
                return
            }

            if (!enableRain && enableVigilance) {
                cancelFollowUpWork(context)
                cancelWakeUpWork(context)
                if (getScheduledIntervalMinutes(context) < 60L) {
                    updateWorkInterval(context, 60L)
                } else {
                    enqueuePeriodicWork(context, 60L, ExistingPeriodicWorkPolicy.KEEP)
                }
                return
            }

            if (isRainSleeping(context)) {
                cancelFollowUpWork(context)
                if (!enableVigilance) {
                    try {
                        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
                    } catch (e: Throwable) {
                        Log.e("WeatherWorker", "Failed cancelling periodic work while rain sleeping: ${e.message}")
                    }
                    currentScheduledIntervalMinutes = -1L
                    val remainingMs = (getRainSleepUntilMs(context) - System.currentTimeMillis()).coerceAtLeast(60_000L)
                    scheduleRainWakeUp(context, remainingMs, ExistingWorkPolicy.KEEP)
                } else {
                    if (getScheduledIntervalMinutes(context) < 60L) {
                        updateWorkInterval(context, 60L)
                    } else {
                        enqueuePeriodicWork(context, 60L, ExistingPeriodicWorkPolicy.KEEP)
                    }
                }
                return
            }

            cancelWakeUpWork(context)
            val intervalMinutes = getScheduledIntervalMinutes(context)
            enqueuePeriodicWork(context, intervalMinutes, ExistingPeriodicWorkPolicy.KEEP)
        }

        fun cancelWork(context: Context) {
            try {
                val wm = WorkManager.getInstance(context)
                wm.cancelUniqueWork(WORK_NAME)
                wm.cancelUniqueWork(WORK_NAME_RAIN_FOLLOWUP)
                wm.cancelUniqueWork(WORK_NAME_RAIN_WAKEUP)
                currentScheduledIntervalMinutes = -1L
                NotificationHelper(context).cancelAllRainNotifications()
            } catch (e: Throwable) {
                Log.e("WeatherWorker", "Failed cancelling WorkManager task: ${e.message}")
            }
        }

        fun updateWorkInterval(context: Context, intervalMinutes: Long) {
            val previousInterval = getScheduledIntervalMinutes(context)
            if (previousInterval == intervalMinutes) return
            currentScheduledIntervalMinutes = intervalMinutes

            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putLong(KEY_INTERVAL_MINUTES, intervalMinutes).apply()

            enqueuePeriodicWork(context, intervalMinutes, ExistingPeriodicWorkPolicy.UPDATE)
            Log.d("WeatherWorker", "Intervalle dynamique WorkManager changé à $intervalMinutes minutes")
        }

        private fun scheduleRainWakeUp(
            context: Context,
            delayMs: Long,
            policy: ExistingWorkPolicy
        ) {
            try {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val wakeUpRequest = OneTimeWorkRequestBuilder<WeatherNotificationWorker>()
                    .setInitialDelay(delayMs.coerceAtLeast(60_000L), TimeUnit.MILLISECONDS)
                    .setConstraints(constraints)
                    .setInputData(workDataOf(KEY_IS_RAIN_WAKEUP to true))
                    .build()

                WorkManager.getInstance(context).enqueueUniqueWork(
                    WORK_NAME_RAIN_WAKEUP,
                    policy,
                    wakeUpRequest
                )
                Log.d("WeatherWorker", "Réveil pluie planifié dans ${delayMs / 60_000} min")
            } catch (e: Throwable) {
                Log.e("WeatherWorker", "Failed scheduling rain wakeup work: ${e.message}")
            }
        }

        private fun cancelWakeUpWork(context: Context) {
            try {
                WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME_RAIN_WAKEUP)
            } catch (e: Throwable) {
                Log.e("WeatherWorker", "Failed cancelling wakeup work: ${e.message}")
            }
        }

        private fun scheduleRainFollowUp(context: Context, delayMs: Long) {
            try {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val followUpRequest = OneTimeWorkRequestBuilder<WeatherNotificationWorker>()
                    .setInitialDelay(delayMs.coerceAtLeast(MIN_FOLLOW_UP_DELAY_MS), TimeUnit.MILLISECONDS)
                    .setConstraints(constraints)
                    .setInputData(workDataOf(KEY_IS_FOLLOW_UP to true))
                    .build()

                WorkManager.getInstance(context).enqueueUniqueWork(
                    WORK_NAME_RAIN_FOLLOWUP,
                    ExistingWorkPolicy.REPLACE,
                    followUpRequest
                )
                Log.d("WeatherWorker", "Suivi pluie planifié dans ${delayMs / 60_000} min")
            } catch (e: Throwable) {
                Log.e("WeatherWorker", "Failed scheduling rain follow-up work: ${e.message}")
            }
        }

        private fun cancelFollowUpWork(context: Context) {
            try {
                WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME_RAIN_FOLLOWUP)
            } catch (e: Throwable) {
                Log.e("WeatherWorker", "Failed cancelling follow-up work: ${e.message}")
            }
        }

        private fun enqueuePeriodicWork(
            context: Context,
            intervalMinutes: Long,
            policy: ExistingPeriodicWorkPolicy
        ) {
            try {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val weatherWorkRequest = if (intervalMinutes <= 15L) {
                    PeriodicWorkRequestBuilder<WeatherNotificationWorker>(
                        15L, TimeUnit.MINUTES,
                        5L, TimeUnit.MINUTES
                    )
                } else {
                    PeriodicWorkRequestBuilder<WeatherNotificationWorker>(
                        intervalMinutes, TimeUnit.MINUTES,
                        15L, TimeUnit.MINUTES
                    )
                }
                    .setConstraints(constraints)
                    .build()

                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    policy,
                    weatherWorkRequest
                )
            } catch (e: Throwable) {
                Log.e("WeatherWorker", "WorkManager unavailable or initialization error: ${e.message}")
            }
        }
    }

    fun getVigilanceLevelName(level: Int, lower: Boolean = false): String {
        return if (lower)
            when (level) {
                2 -> applicationContext.getString(R.string.weather_alert)
                3 -> applicationContext.getString(R.string.weather_warning)
                4 -> applicationContext.getString(R.string.severe_weather_warning)
                else -> ""
            }.lowercase()
        else
            when (level) {
                2 -> applicationContext.getString(R.string.weather_alert)
                3 -> applicationContext.getString(R.string.weather_warning)
                4 -> applicationContext.getString(R.string.severe_weather_warning)
                else -> ""
            }
    }

    fun mapPhenomenonIdToName(id: String): Int {
        return when (id) {
            "1" -> R.string.violent_wind
            "2" -> R.string.rain_flood
            "3" -> R.string.thunderstorms_phenomenon
            "4" -> R.string.floods
            "5" -> R.string.snow_ice
            "6" -> R.string.heatwave
            "7" -> R.string.extreme_cold
            "8" -> R.string.flooding
            "9" -> R.string.waves_submersion
            else -> R.string.unknown_phenomenon
        }
    }
}
