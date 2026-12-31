package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.ai.BlossomLlmProvider
import com.example.data.ai.OpenAiKeyStatus
import com.example.data.model.AudienceMode
import com.example.ui.viewmodel.AtlasUiState
import com.example.ui.viewmodel.OpenAiConnectionTestState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: AtlasUiState,
    onSetShowExtraBetaOptions: (Boolean) -> Unit,
    onSetShowAdvancedRenderingOptions: (Boolean) -> Unit = {},
    onSetTalkToBlossomAlphaEnabled: (Boolean) -> Unit = {},
    onSetFreeMovementAlphaEnabled: (Boolean) -> Unit = {},
    onSetPoseByDraggingEnabled: (Boolean) -> Unit = {},
    onSetNaturalMovementEnabled: (Boolean) -> Unit = {},
    onSetFirmMusclesEnabled: (Boolean) -> Unit = {},
    onSetTalkLlmProvider: (BlossomLlmProvider) -> Unit = {},
    onSaveOpenAiApiKey: (String) -> Boolean = { false },
    onRemoveOpenAiApiKey: () -> Unit = {},
    onTestOpenAiConnection: () -> Unit = {},
    onToggleHaptics: () -> Unit,
    onAudienceModeChange: (AudienceMode) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Editorial Screen Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Section 1: 3D Studio & Beta Lab Controls
        item {
            SettingsSectionCard(
                heading = stringResource(R.string.settings_studio_heading),
                icon = Icons.Filled.Tune
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            role = Role.Checkbox,
                            onClick = { onSetShowExtraBetaOptions(!uiState.showExtraBetaOptions) }
                        )
                        .testTag("checkbox_show_extra_beta_options")
                        .semantics {
                            contentDescription = "Show Extra Beta Options, " +
                                if (uiState.showExtraBetaOptions) "checked" else "unchecked"
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Checkbox(
                        checked = uiState.showExtraBetaOptions,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.primary,
                            checkmarkColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_show_extra_beta_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_show_extra_beta_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            role = Role.Checkbox,
                            onClick = {
                                onSetShowAdvancedRenderingOptions(!uiState.showAdvancedRenderingOptions)
                            }
                        )
                        .testTag("checkbox_show_advanced_rendering_options")
                        .semantics {
                            contentDescription = "Show Advanced Rendering Options, " +
                                if (uiState.showAdvancedRenderingOptions) "checked" else "unchecked"
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Checkbox(
                        checked = uiState.showAdvancedRenderingOptions,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.primary,
                            checkmarkColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_show_advanced_rendering_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_show_advanced_rendering_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            role = Role.Switch,
                            onClick = { onSetPoseByDraggingEnabled(!uiState.poseByDraggingEnabled) }
                        )
                        .testTag("settings_toggle_pose_by_dragging")
                        .semantics {
                            contentDescription = "Pose by dragging, " +
                                if (uiState.poseByDraggingEnabled) "enabled" else "disabled"
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_pose_by_dragging_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_pose_by_dragging_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.poseByDraggingEnabled,
                        onCheckedChange = null,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }

        // Section 1B: Alpha Lab (Opt-In Experimental Features)
        item {
            SettingsSectionCard(
                heading = stringResource(R.string.settings_alpha_heading),
                icon = Icons.Filled.AutoAwesome
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            role = Role.Switch,
                            onClick = { onSetFreeMovementAlphaEnabled(!uiState.freeMovementAlphaEnabled) }
                        )
                        .testTag("settings_toggle_free_movement_alpha")
                        .semantics {
                            contentDescription = "Free movement Alpha, " +
                                if (uiState.freeMovementAlphaEnabled) "enabled" else "disabled"
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_free_movement_alpha_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "ALPHA",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_free_movement_alpha_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.freeMovementAlphaEnabled,
                        onCheckedChange = null,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            role = Role.Switch,
                            onClick = { onSetNaturalMovementEnabled(!uiState.naturalMovementEnabled) }
                        )
                        .testTag("settings_toggle_natural_movement")
                        .semantics {
                            contentDescription = "Natural movement Alpha, " +
                                if (uiState.naturalMovementEnabled) "enabled" else "disabled"
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_natural_movement_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "ALPHA",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_natural_movement_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.naturalMovementEnabled,
                        onCheckedChange = null,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            role = Role.Switch,
                            onClick = { onSetFirmMusclesEnabled(!uiState.firmMusclesEnabled) }
                        )
                        .testTag("settings_toggle_firm_muscles")
                        .semantics {
                            contentDescription = "Muscles that firm Alpha, " +
                                if (uiState.firmMusclesEnabled) "enabled" else "disabled"
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_firm_muscles_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "ALPHA",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_firm_muscles_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.firmMusclesEnabled,
                        onCheckedChange = null,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            role = Role.Switch,
                            onClick = { onSetTalkToBlossomAlphaEnabled(!uiState.talkToBlossomAlphaEnabled) }
                        )
                        .testTag("settings_toggle_talk_to_blossom_alpha")
                        .semantics {
                            contentDescription = "Talk to Blossom Alpha, " +
                                if (uiState.talkToBlossomAlphaEnabled) "enabled" else "disabled"
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_talk_alpha_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "ALPHA",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_talk_alpha_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.talkToBlossomAlphaEnabled,
                        onCheckedChange = null,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                LlmProviderSelectorBlock(
                    selectedProvider = uiState.talkLlmProvider,
                    onSelectProvider = onSetTalkLlmProvider
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                when (uiState.talkLlmProvider) {
                    BlossomLlmProvider.OPENAI -> {
                        OpenAiApiKeySettingsBlock(
                            keyStatus = uiState.openAiKeyStatus,
                            keyFeedback = uiState.openAiKeyFeedback,
                            connectionTestState = uiState.openAiConnectionTestState,
                            onSaveKey = onSaveOpenAiApiKey,
                            onRemoveKey = onRemoveOpenAiApiKey,
                            onTestConnection = onTestOpenAiConnection
                        )
                    }

                    BlossomLlmProvider.GEMINI -> {
                        GeminiBuiltInSettingsBlock(
                            connectionTestState = uiState.openAiConnectionTestState,
                            onTestConnection = onTestOpenAiConnection
                        )
                    }
                }
            }
        }

        // Section 2: Sensory & Reading Preferences
        item {
            SettingsSectionCard(
                heading = stringResource(R.string.settings_preferences_heading),
                icon = Icons.Filled.Vibration
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            role = Role.Switch,
                            onClick = onToggleHaptics
                        )
                        .testTag("settings_toggle_haptics")
                        .semantics {
                            contentDescription = "Tactile Haptics, " +
                                if (uiState.hapticsEnabled) "enabled" else "disabled"
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_haptics_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_haptics_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.hapticsEnabled,
                        onCheckedChange = null
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.settings_audience_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_audience_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AudienceMode.entries.forEach { mode ->
                            val selected = uiState.audienceMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onAudienceModeChange(mode) },
                                modifier = Modifier.testTag("settings_audience_${mode.name.lowercase()}"),
                                label = {
                                    Text(
                                        text = mode.label,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                    Text(
                        text = uiState.audienceMode.tagline,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Section 3: About
        item {
            SettingsSectionCard(
                heading = stringResource(R.string.settings_about_heading),
                icon = Icons.Filled.Info
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SettingsSectionCard(
    heading: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = heading,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenAiApiKeySettingsBlock(
    keyStatus: OpenAiKeyStatus,
    keyFeedback: String?,
    connectionTestState: OpenAiConnectionTestState,
    onSaveKey: (String) -> Boolean,
    onRemoveKey: () -> Unit,
    onTestConnection: () -> Unit
) {
    // Non-saveable transient state: never persisted into SavedInstanceState or UiState.
    var transientKeyDraft by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val inputDesc = stringResource(R.string.cd_openai_key_input)
    val isTesting = connectionTestState is OpenAiConnectionTestState.Testing
    val hasSavedKey = keyStatus == OpenAiKeyStatus.SAVED

    fun commitKey() {
        val candidate = transientKeyDraft
        if (candidate.trim().isEmpty()) return
        if (onSaveKey(candidate)) {
            transientKeyDraft = ""
            keyboard?.hide()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("settings_openai_key_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                Icon(
                    imageVector = Icons.Filled.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.settings_openai_key_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            val statusLabel = when (keyStatus) {
                OpenAiKeyStatus.SAVED -> stringResource(R.string.settings_openai_key_status_saved)
                OpenAiKeyStatus.NOT_SET -> stringResource(R.string.settings_openai_key_status_not_set)
                OpenAiKeyStatus.NEEDS_REENTRY -> stringResource(R.string.settings_openai_key_status_reentry)
            }
            val badgeContainer = when (keyStatus) {
                OpenAiKeyStatus.SAVED -> MaterialTheme.colorScheme.primaryContainer
                OpenAiKeyStatus.NOT_SET -> MaterialTheme.colorScheme.surfaceVariant
                OpenAiKeyStatus.NEEDS_REENTRY -> MaterialTheme.colorScheme.errorContainer
            }
            val badgeContent = when (keyStatus) {
                OpenAiKeyStatus.SAVED -> MaterialTheme.colorScheme.onPrimaryContainer
                OpenAiKeyStatus.NOT_SET -> MaterialTheme.colorScheme.onSurfaceVariant
                OpenAiKeyStatus.NEEDS_REENTRY -> MaterialTheme.colorScheme.onErrorContainer
            }
            Surface(
                color = badgeContainer,
                shape = RoundedCornerShape(50),
                modifier = Modifier.testTag("settings_openai_key_status")
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeContent,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        Text(
            text = stringResource(R.string.settings_openai_key_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (keyStatus == OpenAiKeyStatus.NEEDS_REENTRY) {
            Text(
                text = stringResource(R.string.settings_openai_key_reentry_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("settings_openai_key_reentry_notice")
            )
        }

        OutlinedTextField(
            value = transientKeyDraft,
            onValueChange = { transientKeyDraft = it.take(512) },
            placeholder = {
                Text(text = stringResource(R.string.settings_openai_key_placeholder))
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { commitKey() }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_openai_key_input")
                .semantics { contentDescription = inputDesc }
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = ::commitKey,
                enabled = transientKeyDraft.trim().isNotEmpty(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("settings_openai_key_save")
            ) {
                Text(
                    text = stringResource(
                        if (keyStatus == OpenAiKeyStatus.NOT_SET) {
                            R.string.settings_openai_key_save
                        } else {
                            R.string.settings_openai_key_replace
                        }
                    )
                )
            }

            OutlinedButton(
                onClick = {
                    keyboard?.hide()
                    onTestConnection()
                },
                enabled = hasSavedKey && !isTesting,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("settings_openai_key_test")
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.settings_openai_key_testing))
                } else {
                    Text(text = stringResource(R.string.settings_openai_key_test))
                }
            }

            if (keyStatus != OpenAiKeyStatus.NOT_SET) {
                TextButton(
                    onClick = {
                        transientKeyDraft = ""
                        keyboard?.hide()
                        onRemoveKey()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_openai_key_remove")
                ) {
                    Text(
                        text = stringResource(R.string.settings_openai_key_remove),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (!keyFeedback.isNullOrBlank()) {
            Text(
                text = keyFeedback,
                style = MaterialTheme.typography.labelMedium,
                color = if (keyStatus == OpenAiKeyStatus.SAVED) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.testTag("settings_openai_key_feedback")
            )
        }

        when (connectionTestState) {
            OpenAiConnectionTestState.Idle,
            OpenAiConnectionTestState.Testing -> Unit

            is OpenAiConnectionTestState.Success -> {
                val detail = buildString {
                    append(connectionTestState.message)
                    connectionTestState.requestId?.let { append(" (Request ID: $it)") }
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("settings_openai_test_result")
                )
            }

            is OpenAiConnectionTestState.Failure -> {
                val detail = buildString {
                    append(connectionTestState.message)
                    connectionTestState.requestId?.let { append(" [Request ID: $it]") }
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("settings_openai_test_result")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LlmProviderSelectorBlock(
    selectedProvider: BlossomLlmProvider,
    onSelectProvider: (BlossomLlmProvider) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("settings_llm_provider_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.settings_llm_provider_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.settings_llm_provider_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BlossomLlmProvider.entries.forEach { provider ->
                val selected = selectedProvider == provider
                val label = when (provider) {
                    BlossomLlmProvider.OPENAI -> stringResource(R.string.settings_llm_provider_openai)
                    BlossomLlmProvider.GEMINI -> stringResource(R.string.settings_llm_provider_gemini)
                }
                val icon = when (provider) {
                    BlossomLlmProvider.OPENAI -> Icons.Filled.Key
                    BlossomLlmProvider.GEMINI -> Icons.Filled.AutoAwesome
                }
                FilterChip(
                    selected = selected,
                    onClick = { onSelectProvider(provider) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_llm_provider_${provider.wireName}"),
                    leadingIcon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = label,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }
    }
}

@Composable
private fun GeminiBuiltInSettingsBlock(
    connectionTestState: OpenAiConnectionTestState,
    onTestConnection: () -> Unit
) {
    val isTesting = connectionTestState is OpenAiConnectionTestState.Testing

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("settings_gemini_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.settings_gemini_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(50),
                modifier = Modifier.testTag("settings_gemini_status")
            ) {
                Text(
                    text = stringResource(R.string.settings_gemini_status_ready),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        Text(
            text = stringResource(R.string.settings_gemini_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedButton(
            onClick = onTestConnection,
            enabled = !isTesting,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("settings_gemini_test")
        ) {
            if (isTesting) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.settings_openai_key_testing))
            } else {
                Text(text = stringResource(R.string.settings_openai_key_test))
            }
        }

        when (connectionTestState) {
            OpenAiConnectionTestState.Idle,
            OpenAiConnectionTestState.Testing -> Unit

            is OpenAiConnectionTestState.Success -> {
                Text(
                    text = connectionTestState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("settings_openai_test_result")
                )
            }

            is OpenAiConnectionTestState.Failure -> {
                Text(
                    text = connectionTestState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("settings_openai_test_result")
                )
            }
        }
    }
}
// AI Studio sync refresh 2026-12-22
