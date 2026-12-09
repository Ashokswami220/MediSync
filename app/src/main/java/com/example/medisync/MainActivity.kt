package com.example.medisync

import android.Manifest
import android.content.res.Configuration
import android.graphics.Color.TRANSPARENT
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.SystemBarStyle.Companion.auto
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.medisync.data.SettingsManager
import com.example.medisync.ui.components.CustomToast
import com.example.medisync.ui.navigation.NavApp
import com.example.medisync.ui.navigation.Routes
import com.example.medisync.ui.theme.LocalAppearance
import com.example.medisync.ui.theme.MediSyncTheme
import com.example.medisync.utils.GlobalToastManager
import com.example.medisync.utils.HapticHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.android.inject
import com.google.android.gms.ads.MobileAds

class MainActivity : AppCompatActivity() {
    private val settingsManager: SettingsManager by inject()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Propagate locale/theme config changes directly to Compose so stringResource()
        // updates smoothly in-place without tearing down navigation or flashing the screen.
        val root = window?.decorView?.findViewById<ViewGroup>(android.R.id.content)
        val composeView = root?.getChildAt(0) as? ComposeView
        composeView?.dispatchConfigurationChanged(newConfig)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Initialize AdMob
        MobileAds.initialize(this) {}

        HapticHelper.init()

        // Read initial DataStore snapshot once so NavHost mounts on frame 1 (prevents black flash
        // and preserves NavController back stack across locale/config changes).
        val initialSettings = runBlocking(Dispatchers.IO) {
            settingsManager.readInitialSettings()
        }

        setContent {
            val storedAppearance by settingsManager.appearanceFlow.collectAsState(
                initial = initialSettings.appearance
            )
            val appearanceState = remember(storedAppearance) { mutableStateOf(storedAppearance) }

            LaunchedEffect(appearanceState.value) {
                if (appearanceState.value != storedAppearance) {
                    settingsManager.setAppearanceTheme(appearanceState.value)
                }
            }

            val requestPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { /* Handle permission result if necessary */ }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            val darkTheme = when (appearanceState.value) {
                "Light" -> false
                "Dark" -> true
                else -> isSystemInDarkTheme()
            }

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = auto(
                        TRANSPARENT,
                        TRANSPARENT,
                    ) { darkTheme },
                    navigationBarStyle = auto(
                        TRANSPARENT,
                        TRANSPARENT,
                    ) { darkTheme }
                )
                onDispose {}
            }

            val onboardingCompleted by settingsManager.onboardingCompletedFlow.collectAsState(
                initial = initialSettings.onboardingCompleted
            )

            val startDest = remember(initialSettings.onboardingCompleted) {
                if (onboardingCompleted) Routes.MAIN_TABS else Routes.CAROUSEL
            }

            CompositionLocalProvider(LocalAppearance provides appearanceState) {
                MediSyncTheme(darkTheme = darkTheme) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        NavApp(
                            startDestination = startDest,
                            initialRole = initialSettings.userRole
                        )

                        val toastState by GlobalToastManager.toastState.collectAsState()
                        val isKeyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                        CustomToast(
                            message = toastState.message,
                            isVisible = toastState.isVisible,
                            icon = toastState.icon,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .imePadding()
                                .padding(bottom = if (isKeyboardOpen) 16.dp else 105.dp),
                            onDismiss = { GlobalToastManager.dismissToast() }
                        )
                    }
                }
            }
        }
    }
}