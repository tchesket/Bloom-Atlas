package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AnatomyViewType
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.InteractiveVulva3DCanvas
import com.example.ui.components.computeResponsiveViewportHeight
import com.example.ui.viewmodel.AtlasUiState
import com.example.ui.viewmodel.VulvaDisplayMode

@Composable
fun AnatomyScreen(
    uiState: AtlasUiState,
    onSelectView: (AnatomyViewType) -> Unit,
    onSelectPart: (String) -> Unit,
    onToggleLabels: () -> Unit,
    onSelectVulvaDisplayMode: (VulvaDisplayMode) -> Unit,
    onToggleHoldVulvaOpen: () -> Unit,
    onResetVulvaTissue: () -> Unit,
    onSelectVulvaTone: (Int) -> Unit,
    onToggleMedicalPlates: () -> Unit,
    onToggleHaptics: () -> Unit,
    onToggleTouchExplore: () -> Unit,
    modifier: Modifier = Modifier,
    blossomViewportState: BlossomViewportSessionState = remember { BlossomViewportSessionState() },
    onSendTalkMessage: (String) -> Unit = {},
    onRetryTalkMessage: () -> Unit = {},
    onDismissTalkBubble: () -> Unit = {},
    onToggleTalkVoice: () -> Unit = {},
    onSetTalkListening: (Boolean, String) -> Unit = { _, _ -> },
    onSetTalkSpeaking: (Boolean) -> Unit = {},
    onShowTalkNotice: (String) -> Unit = {}
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val responsiveViewportHeight = computeResponsiveViewportHeight(
            availableWidth = maxWidth,
            availableHeight = maxHeight
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = !uiState.touchExploreMode,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        // Editorial Hero Header Banner
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_atlas_1795315100018),
                        contentDescription = stringResource(R.string.cd_hero_banner),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.14f),
                                        Color(0xFF2B1310).copy(alpha = 0.80f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = stringResource(R.string.app_tagline),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White
                        )
                        Text(
                            text = "Use your own fingers to gently spread, lift the hood, or glide across anatomy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.90f)
                        )
                    }
                }
            }
        }

        // Meet Blossom Header + Direct 3D Studio Controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.meet_blossom_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.meet_blossom_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Interactive Control Strip for 3D Studio
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        FilterChip(
                            selected = uiState.holdVulvaOpen,
                            onClick = onToggleHoldVulvaOpen,
                            modifier = Modifier.testTag("toggle_hold_vulva_open"),
                            label = { Text(if (uiState.holdVulvaOpen) "Holding Open" else "Hold Open") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (uiState.holdVulvaOpen) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                    contentDescription = "Hold labia and hood open when lifting fingers",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }

                    item {
                        FilterChip(
                            selected = false,
                            onClick = onResetVulvaTissue,
                            modifier = Modifier.testTag("reset_vulva_tissue"),
                            label = { Text("Reset") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.RestartAlt,
                                    contentDescription = "Reset Blossom's pose and tissue to resting state",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }

                    item {
                        FilterChip(
                            selected = uiState.hapticsEnabled,
                            onClick = onToggleHaptics,
                            modifier = Modifier.testTag("toggle_haptics"),
                            label = { Text(if (uiState.hapticsEnabled) "Haptics On" else "Haptics Off") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Vibration,
                                    contentDescription = "Toggle haptic vibrations",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        )
                    }

                    item {
                        FilterChip(
                            selected = uiState.showDiagramLabels,
                            onClick = onToggleLabels,
                            modifier = Modifier.testTag("toggle_diagram_labels"),
                            label = { Text(stringResource(R.string.anatomy_show_labels)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (uiState.showDiagramLabels) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                    contentDescription = stringResource(R.string.cd_toggle_labels),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }
        }

        // Hero Interactive 3D Studio Surface
        item {
            InteractiveVulva3DCanvas(
                parts = uiState.currentViewParts,
                selectedPartId = uiState.selectedPart?.id ?: "",
                showLabels = uiState.showDiagramLabels,
                hapticsEnabled = uiState.hapticsEnabled,
                holdOpen = uiState.holdVulvaOpen,
                resetTrigger = uiState.vulvaResetTrigger,
                toneIndex = uiState.vulvaToneIndex,
                onSelectPart = onSelectPart,
                onSelectTone = onSelectVulvaTone,
                maxViewportHeight = responsiveViewportHeight,
                showExtraBetaOptions = uiState.showExtraBetaOptions,
                showAdvancedRenderingOptions = uiState.showAdvancedRenderingOptions,
                sessionState = blossomViewportState,
                freeMovementAlpha = uiState.freeMovementAlphaEnabled,
                poseByDragging = uiState.poseByDraggingEnabled,
                naturalMovement = uiState.naturalMovementEnabled,
                firmMuscles = uiState.firmMusclesEnabled,
                talkAlphaEnabled = uiState.talkToBlossomAlphaEnabled,
                talkVoiceEnabled = uiState.talkToBlossomVoiceEnabled,
                talkLlmProvider = uiState.talkLlmProvider,
                openAiKeyStatus = uiState.openAiKeyStatus,
                talkState = uiState.talkState,
                onSendTalkMessage = onSendTalkMessage,
                onRetryTalkMessage = onRetryTalkMessage,
                onDismissTalkBubble = onDismissTalkBubble,
                onToggleTalkVoice = onToggleTalkVoice,
                onSetTalkListening = onSetTalkListening,
                onSetTalkSpeaking = onSetTalkSpeaking,
                onShowTalkNotice = onShowTalkNotice
            )
        }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
// AI Studio sync refresh 2026-12-22
