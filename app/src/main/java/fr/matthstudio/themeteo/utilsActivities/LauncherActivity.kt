/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.utilsActivities

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.BuildConfig
import fr.matthstudio.themeteo.DefaultScreen
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.ResolvedPolicyInfo
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.WeatherService
import fr.matthstudio.themeteo.data.ThemeMode
import fr.matthstudio.themeteo.data.UserSettingsRepository
import fr.matthstudio.themeteo.dayChoserActivity.DayChooserActivity
import fr.matthstudio.themeteo.forecastMainActivity.ForecastMainActivity
import fr.matthstudio.themeteo.ui.TheMeteoBlurHost
import fr.matthstudio.themeteo.ui.TheMeteoDialog
import fr.matthstudio.themeteo.ui.theme.TheMeteoTheme
import fr.matthstudio.themeteo.widget.WidgetUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class LauncherActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val locationExtra = intent?.getStringExtra("LOCATION")
        if (locationExtra != null) {
            val location = WidgetUtils.deserializeLocation(locationExtra)
            if (location != null) {
                AppStateManager.markExplicitLaunchLocation(location)
            }
        }

        val app = (application as TheMeteo)
        val container = app.container
        val userSettingsRepo = container.userSettingsRepository

        lifecycleScope.launch {
            val isGcuAccepted = userSettingsRepo.gcuAccepted.first()
            if (!isGcuAccepted) {
                // First launch: do NOT pre-insert Paris here. LocationPermissionHandler
                // decides CurrentUserLocation vs Paris immediately after the user responds
                // to the system location permission popup.
                showOnboardingFlow(userSettingsRepo)
                val remotePolicy = container.weatherService.getPolicyUpdateInfo()
                if (remotePolicy != null) {
                    val resolved = remotePolicy.getPolicyForVersion(BuildConfig.VERSION_CODE)
                    if (resolved != null) {
                        AppStateManager.updateResolvedPolicyInfo(resolved)
                    }
                }
            } else {
                // Normal launch: do not block navigation waiting on remote policy network call.
                // WeatherViewModel.checkPolicyUpdates() handles policy/forced-update checks asynchronously.
                checkFirebaseConsent(userSettingsRepo)
            }
        }
    }

    private fun showForcedUpdateScreen() {
        setContent {
            val isForcedUpdateRequired by AppStateManager.isForcedUpdateRequired.collectAsState()
            val isNight by AppStateManager.isNight.collectAsState()
            val scope = rememberCoroutineScope()
            TheMeteoTheme(themeMode = ThemeMode.FIXED, isNight = isNight) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TheMeteoBlurHost {
                        if (isForcedUpdateRequired) {
                            fr.matthstudio.themeteo.forecastMainActivity.ForcedUpdateDialog(
                                onUpdateClick = {
                                    scope.launch {
                                        fr.matthstudio.themeteo.utilClasses.AppUpdateHelper.promptUpdateIfAvailable(this@LauncherActivity)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun showOnboardingFlow(userSettingsRepo: UserSettingsRepository) {
        setContent {
            val settings by AppStateManager.userSettings.collectAsState()
            val currentWmo by AppStateManager.currentWmoCode.collectAsState()
            val isNight by AppStateManager.isNight.collectAsState()
            var step by remember { mutableStateOf(OnboardingStep.GCU) }

            TheMeteoTheme(
                themeMode = settings?.themeMode ?: ThemeMode.FIXED,
                currentWmoCode = currentWmo,
                isNight = isNight
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TheMeteoBlurHost {
                        when (step) {
                            OnboardingStep.GCU -> {
                                GcuDialog(
                                    onAccept = {
                                        lifecycleScope.launch {
                                            userSettingsRepo.updateGcuAccepted(true)
                                            val resolved = AppStateManager.resolvedPolicyInfo.value
                                            if (resolved != null) {
                                                userSettingsRepo.updateLastGcuUpdate(resolved.lastGcuUpdate)
                                            }
                                            step = OnboardingStep.PRIVACY_POLICY
                                        }
                                    },
                                    onDecline = {
                                        finish()
                                    }
                                )
                            }
                            OnboardingStep.PRIVACY_POLICY -> {
                                PrivacyPolicyDialog(
                                    onContinue = {
                                        lifecycleScope.launch {
                                            val resolved = AppStateManager.resolvedPolicyInfo.value
                                            if (resolved != null) {
                                                userSettingsRepo.updateLastPrivacyPolicyUpdate(resolved.lastPrivacyPolicyUpdate)
                                            }
                                            checkFirebaseConsent(userSettingsRepo)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private enum class OnboardingStep {
        GCU,
        PRIVACY_POLICY
    }

    private suspend fun checkFirebaseConsent(userSettingsRepo: UserSettingsRepository) {
        if (BuildConfig.FIREBASE_ENABLED) {
            val consent = userSettingsRepo.firebaseConsent.first()
            if (consent == "PENDING") {
                setContent {
                    val settings by AppStateManager.userSettings.collectAsState()
                    val currentWmo by AppStateManager.currentWmoCode.collectAsState()
                    val isNight by AppStateManager.isNight.collectAsState()

                    TheMeteoTheme(
                        themeMode = settings?.themeMode ?: ThemeMode.FIXED,
                        currentWmoCode = currentWmo,
                        isNight = isNight
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            TheMeteoBlurHost {
                                ConsentDialog(
                                    onAccept = {
                                        lifecycleScope.launch {
                                            userSettingsRepo.updateFirebaseConsent("GRANTED")
                                            navigateToNextScreen(userSettingsRepo)
                                        }
                                    },
                                    onDecline = {
                                        lifecycleScope.launch {
                                            userSettingsRepo.updateFirebaseConsent("DENIED")
                                            navigateToNextScreen(userSettingsRepo)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                return
            }
        }
        navigateToNextScreen(userSettingsRepo)
    }

    private suspend fun navigateToNextScreen(userSettingsRepo: UserSettingsRepository) {
        val currentScreen = userSettingsRepo.defaultScreen.first()
            ?: DefaultScreen.FORECAST_MAIN

        val locationExtra = intent?.getStringExtra("LOCATION")

        val nextIntent = if (currentScreen == DefaultScreen.DAY_CHOSER) {
            Intent(this, DayChooserActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("LAUNCHER", true)
                if (locationExtra != null) putExtra("LOCATION", locationExtra)
            }
        } else {
            Intent(this, ForecastMainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("LAUNCHER", true)
                if (locationExtra != null) putExtra("LOCATION", locationExtra)
            }
        }
        startActivity(nextIntent)
        finish()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsentDialog(onAccept: () -> Unit, onDecline: () -> Unit) {
    var showSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()

    TheMeteoDialog(
        onDismissRequest = { },
        dismissible = false,
        title = { Text("Aidez-nous à améliorer l'application") },
        confirmButton = {
            Button(onClick = onAccept) {
                Text("Accepter")
            }
        },
        dismissButton = {
            TextButton(onClick = onDecline) {
                Text("Refuser")
            }
        }
    ) {
        Text(
            text = "Vous pouvez nous aider en partageant des rapports d'erreur anonymes en cas de plantage. Voulez-vous activer l'envoi automatique de ces rapports ?",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(
            onClick = { showSheet = true },
            modifier = Modifier.padding(0.dp)
        ) {
            Text("En savoir plus sur les services utilisés")
        }
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .padding(bottom = 32.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Services et Confidentialité",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(16.dp))

                ServiceSection(
                    title = "Firebase Crashlytics (Facultatif)",
                    description = "Utilisé pour collecter des rapports d'erreur détaillés lorsqu'un problème survient. Cela nous aide à identifier et corriger les bugs rapidement."
                )

                ServiceSection(
                    title = "Open-Meteo & Météo-France (Obligatoire)",
                    description = "Services tiers utilisés pour récupérer les données météo et les vigilances. Votre position est envoyée de manière anonyme pour obtenir les prévisions locales."
                )

                ServiceSection(
                    title = "Google Maps & OSMDroid (Obligatoire)",
                    description = "Utilisés pour l'affichage des cartes et la sélection de lieux. Ces services peuvent collecter des données d'utilisation conformément à leurs propres politiques de confidentialité."
                )

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Note : Toutes les données de crash collectées sont anonymisées et ne permettent pas de vous identifier personnellement. Firebase Analytics a été totalement désactivé.",
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
fun ServiceSection(title: String, description: String) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(description, fontSize = 14.sp)
    }
}

@Composable
fun GcuDialog(
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    weatherService: WeatherService? = (LocalContext.current.applicationContext as? TheMeteo)?.container?.weatherService
) {
    var isLoading by remember { mutableStateOf(true) }
    var hasError by remember { mutableStateOf(false) }
    var pageReady by remember { mutableStateOf(false) }
    var hasScrolledToBottom by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var loadedRequestKey by remember { mutableStateOf("") }
    var isFetchingPolicy by remember { mutableStateOf(false) }
    var policyFetchError by remember { mutableStateOf(false) }

    val resolvedPolicy by AppStateManager.resolvedPolicyInfo.collectAsState()

    LaunchedEffect(refreshTrigger, resolvedPolicy == null) {
        if (resolvedPolicy == null) {
            isFetchingPolicy = true
            policyFetchError = false
            val remote = weatherService?.getPolicyUpdateInfo()
            val resolved = remote?.getPolicyForVersion(BuildConfig.VERSION_CODE)
            if (resolved != null) {
                AppStateManager.updateResolvedPolicyInfo(resolved)
                policyFetchError = false
            } else {
                policyFetchError = true
            }
            isFetchingPolicy = false
        }
    }

    val policyInfo = resolvedPolicy
    if (policyInfo == null) {
        TheMeteoDialog(
            onDismissRequest = { },
            dismissible = false,
            title = { Text(stringResource(R.string.gcu_title)) },
            confirmButton = {
                Button(onClick = {}, enabled = false) {
                    Text(stringResource(R.string.accept))
                }
            },
            dismissButton = {
                TextButton(onClick = onDecline) {
                    Text(stringResource(R.string.decline))
                }
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isFetchingPolicy && !policyFetchError) {
                    CircularProgressIndicator()
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(R.string.gcu_content_error),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        Button(onClick = { refreshTrigger++ }) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }
            }
        }
        return
    }

    val currentUrl = policyInfo.gcuUrl
    val requestKey = "$currentUrl#$refreshTrigger"

    TheMeteoDialog(
        onDismissRequest = { },
        dismissible = false,
        title = { Text(stringResource(R.string.gcu_title)) },
        confirmButton = {
            Button(
                onClick = onAccept,
                enabled = pageReady && !isLoading && !hasError && hasScrolledToBottom
            ) {
                Text(stringResource(R.string.accept))
            }
        },
        dismissButton = {
            TextButton(onClick = onDecline) {
                Text(stringResource(R.string.decline))
            }
        }
    ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                ) {
                    AndroidView(
                        factory = { context ->
                            WebView(context).apply {
                                var mainFrameError = false
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(
                                        view: WebView?,
                                        url: String?,
                                        favicon: Bitmap?
                                    ) {
                                        super.onPageStarted(view, url, favicon)
                                        mainFrameError = false
                                        isLoading = true
                                        hasError = false
                                        pageReady = false
                                        hasScrolledToBottom = false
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
                                                    hasScrolledToBottom = true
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
                                            hasScrolledToBottom = false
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
                                            hasScrolledToBottom = false
                                        }
                                    }
                                }
                                setOnScrollChangeListener { v, _, scrollY, _, _ ->
                                    if (pageReady && !isLoading && !hasError && v.height > 0 && (scrollY > 0 || !v.canScrollVertically(1))) {
                                        val wv = v as? WebView
                                        val atBottom = !v.canScrollVertically(1) ||
                                            (wv != null && wv.contentHeight > 0 && scrollY + wv.height >= (wv.contentHeight * wv.resources.displayMetrics.density).toInt() - 12)
                                        if (atBottom) {
                                            hasScrolledToBottom = true
                                        }
                                    }
                                }
                                loadedRequestKey = requestKey
                                loadUrl(currentUrl)
                            }
                        },
                        update = { webView ->
                            if (loadedRequestKey != requestKey) {
                                loadedRequestKey = requestKey
                                isLoading = true
                                hasError = false
                                pageReady = false
                                hasScrolledToBottom = false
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
                            modifier = Modifier.align(Alignment.Center).padding(16.dp),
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

                if (!hasScrolledToBottom && !isLoading && !hasError) {
                    Text(
                        text = stringResource(R.string.gcu_scroll_to_bottom),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
    }
}

@Composable
fun PrivacyPolicyDialog(
    onContinue: () -> Unit,
    weatherService: WeatherService? = (LocalContext.current.applicationContext as? TheMeteo)?.container?.weatherService
) {
    var isLoading by remember { mutableStateOf(true) }
    var hasError by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var loadedRequestKey by remember { mutableStateOf("") }
    var isFetchingPolicy by remember { mutableStateOf(false) }
    var policyFetchError by remember { mutableStateOf(false) }

    val resolvedPolicy by AppStateManager.resolvedPolicyInfo.collectAsState()

    LaunchedEffect(refreshTrigger, resolvedPolicy == null) {
        if (resolvedPolicy == null) {
            isFetchingPolicy = true
            policyFetchError = false
            val remote = weatherService?.getPolicyUpdateInfo()
            val resolved = remote?.getPolicyForVersion(BuildConfig.VERSION_CODE)
            if (resolved != null) {
                AppStateManager.updateResolvedPolicyInfo(resolved)
                policyFetchError = false
            } else {
                policyFetchError = true
            }
            isFetchingPolicy = false
        }
    }

    val policyInfo = resolvedPolicy
    if (policyInfo == null) {
        TheMeteoDialog(
            onDismissRequest = { },
            dismissible = false,
            title = { Text(stringResource(R.string.privacy_policy_title)) },
            confirmButton = {
                Button(onClick = {}, enabled = false) {
                    Text(stringResource(R.string.continue_button))
                }
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isFetchingPolicy && !policyFetchError) {
                    CircularProgressIndicator()
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(R.string.gcu_content_error),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        Button(onClick = { refreshTrigger++ }) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }
            }
        }
        return
    }

    val currentUrl = policyInfo.privacyPolicyUrl
    val requestKey = "$currentUrl#$refreshTrigger"

    TheMeteoDialog(
        onDismissRequest = { },
        dismissible = false,
        title = { Text(stringResource(R.string.privacy_policy_title)) },
        confirmButton = {
            Button(
                onClick = onContinue,
                enabled = !isLoading && !hasError
            ) {
                Text(stringResource(R.string.continue_button))
            }
        }
    ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
            ) {
                AndroidView(
                    factory = { context ->
                        WebView(context).apply {
                            var mainFrameError = false
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: Bitmap?
                                ) {
                                    super.onPageStarted(view, url, favicon)
                                    mainFrameError = false
                                    isLoading = true
                                    hasError = false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (!mainFrameError && url != null && url != "about:blank") {
                                        isLoading = false
                                    }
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
                                    }
                                }
                            }
                            loadedRequestKey = requestKey
                            loadUrl(currentUrl)
                        }
                    },
                    update = { webView ->
                        if (loadedRequestKey != requestKey) {
                            loadedRequestKey = requestKey
                            isLoading = true
                            hasError = false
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
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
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
    }
}
