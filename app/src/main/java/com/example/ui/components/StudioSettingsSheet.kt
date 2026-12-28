package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.ScheduleSend
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.StudioSettings
import com.example.data.StudioSettingsStore
import com.example.data.TelegramConfig
import com.example.viewmodel.GeminiSpeedCheckState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioSettingsModalSheet(
    settings: StudioSettings,
    hasPrimaryGeminiKey: Boolean,
    speedCheckState: GeminiSpeedCheckState = GeminiSpeedCheckState.Idle,
    onTestKeySpeed: () -> Unit = {},
    onAddExtraGeminiKey: (String) -> Unit,
    onRemoveExtraGeminiKey: (String) -> Unit,
    onSaveProviderSettings: (
        enablePollinationsFallback: Boolean,
        huggingFaceToken: String,
        customTelegramBaseUrl: String,
        schedulerWebhookUrl: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var newGeminiKey by remember { mutableStateOf("") }
    var enablePollinations by remember(settings.enablePollinationsFallback) {
        mutableStateOf(settings.enablePollinationsFallback)
    }
    var hfTokenInput by remember(settings.huggingFaceToken) {
        mutableStateOf(settings.huggingFaceToken)
    }
    var customBaseUrlInput by remember(settings.customTelegramBaseUrl) {
        mutableStateOf(settings.customTelegramBaseUrl)
    }
    var webhookUrlInput by remember(settings.schedulerWebhookUrl) {
        mutableStateOf(settings.schedulerWebhookUrl)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text("Studio Settings & Fallbacks", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Today's posters generated: ${settings.todayPosterCount()}" +
                            if (settings.lastPosterProviderLabel.isNotBlank()) " • Last: ${settings.lastPosterProviderLabel}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            HorizontalDivider()

            // 1. Gemini API Key Pool (masked)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text("Gemini API Key Pool (Primary First)", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "Primary key from Secrets: " +
                    (if (hasPrimaryGeminiKey) "Ready (masked)" else "Missing") +
                    ". Updated key is tried first with automatic health-cache failover across backup keys.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTestKeySpeed,
                    enabled = speedCheckState !is GeminiSpeedCheckState.Checking,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("settings_test_gemini_speed_button")
                ) {
                    if (speedCheckState is GeminiSpeedCheckState.Checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Test Gemini API key speed",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test Key Speed", maxLines = 1)
                }
                when (speedCheckState) {
                    is GeminiSpeedCheckState.Verified -> {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${speedCheckState.latencyMs} ms • ${speedCheckState.modelUsed}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                    is GeminiSpeedCheckState.Failed -> {
                        Text(
                            text = speedCheckState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    else -> Unit
                }
            }

            settings.extraGeminiKeys.forEachIndexed { idx, key ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Backup Key #${idx + 1}: ${StudioSettingsStore.maskKey(key)}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        IconButton(
                            onClick = { onRemoveExtraGeminiKey(key) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove backup key"
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newGeminiKey,
                    onValueChange = { newGeminiKey = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("Add extra Gemini key") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_add_gemini_key_input")
                )
                Button(
                    onClick = {
                        if (newGeminiKey.isNotBlank()) {
                            onAddExtraGeminiKey(newGeminiKey)
                            newGeminiKey = ""
                        }
                    },
                    enabled = newGeminiKey.trim().length >= 20,
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("settings_add_gemini_key_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }

            HorizontalDivider()

            // 2. Secondary Free / BYOK Image Providers
            Text("Secondary Image Fallback Chain", style = MaterialTheme.typography.titleMedium)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pollinations Free Fallback", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Automatically generates free posters if Gemini quota hits limit: 0.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = enablePollinations,
                    onCheckedChange = { enablePollinations = it },
                    modifier = Modifier.testTag("settings_pollinations_switch")
                )
            }

            OutlinedTextField(
                value = hfTokenInput,
                onValueChange = { hfTokenInput = it },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text("Optional Hugging Face Token (FLUX.1 fallback)") },
                placeholder = { Text(if (settings.huggingFaceToken.isNotBlank()) StudioSettingsStore.maskKey(settings.huggingFaceToken) else "hf_...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_hf_token_input")
            )

            HorizontalDivider()

            // 3. Custom / Local Telegram Bot API Server
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Storage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text("Telegram Bot API Base URL", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "Standard cloud api.telegram.org allows up to 50 MB uploads (10 MB for sendPhoto). Point to a Local Bot API server for videos up to 300 MB.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = customBaseUrlInput,
                onValueChange = { customBaseUrlInput = it },
                singleLine = true,
                label = { Text("Bot API Base URL") },
                placeholder = { Text(TelegramConfig.DEFAULT_API_HOST) },
                trailingIcon = {
                    IconButton(
                        onClick = { customBaseUrlInput = TelegramConfig.DEFAULT_API_HOST },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Restore,
                            contentDescription = "Reset to default Telegram API URL"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_custom_tg_url_input")
            )

            HorizontalDivider()

            // 4. Optional Backend / Cron Webhook URL
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ScheduleSend,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text("Scheduler Webhook URL (Optional)", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "Connect a backend/cron worker endpoint so scheduled jobs also run when the app is closed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = webhookUrlInput,
                onValueChange = { webhookUrlInput = it },
                singleLine = true,
                label = { Text("Backend / Cron Webhook Endpoint") },
                placeholder = { Text("https://your-worker.example.com/schedule") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_webhook_url_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Close")
                }
                Button(
                    onClick = {
                        onSaveProviderSettings(
                            enablePollinations,
                            hfTokenInput,
                            customBaseUrlInput,
                            webhookUrlInput
                        )
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                        .testTag("settings_save_button")
                ) {
                    Text("Save Settings")
                }
            }
        }
    }
}
