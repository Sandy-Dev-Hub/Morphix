package com.morphix.app.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.morphix.app.overlay.IslandOverlayController
import com.morphix.app.overlay.MorphixIslandPill
import com.morphix.app.permissions.OverlayPermissionHelper
import com.morphix.app.permissions.rememberOverlayPermissionState
import com.morphix.app.settings.AnimationPreset
import com.morphix.app.ui.theme.MorphixColors
import com.morphix.app.ui.theme.MorphixThemeTokens
import kotlinx.coroutines.delay

@Composable
fun OnboardingScreen(
    onContinue: () -> Unit,
    onSkip: () -> Unit
) {
    val context = LocalContext.current
    val spacing = MorphixThemeTokens.spacing
    val hasOverlayPermission by rememberOverlayPermissionState()

    var previewExpanded by remember { mutableStateOf(false) }
    var userInteracted by remember { mutableStateOf(false) }

    LaunchedEffect(userInteracted) {
        if (!userInteracted) {
            while (true) {
                delay(2000)
                previewExpanded = !previewExpanded
            }
        }
    }

    val springSpec = IslandOverlayController.springSpecFor(AnimationPreset.BALANCED)
    val previewW by animateDpAsState(
        targetValue = if (previewExpanded) 280.dp else 126.dp,
        animationSpec = springSpec,
        label = "onboardingPreviewW"
    )
    val previewH by animateDpAsState(
        targetValue = if (previewExpanded) 116.dp else 34.dp,
        animationSpec = springSpec,
        label = "onboardingPreviewH"
    )
    val previewCorner by animateDpAsState(
        targetValue = if (previewExpanded) 28.dp else 17.dp,
        animationSpec = springSpec,
        label = "onboardingPreviewCorner"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(spacing.lg),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                // Welcome
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Text(
                        text = "Welcome to Morphix",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Beyond the Notch — a lightweight, open-source activity island designed for Android.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Animated Preview
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(Color(0xFF070709))
                                .padding(top = 12.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            MorphixIslandPill(
                                width = previewW,
                                height = previewH,
                                cornerRadius = previewCorner,
                                isWhitePill = false,
                                expanded = previewExpanded,
                                title = "Morphix",
                                subtitle = "Adaptive · Private · Open Source",
                                onTap = {
                                    userInteracted = true
                                    previewExpanded = !previewExpanded
                                }
                            )
                        }
                        Text(
                            text = "Tap the preview to expand and collapse.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Privacy Explanation
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Text(
                            text = "Privacy by design",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Offline only: zero internet permission, no analytics, and no ads.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• No Accessibility Service: Morphix never reads your screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Feature-scoped permissions: each permission is requested only when you enable its feature.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Permission Setup
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (hasOverlayPermission) MorphixColors.Positive else MorphixColors.Warning
                                    )
                            )
                            Text(
                                text = "Overlay permission",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = if (hasOverlayPermission) {
                                "Granted — tap Continue to launch the island."
                            } else {
                                "Needed to display the island above other apps. You can also skip and grant it later."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasOverlayPermission) MorphixColors.Positive else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!hasOverlayPermission) {
                            Spacer(modifier = Modifier.height(spacing.xxs))
                            OutlinedButton(
                                onClick = { OverlayPermissionHelper.openSettings(context) },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Grant Overlay Permission")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.md))

            // Continue and Safe Skip
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Button(
                    onClick = onContinue,
                    enabled = hasOverlayPermission,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Continue & Start Island")
                }
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Skip for now")
                }
            }
        }
    }
}
