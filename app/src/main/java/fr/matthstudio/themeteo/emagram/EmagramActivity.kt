/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.emagram

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.ui.TheMeteoBlurHost
import fr.matthstudio.themeteo.ui.TheMeteoDialog
import fr.matthstudio.themeteo.ui.theme.TheMeteoTheme
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class EmagramActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val lat = intent.getDoubleExtra(EXTRA_LAT, 45.9237)
        val lon = intent.getDoubleExtra(EXTRA_LON, 6.8694)
        val locationName = intent.getStringExtra(EXTRA_LOCATION_NAME) ?: ""
        val currentWmo = if (intent.hasExtra(EXTRA_CURRENT_WMO)) intent.getIntExtra(EXTRA_CURRENT_WMO, 0) else null
        val isNight = intent.getBooleanExtra(EXTRA_IS_NIGHT, false)

        val app = application as TheMeteo
        val viewModel: EmagramViewModel by viewModels {
            EmagramViewModel.Factory(
                emagramRepository = app.container.emagramRepository,
                userSettingsRepository = app.container.userSettingsRepository,
                latitude = lat,
                longitude = lon
            )
        }

        enableEdgeToEdge()
        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            TheMeteoTheme(
                themeMode = themeMode,
                currentWmoCode = currentWmo,
                isNight = isNight
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        TheMeteoBlurHost {
                            EmagramScreen(
                                viewModel = viewModel,
                                locationName = locationName,
                                onBack = { finish() }
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_LAT = "LAT"
        const val EXTRA_LON = "LON"
        const val EXTRA_LOCATION_NAME = "LOCATION_NAME"
        const val EXTRA_CURRENT_WMO = "CURRENT_WMO"
        const val EXTRA_IS_NIGHT = "IS_NIGHT"
    }
}

@Composable
private fun EmagramScreen(
    viewModel: EmagramViewModel,
    locationName: String,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val stepIndex by viewModel.selectedStepIndex.collectAsState()
    val windUnit by viewModel.windUnit.collectAsState()
    val tempUnit by viewModel.temperatureUnit.collectAsState()
    val defaultExpert by viewModel.defaultExpertMode.collectAsState()

    var isExpertMode by remember { mutableStateOf(defaultExpert) }
    var initializedMode by remember { mutableStateOf(false) }
    LaunchedEffect(defaultExpert) {
        if (!initializedMode) {
            isExpertMode = defaultExpert
            initializedMode = true
        }
    }

    var isLowZoom by remember { mutableStateOf(false) }
    var showCloudStrip by remember { mutableStateOf(true) }
    var showParcel by remember { mutableStateOf(true) }
    var showMixingLines by remember { mutableStateOf(true) }
    var showHodo by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }

    var cursorAltM by remember { mutableFloatStateOf(Float.NaN) }
    var tempOffsetC by remember { mutableFloatStateOf(0f) }

    when (val state = uiState) {
        is EmagramUiState.Loading -> {
            Column(modifier = Modifier.fillMaxSize()) {
                EmagramTopBar(
                    title = locationName.ifBlank { stringResource(R.string.emagram_title) },
                    subtitle = null,
                    isExpertMode = isExpertMode,
                    onToggleMode = { isExpertMode = it },
                    onBack = onBack,
                    onHelpClick = { showHelpDialog = true }
                )
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.emagram_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        is EmagramUiState.Unavailable -> {
            Column(modifier = Modifier.fillMaxSize()) {
                EmagramTopBar(
                    title = locationName.ifBlank { stringResource(R.string.emagram_title) },
                    subtitle = null,
                    isExpertMode = isExpertMode,
                    onToggleMode = { isExpertMode = it },
                    onBack = onBack,
                    onHelpClick = { showHelpDialog = true }
                )
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(R.string.emagram_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { viewModel.load(forceRefresh = true) }) {
                            Text(stringResource(R.string.emagram_retry))
                        }
                    }
                }
            }
        }

        is EmagramUiState.Ready -> {
            val sounding = state.sounding
            val clampedIdx = stepIndex.coerceIn(0, sounding.steps.lastIndex)
            val activeStep = sounding.steps[clampedIdx]

            // Lecture automatique de la timeline H00..H+51
            LaunchedEffect(isPlaying, sounding.steps.size) {
                while (isPlaying) {
                    delay(450L)
                    val next = (viewModel.selectedStepIndex.value + 1) % sounding.steps.size
                    viewModel.selectStep(next)
                }
            }

            val minAlt = activeStep.levels.minOfOrNull { it.altM } ?: 0f
            val maxAlt = activeStep.levels.maxOfOrNull { it.altM } ?: 12000f
            val resolvedCursorAlt = remember(cursorAltM, minAlt, maxAlt) {
                if (cursorAltM.isNaN()) {
                    (minAlt + 800f).coerceIn(minAlt, maxAlt)
                } else {
                    cursorAltM.coerceIn(minAlt, maxAlt)
                }
            }

            val metrics = remember(activeStep, sounding.modelOrogM) {
                EmagramPhysics.computeStepMetrics(activeStep, sounding.modelOrogM)
            }
            val effectiveOffset = if (isExpertMode) tempOffsetC else 0f
            val simulation = remember(activeStep, resolvedCursorAlt, effectiveOffset) {
                EmagramPhysics.simulateParcelFromCursor(activeStep, resolvedCursorAlt, effectiveOffset)
            }

            val subtitle = remember(sounding.selectedAltM, sounding.modelOrogM) {
                val orog = sounding.modelOrogM?.roundToInt()
                val sel = sounding.selectedAltM?.roundToInt()
                when {
                    sel != null && orog != null -> "Pos. $sel m · Maille $orog m"
                    orog != null -> "Maille $orog m AMSL"
                    else -> null
                }
            }

            val gridFmtStr = stringResource(R.string.emagram_grid_label)
            val posFmtStr = stringResource(R.string.emagram_pos_label)
            val cloudHeader = stringResource(R.string.emagram_clouds_header)
            val windSymbol = UnitConverter.getWindSymbol(windUnit)
            val windHeader = stringResource(R.string.emagram_wind_header, windSymbol)
            val hodoHeader = stringResource(R.string.emagram_hodo_header, windSymbol)
            val lclLabel = stringResource(R.string.emagram_lcl)
            val tempSym = UnitConverter.getSymbolWithDegree(tempUnit)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 12.dp)
            ) {
                EmagramTopBar(
                    title = locationName.ifBlank { stringResource(R.string.emagram_title) },
                    subtitle = subtitle,
                    isExpertMode = isExpertMode,
                    onToggleMode = { isExpertMode = it },
                    onBack = onBack,
                    onHelpClick = { showHelpDialog = true }
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Carte graphique native TheMeteo (mêmes coins/bordure/élévation que BentoCard)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(26.dp),
                        tonalElevation = 8.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        ) {
                            // Légende compacte + badge de garde-fou si ΔT actif
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isExpertMode) {
                                        EmagramLegendDot("T", Color(0xFFEF5350))
                                        EmagramLegendDot("Td", Color(0xFF26C6DA))
                                        if (showMixingLines) EmagramLegendDot("w", Color(0xFFD946EF))
                                        EmagramLegendDot("θ", MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        EmagramLegendDot("T", Color(0xFFFFB74D))
                                        EmagramLegendDot("Td", Color(0xFF26C6DA))
                                        EmagramLegendDot("0°C", MaterialTheme.colorScheme.primary)
                                    }
                                }

                                val hasOffset = isExpertMode && abs(tempOffsetC) >= 0.05f
                                if (hasOffset) {
                                    val sign = if (tempOffsetC > 0f) "+" else ""
                                    val badgeTxt = stringResource(R.string.emagram_offset_active_badge, "$sign${String.format("%.1f", tempOffsetC)}°C")
                                    Surface(
                                        color = Color(0xFFFFB300).copy(alpha = 0.20f),
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, Color(0xFFFFB300).copy(alpha = 0.7f))
                                    ) {
                                        Text(
                                            text = badgeTxt,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (MaterialTheme.colorScheme.background.luminance() >= 0.5f) Color(0xFFB45309) else Color(0xFFFFD54F),
                                            fontSize = 9.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                } else {
                                    val elLabel = if (isExpertMode) {
                                        simulation.elAltM?.let { "EL ${it.roundToInt()} m" } ?: stringResource(R.string.emagram_mode_expert)
                                    } else {
                                        stringResource(R.string.emagram_mode_simple)
                                    }
                                    Text(
                                        text = elLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 9.5.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            EmagramInteractiveCanvas(
                                step = activeStep,
                                metrics = metrics,
                                simulation = simulation,
                                modelOrogM = sounding.modelOrogM,
                                selectedAltM = sounding.selectedAltM,
                                isExpertMode = isExpertMode,
                                isLowZoom = isLowZoom,
                                showCloudStrip = showCloudStrip,
                                showParcel = showParcel,
                                showMixingLines = showMixingLines,
                                showHodo = showHodo,
                                windUnit = windUnit,
                                tempUnit = tempUnit,
                                gridLabelFormat = { String.format(gridFmtStr, it) },
                                posLabelFormat = { String.format(posFmtStr, it) },
                                cloudHeader = cloudHeader,
                                windHeader = windHeader,
                                hodoHeader = hodoHeader,
                                lclLabel = lclLabel,
                                onCursorAltChange = { newAlt -> cursorAltM = newAlt },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }

                    // Évolution n°2 : Contrôle d'offset ΔT (-5°C .. +5°C) avec garde-fou et reset 0°C (Expert+)
                    if (isExpertMode) {
                        TemperatureOffsetBar(
                            offsetC = tempOffsetC,
                            onStep = { delta ->
                                tempOffsetC = (tempOffsetC + delta).coerceIn(-5f, 5f)
                            },
                            onReset = { tempOffsetC = 0f }
                        )
                    }

                    // Barre unique de synthèse unifiée (4 colonnes)
                    val tconFormatted = metrics.tconC?.let {
                        "${UnitConverter.convertTemperature(it, tempUnit).roundToInt()}$tempSym"
                    } ?: "--"
                    val isSimulated = isExpertMode && abs(tempOffsetC) >= 0.05f
                    val liveLcl = if (isSimulated) simulation.lclAltM?.roundToInt() else metrics.lclM
                    val liveCape = if (isSimulated) simulation.capeJkg else metrics.capeJkg
                    val liveCin = if (isSimulated) simulation.cinJkg else metrics.cinJkg
                    val simTint = Color(0xFFF59E0B)

                    val barItems = if (isExpertMode) {
                        listOf(
                            EmagramBarMetric(
                                label = stringResource(R.string.emagram_tcon),
                                value = tconFormatted,
                                accent = MaterialTheme.colorScheme.secondary,
                                sub = "Iso 0° ${metrics.iso0M?.let { "$it m" } ?: "--"}"
                            ),
                            EmagramBarMetric(
                                label = stringResource(R.string.emagram_ccl),
                                value = metrics.cclM?.let { "$it m" } ?: "--",
                                accent = MaterialTheme.colorScheme.tertiary,
                                sub = "LCL ${liveLcl?.let { "$it m" } ?: "--"}",
                                subAccent = if (isSimulated) simTint else null
                            ),
                            EmagramBarMetric(
                                label = stringResource(R.string.emagram_cape),
                                value = "$liveCape J/kg",
                                accent = if (isSimulated) simTint else Color(0xFFFFB300),
                                sub = stringResource(R.string.emagram_cin_sub, liveCin),
                                subAccent = if (isSimulated) simTint else null
                            ),
                            EmagramBarMetric(
                                label = stringResource(R.string.emagram_shear),
                                value = metrics.shear06Ms?.let { UnitConverter.formatWind(it, windUnit, roundToInt = windUnit != WindUnit.MS) } ?: "--",
                                accent = MaterialTheme.colorScheme.error,
                                sub = stringResource(R.string.emagram_shear_range)
                            )
                        )
                    } else {
                        listOf(
                            EmagramBarMetric(
                                label = stringResource(R.string.emagram_iso0),
                                value = metrics.iso0M?.let { "$it m" } ?: "--",
                                accent = MaterialTheme.colorScheme.primary
                            ),
                            EmagramBarMetric(
                                label = stringResource(R.string.emagram_lcl),
                                value = metrics.lclM?.let { "$it m" } ?: "--",
                                accent = MaterialTheme.colorScheme.tertiary
                            ),
                            EmagramBarMetric(
                                label = stringResource(R.string.emagram_tcon),
                                value = tconFormatted,
                                accent = MaterialTheme.colorScheme.secondary
                            ),
                            EmagramBarMetric(
                                label = stringResource(R.string.emagram_clouds),
                                value = metrics.maxCloudPct?.let { "$it%" } ?: "--",
                                accent = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    }
                    EmagramMetricsBar(barItems)

                    // Chips Material 3 natifs (scroll horizontal pour les petits écrans)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = isLowZoom,
                            onClick = { isLowZoom = !isLowZoom },
                            label = { Text(stringResource(R.string.emagram_zoom_low), maxLines = 1, fontSize = 11.5.sp) }
                        )
                        if (isExpertMode) {
                            FilterChip(
                                selected = showParcel,
                                onClick = { showParcel = !showParcel },
                                label = { Text(stringResource(R.string.emagram_parcel_chip), maxLines = 1, fontSize = 11.5.sp) }
                            )
                            FilterChip(
                                selected = showMixingLines,
                                onClick = { showMixingLines = !showMixingLines },
                                label = { Text(stringResource(R.string.emagram_mixing_chip), maxLines = 1, fontSize = 11.5.sp) }
                            )
                            FilterChip(
                                selected = showHodo,
                                onClick = { showHodo = !showHodo },
                                label = { Text(stringResource(R.string.emagram_hodo_chip), maxLines = 1, fontSize = 11.5.sp) }
                            )
                        }
                        FilterChip(
                            selected = showCloudStrip,
                            onClick = { showCloudStrip = !showCloudStrip },
                            label = { Text(stringResource(R.string.emagram_clouds_chip), maxLines = 1, fontSize = 11.5.sp) }
                        )
                    }

                    // Timeline native H00..H+51
                    EmagramTimelineCard(
                        steps = sounding.steps,
                        selectedIndex = clampedIdx,
                        isPlaying = isPlaying,
                        onTogglePlay = { isPlaying = !isPlaying },
                        onPrev = {
                            isPlaying = false
                            viewModel.selectStep((clampedIdx - 1).coerceAtLeast(0))
                        },
                        onNext = {
                            isPlaying = false
                            viewModel.selectStep((clampedIdx + 1).coerceAtMost(sounding.steps.lastIndex))
                        },
                        onSelectIndex = { idx ->
                            isPlaying = false
                            viewModel.selectStep(idx)
                        }
                    )
                }
            }
        }
    }

    if (showHelpDialog) {
        EmagramHelpDialog(onDismiss = { showHelpDialog = false })
    }
}

