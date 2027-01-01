/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.emagram

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import fr.matthstudio.themeteo.UserSettings
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.ThemeMode
import fr.matthstudio.themeteo.data.UserSettingsRepository
import fr.matthstudio.themeteo.data.WindUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.abs

sealed class EmagramUiState {
    data object Loading : EmagramUiState()
    data class Ready(val sounding: EmagramSounding) : EmagramUiState()
    data object Unavailable : EmagramUiState()
}

class EmagramViewModel(
    private val emagramRepository: EmagramRepository,
    userSettingsRepository: UserSettingsRepository,
    private val latitude: Double,
    private val longitude: Double
) : ViewModel() {

    private val _uiState = MutableStateFlow<EmagramUiState>(
        emagramRepository.getCachedSounding(latitude, longitude)?.let { EmagramUiState.Ready(it) }
            ?: EmagramUiState.Loading
    )
    val uiState: StateFlow<EmagramUiState> = _uiState.asStateFlow()

    val themeMode: StateFlow<ThemeMode> = userSettingsRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.FIXED)

    val windUnit: StateFlow<WindUnit> = userSettingsRepository.windUnit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WindUnit.KPH)

    val temperatureUnit: StateFlow<TemperatureUnit> = userSettingsRepository.temperatureUnit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TemperatureUnit.CELSIUS)

    val defaultExpertMode: StateFlow<Boolean> = userSettingsRepository.expertMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _selectedStepIndex = MutableStateFlow(0)
    val selectedStepIndex: StateFlow<Int> = _selectedStepIndex.asStateFlow()

    init {
        load(forceRefresh = false)
    }

    fun load(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            if (_uiState.value !is EmagramUiState.Ready || forceRefresh) {
                _uiState.value = EmagramUiState.Loading
            }
            val sounding = emagramRepository.loadSounding(latitude, longitude, forceRefresh)
            if (sounding != null && sounding.steps.isNotEmpty()) {
                val now = LocalDateTime.now()
                val closestIdx = sounding.steps.indices.minByOrNull { idx ->
                    abs(Duration.between(sounding.steps[idx].localTime, now).toMinutes())
                } ?: 0
                if (_selectedStepIndex.value == 0 || _selectedStepIndex.value >= sounding.steps.size) {
                    _selectedStepIndex.value = closestIdx
                }
                _uiState.value = EmagramUiState.Ready(sounding)
            } else {
                _uiState.value = EmagramUiState.Unavailable
            }
        }
    }

    fun selectStep(index: Int) {
        val state = _uiState.value as? EmagramUiState.Ready ?: return
        _selectedStepIndex.value = index.coerceIn(0, state.sounding.steps.lastIndex)
    }

    class Factory(
        private val emagramRepository: EmagramRepository,
        private val userSettingsRepository: UserSettingsRepository,
        private val latitude: Double,
        private val longitude: Double
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EmagramViewModel(emagramRepository, userSettingsRepository, latitude, longitude) as T
        }
    }
}
