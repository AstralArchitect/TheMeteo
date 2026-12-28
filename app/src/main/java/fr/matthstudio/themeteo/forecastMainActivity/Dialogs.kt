/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.forecastMainActivity

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Nature
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.SevereCold
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import androidx.fragment.app.strictmode.FragmentStrictMode
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.BuildConfig
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.ResolvedPolicyInfo
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.WeatherDataState
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import fr.matthstudio.themeteo.utilClasses.VigilanceInfos
import fr.matthstudio.themeteo.utilClasses.toSmartString
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import fr.matthstudio.themeteo.utilClasses.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@Preview()
@Composable
fun PolicyUpdateDialogPreview() {
    PolicyUpdateDialog(onAccept = {})
}

@Composable
fun AirQualityDetailsDialog(viewModel: WeatherViewModel, onDismiss: () -> Unit) {
    val environmentalData by viewModel.environmentalData.collectAsState()
    val data = environmentalData ?: return

    // État du jour sélectionné
    var selectedDayIndex by remember { mutableIntStateOf(0) }
    val currentDay = data.days.getOrNull(selectedDayIndex) ?: data.days.firstOrNull() ?: return

    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()

    fun animateAndDismiss() {
        visibleState.targetState = false
    }

    LaunchedEffect(visibleState.isIdle, visibleState.currentState, visibleState.targetState) {
        if (visibleState.isIdle && !visibleState.currentState && !visibleState.targetState) {
            onDismiss()
        }
    }

    BackHandler(enabled = visibleState.targetState) {
        animateAndDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isBatterySaverActive) Color.Transparent else Color.Black.copy(
                    alpha = 0.6f
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { animateAndDismiss() },
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f)
        ) {
            Surface(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f)
                    .clickable(enabled = false) { },
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = stringResource(R.string.environmental_details),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    // NAVIGATION PAR JOURS (TRENDS)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        data.days.forEachIndexed { index, day ->
                            val isSelected = index == selectedDayIndex
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedDayIndex = index },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (index == 0) stringResource(R.string.today) else day.dateLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    // Point de couleur représentant le jour
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(day.globalColor)
                                    )
                                }
                            }
                        }
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        // SECTION 1 : QUALITÉ DE L'AIR
                        item {
                            EnvironmentalSectionHeader(
                                title = stringResource(R.string.air_quality),
                                icon = Icons.Rounded.Air,
                                color = currentDay.airQuality.color
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            val air = currentDay.airQuality
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(air.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    if (air.value != 0) Text("${air.value} AQI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }

                                if (air.minAqi > 0 || air.maxAqi > 0) {
                                    Row(
                                        modifier = Modifier.padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        Text(
                                            text = "${stringResource(R.string.min)}: ${air.minAqi}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${stringResource(R.string.max)}: ${air.maxAqi}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${stringResource(R.string.avg)}: ${air.avgAqi}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(air.color.copy(alpha = 0.2f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(
                                                if (air.value > 0)
                                                    (air.value.toFloat() / air.scaleMax.coerceAtLeast(1).toFloat()).coerceIn(
                                                        0f,
                                                        1f
                                                    )
                                                else 0f
                                            )
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(air.color)
                                    )
                                }
                            }
                        }

                        // Polluants
                        currentDay.airQuality.let { air ->
                            item {
                                Text(stringResource(R.string.air_components), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(8.dp))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    air.pollutants.forEach { pollutant ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            border = BorderStroke(
                                                1.dp,
                                                if (pollutant.color != Color.Gray) pollutant.color.copy(alpha = 0.5f)
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (pollutant.color != Color.Gray) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(pollutant.color)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                }
                                                Column {
                                                    Text(pollutant.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text(pollutant.value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // SECTION 2 : POLLEN (affichée uniquement si les données sont disponibles pour ce jour)
                        currentDay.pollen?.let { pollen ->
                            item {
                                EnvironmentalSectionHeader(
                                    title = stringResource(R.string.pollen_risks),
                                    icon = Icons.Rounded.Grain,
                                    color = pollen.color
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    listOfNotNull(
                                        Triple(pollen.tree, stringResource(R.string.trees), Icons.Rounded.Nature),
                                        Triple(pollen.grass, stringResource(R.string.grasses), Icons.Rounded.Grass),
                                        Triple(pollen.weed, stringResource(R.string.weed), Icons.Rounded.LocalFlorist)
                                    ).forEach { (type, name, icon) ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Box {
                                                EnvironmentalGauge(
                                                    value = (type?.level?.toFloat() ?: 0f) / 5f,
                                                    color = type?.color ?: MaterialTheme.colorScheme.outlineVariant,
                                                    modifier = Modifier.size(80.dp)
                                                )
                                                Text(
                                                    text = name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .offset(y = 6.dp)
                                                )
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = null,
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .offset(y = (-11).dp),
                                                    tint = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            Text(
                                                text = "${type?.level ?: 0}/5",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            // Display a short description (ex: Low, Moderate, etc.)
                                            Text(
                                                text = getPollenShortDescFromLevel(type?.level ?: 0),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                // Specific plants components (types) and their levels/descriptions
                                if (pollen.plants.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pollen.plants.forEach { plant ->
                                            val color = if(!isSystemInDarkTheme())
                                                plant.color.copy(red = plant.color.red * 0.5f, green = plant.color.green * 0.5f, blue = plant.color.blue * 0.5f)
                                            else plant.color
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = plant.color.copy(alpha = 0.1f),
                                                border = BorderStroke(1.dp, plant.color.copy(alpha = 0.3f))
                                            ) {
                                                Column(modifier = Modifier.padding(12.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        ResponsiveText(
                                                            text = plant.name,
                                                            modifier = Modifier.weight(1f),
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = color,
                                                            maxLines = 1
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text(
                                                            text = "${plant.level}/5",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = color,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                    if (!plant.description.isNullOrEmpty() && plant.description != "null") {
                                                        Text(
                                                            text = plant.description,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.padding(top = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // SECTION 3 : CONSEILS SANTÉ (Basés sur l'air ou pollen du jour)
                        /*item {
                            EnvironmentalSectionHeader(
                                title = stringResource(R.string.health_advice),
                                icon = Icons.Rounded.HealthAndSafety,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            val adviceList = currentDay.airQuality.healthAdvice ?: emptyList()
                            if (adviceList.isNotEmpty()) {
                                adviceList.forEach { advice ->
                                    HealthAdviceCard(advice.title, advice.advice)
                                }
                            } else {
                                HealthAdviceCard("Information", "Continuez à surveiller les indices pour adapter vos activités.")
                            }
                        }*/

                        item {
                            Text(
                                text = "Powered by Google Maps Platform",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Button(
                        onClick = { animateAndDismiss() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(stringResource(R.string.close))
                    }
                }
            }
        }
    }
}

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
fun SunMoonDetailsDialog(viewModel: WeatherViewModel, onDismiss: () -> Unit) {
    // Ticker temps réel (1 seconde) lorsque le dialogue Soleil & Lune est ouvert
    LaunchedEffect(Unit) {
        viewModel.recalculateSunMoonNow(onlyCurrentPosition = false)
        while (isActive) {
            delay(1000L.milliseconds)
            viewModel.recalculateSunMoonNow(onlyCurrentPosition = true)
        }
    }

    // Animation state
    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()
    val sunData by viewModel.sunData.collectAsState()

    fun animateAndDismiss() {
        visibleState.targetState = false
    }

    LaunchedEffect(visibleState.isIdle, visibleState.currentState, visibleState.targetState) {
        if (visibleState.isIdle && !visibleState.currentState && !visibleState.targetState) {
            onDismiss()
        }
    }

    BackHandler(enabled = visibleState.targetState) {
        animateAndDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isBatterySaverActive) Color.Transparent else Color.Black.copy(
                    alpha = 0.6f
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { animateAndDismiss() },
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f)
        ) {
            Surface(
                modifier = Modifier
                    .padding(32.dp)
                    .fillMaxWidth()
                    .height(LocalConfiguration.current.screenHeightDp.dp * 0.8f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = false
                    ) { },
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                ) {
                    Text(
                        stringResource(R.string.sun_details),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    sunData?.zoneId?.let { zone ->
                        val offsetId = remember(zone) {
                            java.time.ZonedDateTime.now(zone).offset.id.let { if (it == "Z") "UTC" else "UTC$it" }
                        }
                        Text(
                            text = "${zone.id} ($offsetId)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)
                        )
                    } ?: Spacer(modifier = Modifier.height(16.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // Sun Section
                        Column {
                            Text(stringResource(R.string.sun_path), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            SunPathVisualization(viewModel)
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Moon Section
                        MoonDetailsSection(viewModel)

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        SunMoonCompass(viewModel)
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    TextButton(
                        onClick = { animateAndDismiss() },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(stringResource(R.string.close))
                    }
                }
            }
        }
    }
}

@Composable
fun PolicyUpdateDialog(onAccept: () -> Unit) {
    val userSettings by AppStateManager.userSettings.collectAsState()
    val resolvedPolicy by AppStateManager.resolvedPolicyInfo.collectAsState()
    val policyInfo = resolvedPolicy ?: return

    val requiresGcu = remember(userSettings?.lastGcuUpdate, policyInfo.lastGcuUpdate) {
        userSettings?.lastGcuUpdate != policyInfo.lastGcuUpdate
    }
    val requiresPrivacy = remember(userSettings?.lastPrivacyPolicyUpdate, policyInfo.lastPrivacyPolicyUpdate) {
        userSettings?.lastPrivacyPolicyUpdate != policyInfo.lastPrivacyPolicyUpdate
    }
    val mustReadGcu = requiresGcu || !requiresPrivacy
    val mustReadPrivacy = requiresPrivacy

    var selectedTab by remember { mutableIntStateOf(if (mustReadGcu) 0 else 1) }
    var isLoading by remember { mutableStateOf(true) }
    var hasError by remember { mutableStateOf(false) }
    var pageReady by remember { mutableStateOf(false) }
    var gcuReadToBottom by remember { mutableStateOf(!mustReadGcu) }
    var privacyReadToBottom by remember { mutableStateOf(!mustReadPrivacy) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var loadedRequestKey by remember { mutableStateOf("") }

    val currentUrl = if (selectedTab == 0) policyInfo.gcuUrl else policyInfo.privacyPolicyUrl
    val requestKey = "$selectedTab#$currentUrl#$refreshTrigger"
    val currentTabRead = if (selectedTab == 0) gcuReadToBottom else privacyReadToBottom

    AlertDialog(
        onDismissRequest = { },
        title = { Text(stringResource(R.string.policy_update_title)) },
        text = {
            Column {
                Text(stringResource(R.string.policy_update_message), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))

                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = {
                            if (selectedTab != 0) {
                                selectedTab = 0
                            }
                        },
                        text = { Text(stringResource(R.string.gcu_title), style = MaterialTheme.typography.labelMedium) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = {
                            if (selectedTab != 1) {
                                selectedTab = 1
                            }
                        },
                        text = { Text(stringResource(R.string.privacy_policy_title), style = MaterialTheme.typography.labelMedium) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                ) {
                    val currentTabState by remember(selectedTab) { mutableStateOf(selectedTab) }
                    AndroidView(
                        factory = { context ->
                            WebView(context).apply {
                                var mainFrameError = false
                                tag = currentTabState
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        mainFrameError = false
                                        isLoading = true
                                        hasError = false
                                        pageReady = false
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        if (url == null || url == "about:blank" || mainFrameError) {
                                            isLoading = false
                                            return
                                        }
                                        isLoading = false
                                        view?.postDelayed({
                                            if (!mainFrameError && view.contentHeight > 0 && view.height > 0) {
                                                pageReady = true
                                                val contentPx = view.contentHeight * view.resources.displayMetrics.density
                                                if (!view.canScrollVertically(1) && !view.canScrollVertically(-1) && contentPx <= view.height + 8f) {
                                                    if ((view.tag as? Int) == 0) gcuReadToBottom = true
                                                    else privacyReadToBottom = true
                                                }
                                            }
                                        }, 350L)
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        if (request?.isForMainFrame == true) {
                                            mainFrameError = true
                                            isLoading = false
                                            hasError = true
                                            pageReady = false
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: WebResourceResponse?
                                    ) {
                                        super.onReceivedHttpError(view, request, errorResponse)
                                        if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
                                            mainFrameError = true
                                            isLoading = false
                                            hasError = true
                                            pageReady = false
                                        }
                                    }
                                }
                                setOnScrollChangeListener { v, _, scrollY, _, _ ->
                                    if (pageReady && !isLoading && !hasError && v.height > 0 && (scrollY > 0 || !v.canScrollVertically(1))) {
                                        val wv = v as? WebView
                                        val atBottom = !v.canScrollVertically(1) ||
                                            (wv != null && wv.contentHeight > 0 && scrollY + wv.height >= (wv.contentHeight * wv.resources.displayMetrics.density).toInt() - 12)
                                        if (atBottom) {
                                            if ((v.tag as? Int) == 0) gcuReadToBottom = true
                                            else privacyReadToBottom = true
                                        }
                                    }
                                }
                                loadedRequestKey = requestKey
                                loadUrl(currentUrl)
                            }
                        },
                        update = { webView ->
                            webView.tag = selectedTab
                            if (loadedRequestKey != requestKey) {
                                loadedRequestKey = requestKey
                                isLoading = true
                                hasError = false
                                pageReady = false
                                webView.loadUrl(currentUrl)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    if (hasError) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                stringResource(R.string.gcu_content_error),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            Button(onClick = { refreshTrigger++ }) {
                                Text(stringResource(R.string.retry))
                            }
                        }
                    }
                }

                if ((!currentTabRead || !gcuReadToBottom || !privacyReadToBottom) && !isLoading && !hasError) {
                    Text(
                        text = stringResource(R.string.gcu_scroll_to_bottom),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                enabled = !isLoading && !hasError && gcuReadToBottom && privacyReadToBottom
            ) {
                Text(stringResource(R.string.accept))
            }
        },
        dismissButton = {

        }
    )
}

@Composable
fun VigilanceDetailsDialog(vigilanceData: VigilanceInfos, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    val formatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val dayFormatter = remember { DateTimeFormatter.ofPattern("dd/MM") }
    val parisZone = remember { ZoneId.of("Europe/Paris") }
    val todayParis = remember { LocalDate.now(parisZone) }
    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()

    fun animateAndDismiss() {
        visibleState.targetState = false
    }

    LaunchedEffect(visibleState.isIdle, visibleState.currentState, visibleState.targetState) {
        if (visibleState.isIdle && !visibleState.currentState && !visibleState.targetState) {
            onDismiss()
        }
    }

    BackHandler(enabled = visibleState.targetState) {
        animateAndDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isBatterySaverActive) Color.Transparent else Color.Black.copy(
                    alpha = 0.6f
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { animateAndDismiss() },
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f)
        ) {
            Surface(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.8f)
                    .clickable(enabled = false) { },
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        stringResource(
                            R.string.vigilance_alerts_dept_code,
                            vigilanceData.departmentCode
                        ),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(vigilanceData.alerts) { alert ->
                            val alertColor = when (alert.maxColorId) {
                                1 -> Color(0xFF4CAF50)
                                2 -> Color(0xFFFFEB3B)
                                3 -> Color(0xFFFF9800)
                                4 -> Color(0xFFF44336)
                                else -> MaterialTheme.colorScheme.outline
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        alertColor.copy(alpha = 0.1f),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .padding(12.dp)
                            ) {
                                val isDark = isSystemInDarkTheme()
                                val itemContentColor = if (!isDark) when (alert.maxColorId) {
                                    2 -> Color(0xFF422B00) // Marron très foncé
                                    3 -> Color(0xFFE65100) // Orange foncé
                                    4 -> Color(0xFFB71C1C) // Rouge foncé
                                    else -> MaterialTheme.colorScheme.onSurface
                                } else alertColor

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = getPhenomenonIcon(alert.phenomenonId),
                                        contentDescription = null,
                                        tint = itemContentColor,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = stringResource(mapPhenomenonIdToName(alert.phenomenonId)),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = itemContentColor
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                alert.steps.forEach { step ->
                                    val start = runCatching { OffsetDateTime.parse(step.beginTime).atZoneSameInstant(parisZone) }.getOrNull()
                                    val end = runCatching { OffsetDateTime.parse(step.endTime).atZoneSameInstant(parisZone) }.getOrNull()
                                    if (start == null || end == null) return@forEach

                                    val stepColor = when (step.colorId) {
                                        1 -> Color(0xFF4CAF50)
                                        2 -> Color(0xFFFFEB3B)
                                        3 -> Color(0xFFFF9800)
                                        4 -> Color(0xFFF44336)
                                        else -> Color.Gray
                                    }

                                    Row(
                                        modifier = Modifier.padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(modifier = Modifier
                                            .size(10.dp)
                                            .background(stepColor, CircleShape))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${start.format(formatter)} ${if (start.toLocalDate() != todayParis) "(${start.format(dayFormatter)})" else ""} - " +
                                                    "${end.format(formatter)} ${if (end.toLocalDate() != todayParis) "(${end.format(dayFormatter)})" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, "https://vigilance.meteofrance.fr/fr".toUri())
                                context.startActivity(intent)
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.official_website), style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        TextButton(onClick = { animateAndDismiss() }) {
                            Text(stringResource(R.string.close))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RainForecastExplanationDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismiss,
        title = { Text(stringResource(R.string.rain_forecast_explanation_title)) },
        text = {
            Column() {
                Text(
                    stringResource(R.string.rain_forecast_explanation_1),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(5.dp))
                Row {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .background(color = Color(0xFF90CAF9))
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.rain_rate_low))
                }
                Spacer(modifier = Modifier.height(1.dp))
                Row {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .background(color = Color(0xFF42A5F5))
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.rain_rate_medium))
                }
                Spacer(modifier = Modifier.height(1.dp))
                Row {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .background(color = Color(0xFF2962FF))
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.rain_rate_high))
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    stringResource(R.string.rain_forecast_explanation_2),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {

        }
    )
}

@Composable
fun InfoExplanationDialog(
    title: String,
    body: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
fun PrecipitationExplanationDialog(
    isShortTerm: Boolean = false,
    onDismiss: () -> Unit
) {
    val body = stringResource(R.string.precipitation_explanation_body) +
        if (isShortTerm) stringResource(R.string.precipitation_explanation_short_term_extra) else ""
    InfoExplanationDialog(
        title = stringResource(R.string.precipitation_explanation_title),
        body = body,
        onDismiss = onDismiss
    )
}

@Composable
fun ForcedUpdateDialog(
    onUpdateClick: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { /* Non-dismissible modal */ },
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.force_update_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = stringResource(R.string.force_update_message_default),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = {
            Button(
                onClick = onUpdateClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.update_button))
            }
        }
    )
}