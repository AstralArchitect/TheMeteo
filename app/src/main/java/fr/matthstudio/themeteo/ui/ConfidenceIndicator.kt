/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.utilClasses.ConfidenceDriver
import fr.matthstudio.themeteo.utilClasses.ConfidenceVariableStatus
import fr.matthstudio.themeteo.utilClasses.MediumTermConfidenceAssessment

fun confidenceScoreColor(score: Int, isDark: Boolean): Color = when (score.coerceIn(1, 5)) {
    5 -> if (isDark) Color(0xFF66BB6A) else Color(0xFF2E7D32)
    4 -> if (isDark) Color(0xFF9CCC65) else Color(0xFF558B2F)
    3 -> if (isDark) Color(0xFFFFCA28) else Color(0xFFE65100)
    2 -> if (isDark) Color(0xFFFF8A65) else Color(0xFFD84315)
    else -> if (isDark) Color(0xFFEF5350) else Color(0xFFC62828)
}

fun confidenceStatusColor(status: ConfidenceVariableStatus, isDark: Boolean): Color = when (status) {
    ConfidenceVariableStatus.RELIABLE -> confidenceScoreColor(5, isDark)
    ConfidenceVariableStatus.MODERATE -> confidenceScoreColor(3, isDark)
    ConfidenceVariableStatus.UNCERTAIN -> confidenceScoreColor(1, isDark)
}

@Composable
private fun confidenceLevelLabel(score: Int): String = when (score.coerceIn(1, 5)) {
    5 -> stringResource(R.string.confidence_level_5)
    4 -> stringResource(R.string.confidence_level_4)
    3 -> stringResource(R.string.confidence_level_3)
    2 -> stringResource(R.string.confidence_level_2)
    else -> stringResource(R.string.confidence_level_1)
}

@Composable
private fun confidenceDriverLabel(driver: ConfidenceDriver): String = when (driver) {
    ConfidenceDriver.TEMPERATURE -> stringResource(R.string.confidence_var_temperature)
    ConfidenceDriver.WIND -> stringResource(R.string.confidence_var_wind)
    ConfidenceDriver.PRESSURE -> stringResource(R.string.confidence_var_pressure)
    ConfidenceDriver.CLOUD_COVER -> stringResource(R.string.confidence_var_clouds)
}

@Composable
private fun confidenceStatusLabel(status: ConfidenceVariableStatus): String = when (status) {
    ConfidenceVariableStatus.RELIABLE -> stringResource(R.string.confidence_status_reliable)
    ConfidenceVariableStatus.MODERATE -> stringResource(R.string.confidence_status_moderate)
    ConfidenceVariableStatus.UNCERTAIN -> stringResource(R.string.confidence_status_uncertain)
}

@Composable
fun ConfidenceFractionBadge(
    score: Int,
    modifier: Modifier = Modifier,
    showLabel: Boolean = false
) {
    val safeScore = score.coerceIn(1, 5)
    val isDark = isSystemInDarkTheme()
    val tint = confidenceScoreColor(safeScore, isDark)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = tint.copy(alpha = 0.14f)
    ) {
        Text(
            text = if (showLabel) {
                stringResource(R.string.confidence_labeled_fraction, safeScore)
            } else {
                stringResource(R.string.confidence_fraction, safeScore)
            },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = tint,
            maxLines = 1,
            modifier = Modifier.padding(
                horizontal = if (showLabel) 8.dp else 5.dp,
                vertical = if (showLabel) 2.dp else 1.dp
            )
        )
    }
}

