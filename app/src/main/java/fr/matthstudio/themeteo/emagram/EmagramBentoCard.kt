/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.emagram

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.forecastMainActivity.BentoCard
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Carte Bento Style 1 (Iso 0°C, LCL, Tcon) intégrée nativement dans TheMeteo.
 * Nébulosité affichée strictement en % (aucun octa).
 */
@Composable
fun EmagramBentoCard(
    sounding: EmagramSounding?,
    isLoading: Boolean,
    temperatureUnit: TemperatureUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeStep = remember(sounding) {
        if (sounding == null || sounding.steps.isEmpty()) return@remember null
        val now = LocalDateTime.now()
        sounding.steps.minByOrNull { abs(java.time.Duration.between(it.localTime, now).toMinutes()) }
    }
    val metrics = remember(activeStep, sounding?.modelOrogM) {
        activeStep?.let { EmagramPhysics.computeStepMetrics(it, sounding?.modelOrogM) }
    }
    val timeLabel = remember(activeStep) {
        activeStep?.localTime?.format(DateTimeFormatter.ofPattern("HH'h'mm", Locale.getDefault()))
    }

    BentoCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .height(214.dp),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // En-tête natif
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Landscape,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.emagram_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (timeLabel != null) {
                        Text(
                            text = "• $timeLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            when {
                activeStep != null && metrics != null -> {
                    val tempSym = UnitConverter.getSymbolWithDegree(temperatureUnit)
                    val iso0Val = metrics.iso0M?.let { "$it m" } ?: "--"
                    val lclVal = metrics.lclM?.let { "$it m" } ?: "--"
                    val cloudSub = metrics.maxCloudPct?.let { stringResource(R.string.emagram_clouds_max_sub, it) }
                    val tconVal = metrics.tconC?.let {
                        "${UnitConverter.convertTemperature(it, temperatureUnit).roundToInt()}$tempSym"
                    } ?: "--"
                    val cclSub = metrics.cclM?.let { "${stringResource(R.string.emagram_ccl)} $it m" }

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        EmagramBentoMiniCanvas(
                            step = activeStep,
                            metrics = metrics,
                            modelOrogM = sounding?.modelOrogM,
                            selectedAltM = sounding?.selectedAltM,
                            modifier = Modifier
                                .weight(1.32f)
                                .fillMaxHeight()
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            EmagramBentoTile(
                                label = stringResource(R.string.emagram_iso0),
                                value = iso0Val,
                                sub = null,
                                accent = MaterialTheme.colorScheme.primary
                            )
                            EmagramBentoTile(
                                label = stringResource(R.string.emagram_lcl),
                                value = lclVal,
                                sub = cloudSub,
                                accent = MaterialTheme.colorScheme.tertiary
                            )
                            EmagramBentoTile(
                                label = stringResource(R.string.emagram_tcon),
                                value = tconVal,
                                sub = cclSub,
                                accent = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
                isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = stringResource(R.string.emagram_loading),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                else -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.emagram_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmagramBentoTile(
    label: String,
    value: String,
    sub: String?,
    accent: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.50f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 9.sp,
            lineHeight = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                fontSize = 12.5.sp,
                maxLines = 1
            )
            if (sub != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    fontSize = 8.2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