@Composable
private fun EmagramTopBar(
    title: String,
    subtitle: String?,
    isExpertMode: Boolean,
    onToggleMode: (Boolean) -> Unit,
    onBack: () -> Unit,
    onHelpClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf(false to R.string.emagram_mode_simple, true to R.string.emagram_mode_expert).forEach { (exp, resId) ->
                    val selected = isExpertMode == exp
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { onToggleMode(exp) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = stringResource(resId),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.5.sp,
                            maxLines = 1
                        )
                    }
                }
            }
            IconButton(onClick = onHelpClick) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.info_icon_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TemperatureOffsetBar(
    offsetC: Float,
    onStep: (Float) -> Unit,
    onReset: () -> Unit
) {
    val active = abs(offsetC) >= 0.05f
    val sign = if (offsetC > 0f) "+" else ""
    val valueText = if (active) "$sign${String.format("%.1f", offsetC)}°C" else "0.0°C"
    val borderColor = if (active) Color(0xFFF59E0B).copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    val bgColor = if (active) Color(0xFFF59E0B).copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = bgColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Thermostat,
                    contentDescription = null,
                    tint = if (active) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.emagram_offset_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(enabled = offsetC > -5f) { onStep(-0.5f) },
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = CircleShape
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (active) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.width(50.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Surface(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(enabled = offsetC < 5f) { onStep(0.5f) },
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = CircleShape
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
                if (active) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onReset() },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color(0xFFF59E0B))
                            Text(
                                text = stringResource(R.string.emagram_offset_reset),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF59E0B),
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class EmagramBarMetric(
    val label: String,
    val value: String,
    val accent: Color,
    val sub: String? = null,
    val subAccent: Color? = null
)

@Composable
private fun EmagramMetricsBar(items: List<EmagramBarMetric>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { idx, item ->
                if (idx > 0) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(if (item.sub != null) 34.dp else 26.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.value,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = item.accent,
                        fontSize = 11.8.sp,
                        maxLines = 1
                    )
                    if (item.sub != null) {
                        Text(
                            text = item.sub,
                            style = MaterialTheme.typography.labelSmall,
                            color = item.subAccent ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            fontSize = 8.2.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmagramTimelineCard(
    steps: List<EmagramStep>,
    selectedIndex: Int,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSelectIndex: (Int) -> Unit
) {
    val active = steps[selectedIndex]
    val dayFmt = remember { DateTimeFormatter.ofPattern("EEE HH'h'mm", Locale.getDefault()) }
    val shortDayFmt = remember { DateTimeFormatter.ofPattern("EEE HH'h'", Locale.getDefault()) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    FilledIconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onPrev, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = null, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(19.dp))
                    }
                }
                Text(
                    text = active.localTime.format(dayFmt).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "H+${active.hourOffsetFrom00z}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (steps.size > 1) {
                Slider(
                    value = selectedIndex.toFloat(),
                    onValueChange = { onSelectIndex(it.roundToInt()) },
                    valueRange = 0f..steps.lastIndex.toFloat(),
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(steps.first().localTime.format(shortDayFmt), style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(steps[steps.size / 2].localTime.format(shortDayFmt), style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(steps.last().localTime.format(shortDayFmt), style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun EmagramLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 9.5.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun EmagramHelpDialog(onDismiss: () -> Unit) {
    TheMeteoDialog(
        onDismissRequest = onDismiss,
        fillMaxHeightFraction = 0.85f,
        title = {
            Text(
                text = stringResource(R.string.emagram_help_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        subtitle = {
            Text(
                text = stringResource(R.string.emagram_help_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.emagram_close))
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HelpItem(Icons.Rounded.Whatshot, Color(0xFFD97706), stringResource(R.string.emagram_help_mixing_title), stringResource(R.string.emagram_help_mixing_body))
            HelpItem(Icons.Rounded.Timeline, Color(0xFFA21CAF), stringResource(R.string.emagram_help_cursor_title), stringResource(R.string.emagram_help_cursor_body))
            HelpItem(Icons.Rounded.Terrain, Color(0xFF16A34A), stringResource(R.string.emagram_help_amsl_title), stringResource(R.string.emagram_help_amsl_body))
            HelpItem(Icons.Rounded.Thermostat, MaterialTheme.colorScheme.primary, stringResource(R.string.emagram_help_iso_title), stringResource(R.string.emagram_help_iso_body))
            HelpItem(Icons.Rounded.Cloud, Color(0xFF0891B2), stringResource(R.string.emagram_help_clouds_title), stringResource(R.string.emagram_help_clouds_body))
            Text(
                text = stringResource(R.string.emagram_help_tip),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HelpItem(icon: ImageVector, accent: Color, title: String, body: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp)
        }
    }
}