@Composable
fun DayGraphsConfidenceBanner(
    assessment: MediumTermConfidenceAssessment,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val tint = confidenceScoreColor(assessment.score, isDark)

    val driverNames = assessment.mainDrivers.map { confidenceDriverLabel(it) }
    val baseSummary = when {
        assessment.score == 5 -> stringResource(R.string.confidence_banner_all_good)
        assessment.mainDrivers == listOf(ConfidenceDriver.CLOUD_COVER) ->
            stringResource(R.string.confidence_banner_cloud_only)
        driverNames.size == 1 ->
            stringResource(R.string.confidence_banner_main_driver, driverNames.first())
        driverNames.size >= 2 ->
            stringResource(R.string.confidence_banner_main_drivers, driverNames.joinToString(", "))
        else -> stringResource(R.string.confidence_banner_all_good)
    }
    val driverSummaryText = if (assessment.hasFreezingTransition) {
        "$baseSummary • ${stringResource(R.string.confidence_banner_freezing_short)}"
    } else {
        baseSummary
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConfidenceFractionBadge(score = assessment.score)
                    Text(
                        text = confidenceLevelLabel(assessment.score),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = tint
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.info_icon_cd),
                    modifier = Modifier.size(18.dp),
                    tint = tint
                )
            }
            Text(
                text = driverSummaryText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ConfidenceVariableRow(
    label: String,
    status: ConfidenceVariableStatus
) {
    val isDark = isSystemInDarkTheme()
    val statusColor = confidenceStatusColor(status, isDark)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(statusColor, CircleShape)
            )
            Text(
                text = confidenceStatusLabel(status),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = statusColor
            )
        }
    }
}

@Composable
fun ConfidenceExplanationDialog(
    assessment: MediumTermConfidenceAssessment,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val tint = confidenceScoreColor(assessment.score, isDark)
    val driverText = assessment.mainDrivers
        .map { confidenceDriverLabel(it).lowercase() }
        .joinToString(", ")

    val summaryText = when (assessment.score) {
        5 -> stringResource(R.string.confidence_summary_5)
        4 -> if (assessment.mainDrivers == listOf(ConfidenceDriver.CLOUD_COVER)) {
            stringResource(R.string.confidence_summary_4_cloud)
        } else {
            stringResource(R.string.confidence_summary_4)
        }
        3 -> stringResource(
            R.string.confidence_summary_3,
            driverText.ifEmpty { stringResource(R.string.confidence_var_clouds).lowercase() }
        )
        2 -> stringResource(
            R.string.confidence_summary_2,
            driverText.ifEmpty { stringResource(R.string.confidence_var_temperature).lowercase() }
        )
        else -> stringResource(
            R.string.confidence_summary_1,
            driverText.ifEmpty { stringResource(R.string.confidence_var_temperature).lowercase() }
        )
    }

    val notes = buildList {
        if (assessment.apparentTempUncertain) {
            add(stringResource(R.string.confidence_note_apparent_temp))
        }
        if (assessment.humidityUncertain) {
            add(stringResource(R.string.confidence_note_humidity))
        }
        if (assessment.hasUncertainPrecipitation) {
            add(stringResource(R.string.confidence_note_precip_prob))
        }
        if (assessment.hasFreezingTransition) {
            add(stringResource(R.string.confidence_note_freezing))
        }
        if (assessment.hasNocturnalRisk) {
            add(stringResource(R.string.confidence_note_nocturnal))
        }
    }

    TheMeteoDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.confidence_index_title)) },
        footer = { dismiss ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        dismiss()
                        onOpenSettings()
                    }
                ) {
                    Text(stringResource(R.string.open_settings))
                }
                TextButton(onClick = dismiss) {
                    Text(stringResource(R.string.close))
                }
            }
        }
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConfidenceFractionBadge(score = assessment.score)
                    Text(
                        text = confidenceLevelLabel(assessment.score),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tint
                    )
                }
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConfidenceVariableRow(
                        label = stringResource(R.string.confidence_var_temperature),
                        status = assessment.tempStatus
                    )
                    ConfidenceVariableRow(
                        label = stringResource(R.string.confidence_var_wind),
                        status = assessment.windStatus
                    )
                    ConfidenceVariableRow(
                        label = stringResource(R.string.confidence_var_pressure),
                        status = assessment.pressureStatus
                    )
                    if (assessment.hasCloudPercentiles) {
                        ConfidenceVariableRow(
                            label = stringResource(R.string.confidence_var_clouds),
                            status = assessment.cloudStatus
                        )
                    }
                }
            }

            if (notes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    notes.forEach { note ->
                        Text(
                            text = "• $note",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
                Text(
                    text = stringResource(R.string.confidence_expert_mode_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                )
            }
        }
    }
}
