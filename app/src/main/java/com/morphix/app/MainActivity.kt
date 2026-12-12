package com.morphix.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.morphix.app.overlay.MorphixOverlayService
import com.morphix.app.permissions.OverlayPermissionHelper
import com.morphix.app.settings.IslandSettingsRepository
import com.morphix.app.ui.DashboardScreen
import com.morphix.app.ui.OnboardingScreen
import com.morphix.app.ui.OverlayPermissionScreen
import com.morphix.app.ui.theme.IslandAccent
import com.morphix.app.ui.theme.MorphixTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settingsRepo = remember { IslandSettingsRepository(this@MainActivity) }
            val settings by settingsRepo.settings.collectAsState(initial = null)
            MorphixTheme(accent = settings?.accentColor ?: IslandAccent.BLUE) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val scope = rememberCoroutineScope()
                    var showPermissionScreen by rememberSaveable { mutableStateOf(false) }

                    val loaded = settings
                    when {
                        loaded == null -> {
                            // Wait briefly for initial DataStore read on AMOLED black surface
                        }

                        !loaded.hasCompletedOnboarding -> {
                            OnboardingScreen(
                                onContinue = {
                                    scope.launch {
                                        settingsRepo.setOnboardingCompleted(true)
                                    }
                                    if (OverlayPermissionHelper.isGranted(this@MainActivity)) {
                                        MorphixOverlayService.start(this@MainActivity)
                                    }
                                },
                                onSkip = {
                                    scope.launch {
                                        settingsRepo.setOnboardingCompleted(true)
                                    }
                                }
                            )
                        }

                        showPermissionScreen -> {
                            OverlayPermissionScreen(
                                onContinue = { showPermissionScreen = false }
                            )
                        }

                        else -> {
                            DashboardScreen(
                                savedSettings = loaded,
                                repository = settingsRepo,
                                onOpenPermissionScreen = { showPermissionScreen = true },
                                onReplayOnboarding = {
                                    scope.launch {
                                        settingsRepo.setOnboardingCompleted(false)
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
