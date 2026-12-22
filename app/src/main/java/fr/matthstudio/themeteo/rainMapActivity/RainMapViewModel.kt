/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.rainMapActivity

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.UserSettings
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RainMapViewModel(private val applicationContext: Application) : ViewModel() {

    val userSettings: StateFlow<UserSettings?> = AppStateManager.userSettings

    val currentWmo: StateFlow<Int?> = AppStateManager.currentWmoCode

    private val _uiState = MutableStateFlow<RainMapUiState>(RainMapUiState.Loading)
    val uiState: StateFlow<RainMapUiState> = _uiState.asStateFlow()

    private val radarRepository: RadarRepository =
        (applicationContext as TheMeteo).container.radarRepository

    private var fetchJob: Job? = null

    init {
        fetchAvailableTimestamps()
    }

    companion object {
        private const val TAG = "RainMapViewModel"
        private const val TARGET_IMAGE_COUNT = 16
        private const val CANDIDATE_IMAGE_COUNT = 18

        fun Factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RainMapViewModel(application) as T
                }
            }
    }

    fun refresh() {
        fetchAvailableTimestamps()
    }

    private fun fetchAvailableTimestamps() {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            try {
                val previousFrames = (_uiState.value as? RainMapUiState.Success)?.frames
                var previousRecycled = false
                _uiState.value = RainMapUiState.Loading

                radarRepository.streamRadarFramesSequential(
                    targetImageCount = TARGET_IMAGE_COUNT,
                    candidateImageCount = CANDIDATE_IMAGE_COUNT
                ).collect { progress ->
                    if (progress.frames.isNotEmpty()) {
                        // Recycle only the previous refresh batch once, never frames reused in this stream
                        if (!previousRecycled) {
                            previousFrames?.forEach { it.bitmap?.takeIf { bmp -> !bmp.isRecycled }?.recycle() }
                            previousRecycled = true
                        }
                        _uiState.value = RainMapUiState.Success(
                            frames = progress.frames,
                            bounds = progress.bounds,
                            isComplete = progress.isComplete,
                            targetFrameCount = TARGET_IMAGE_COUNT
                        )
                    } else if (progress.isComplete) {
                        if (!previousRecycled) {
                            previousFrames?.forEach { it.bitmap?.takeIf { bmp -> !bmp.isRecycled }?.recycle() }
                            previousRecycled = true
                        }
                        _uiState.value = RainMapUiState.Error("No data available")
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(TAG, "Failed to load radar timestamps", e)
                (applicationContext as TheMeteo).container.telemetryManager.logException(e)
                if (_uiState.value !is RainMapUiState.Success) {
                    _uiState.value = RainMapUiState.Error(e.message ?: "Unknown error")
                }
            }
        }
    }

    override fun onCleared() {
        recycleBitmaps()
    }

    private fun recycleBitmaps() {
        val currentState = _uiState.value
        if (currentState is RainMapUiState.Success) {
            currentState.frames.forEach { frame ->
                frame.bitmap?.takeIf { !it.isRecycled }?.recycle()
            }
        }
    }

    /**
     * Génère une liste de noms de fichiers radar basés sur l'heure actuelle.
     * Le dernier fichier est calculé selon la formule : roundToMod15(T - 15mn).
     *
     * @param currentTime L'heure de référence (par défaut l'heure actuelle).
     * @param count Le nombre de fichiers à générer (par défaut 8 images).
     * @return Une liste d'objets RadarFile.
     */
    fun getRadarFiles(
        currentTime: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC),
        count: Int = 8
    ): List<RadarFile> = radarRepository.getRadarFiles(currentTime, count)
}

data class RadarBounds(
    val north: Double = 51.50,
    val south: Double = 41.30,
    val west: Double = -5.50,
    val east: Double = 9.80
)

sealed class RainMapUiState {
    object Loading : RainMapUiState()
    data class Success(
        val frames: List<TimeFrame>,
        val bounds: RadarBounds = RadarBounds(),
        val isComplete: Boolean = true,
        val targetFrameCount: Int = 16
    ) : RainMapUiState()
    data class Error(val message: String) : RainMapUiState()
}
