package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.ScheduleSend
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import com.example.data.AiContentRepository
import com.example.data.GeminiKeyState
import com.example.data.GeminiKeyStatusInfo
import com.example.data.StudioSettings
import com.example.data.StudioSettingsStore
import com.example.data.TelegramConfig
import com.example.viewmodel.GeminiSpeedCheckState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudioSettingsModalSheet(
    settings: StudioSettings,
    hasPrimaryGeminiKey: Boolean,
    primaryGeminiKeyOrNull: String? = null,
    keyStatuses: Map<String, GeminiKeyStatusInfo> = emptyMap(),
    testingKeyFingerprints: Set<String> = emptySet(),
    speedCheckState: GeminiSpeedCheckState = GeminiSpeedCheckState.Idle,
    onTestKeySpeed: () -> Unit = {},
    onTestSingleKey: (String) -> Unit = {},
    onAddExtraGeminiKey: (String) -> Unit,
    onAddExtraGeminiKeysBulk: (String) -> Unit = onAddExtraGeminiKey,
    onRemoveExtraGeminiKey: (String) -> Unit,
    onSaveProviderSettings: (
        enablePollinationsFallback: Boolean,
        huggingFaceToken: String,
        customTelegramBaseUrl: String,
        schedulerWebhookUrl: String,
        selectedGeminiModel: String,
        customGeminiModelId: String,
        groqApiKey: String,
        openRouterApiKey: String,
        quotaSaverMode: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var bulkKeysInput by remember { mutableStateOf("") }
    var selectedModel by remember(settings.selectedGeminiModel) {
        mutableStateOf(settings.selectedGeminiModel)
    }
    var customModelInput by remember(settings.customGeminiModelId) {
        mutableStateOf(settings.customGeminiModelId)
    }
    var groqKeyInput by remember(settings.groqApiKey) {
        mutableStateOf(settings.groqApiKey)
    }
    var openRouterKeyInput by remember(settings.openRouterApiKey) {
        mutableStateOf(settings.openRouterApiKey)
    }
    var quotaSaver by remember(settings.quotaSaverMode) {
        mutableStateOf(settings.quotaSaverMode)
    }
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

    val pendingParsedKeys = remember(bulkKeysInput) {
        StudioSettingsStore.parseBulkKeys(bulkKeysInput)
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
                        text = buildString {
                            append("Today's posters: ${settings.todayPosterCount()}")
                            if (settings.lastAiProviderBadge.isNotBlank()) {
                                append(" • AI: ${settings.lastAiProviderBadge}")
                            }
                            if (settings.lastPosterProviderLabel.isNotBlank()) {
                                append(" • Poster: ${settings.lastPosterProviderLabel}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            HorizontalDivider()

            // 1. Gemini API Key Pool Manager (masked + live status + per-key test + bulk add)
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
                Text("Gemini API Key Pool (Auto-Rotation)", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "Auto-rotates immediately on HTTP 429 / RESOURCE_EXHAUSTED / limit: 20 with cooldown tracking.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Primary Key Row
            if (hasPrimaryGeminiKey) {
                val primaryFp = primaryGeminiKeyOrNull?.let { AiContentRepository.keyFingerprint(it) }
                val primaryStatus = primaryFp?.let { keyStatuses[it] } ?: GeminiKeyStatusInfo(GeminiKeyState.ACTIVE)
                val isTestingPrimary = primaryFp != null && primaryFp in testingKeyFingerprints
                KeyPoolItemRow(
                    label = "Gemini #1 (Primary)",
                    maskedKey = primaryGeminiKeyOrNull?.let { StudioSettingsStore.maskKey(it) } ?: "Secrets Key",
                    status = primaryStatus,
                    isTesting = isTestingPrimary,
                    onTest = { primaryGeminiKeyOrNull?.let(onTestSingleKey) },
                    onRemove = null
                )
            } else {
                Text(
                    text = "No primary GEMINI_API_KEY in Secrets — add one or more Gemini keys below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Backup Keys List
            settings.extraGeminiKeys.forEachIndexed { idx, key ->
                val fp = AiContentRepository.keyFingerprint(key)
                val status = keyStatuses[fp] ?: GeminiKeyStatusInfo(GeminiKeyState.ACTIVE)
                val keyNumber = if (hasPrimaryGeminiKey) idx + 2 else idx + 1
                KeyPoolItemRow(
                    label = "Gemini #$keyNumber (Backup)",
                    maskedKey = StudioSettingsStore.maskKey(key),
                    status = status,
                    isTesting = fp in testingKeyFingerprints,
                    onTest = { onTestSingleKey(key) },
                    onRemove = { onRemoveExtraGeminiKey(key) }
                )
            }

            // Test Pool Speed Button + Status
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
                    Text("Test Pool Speed", maxLines = 1)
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
                                    text = "${speedCheckState.providerBadge} • ${speedCheckState.latencyMs} ms",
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

            // Bulk Add Gemini Keys (one per line or single)
            OutlinedTextField(
                value = bulkKeysInput,
                onValueChange = { bulkKeysInput = it },
                minLines = 2,
                maxLines = 4,
                label = { Text("Add Gemini Key(s) — one per line") },
                placeholder = { Text("AIza... (paste 1 or multiple keys)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_add_gemini_key_input")
            )
            Button(
                onClick = {
                    if (pendingParsedKeys.isNotEmpty()) {
                        onAddExtraGeminiKeysBulk(bulkKeysInput)
                        bulkKeysInput = ""
                    }
                },
                enabled = pendingParsedKeys.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_add_gemini_key_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    if (pendingParsedKeys.size > 1) "Add ${pendingParsedKeys.size} Keys to Pool"
                    else "Add Key to Pool"
                )
            }

            HorizontalDivider()

            // 2. Model Selector + Custom Model ID
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text("Gemini Model Selector", style = MaterialTheme.typography.titleMedium)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiContentRepository.AVAILABLE_GEMINI_MODELS.forEach { option ->
                    FilterChip(
                        selected = customModelInput.isBlank() && selectedModel == option.modelId,
                        onClick = {
                            selectedModel = option.modelId
                            customModelInput = ""
                        },
                        label = { Text(option.label, maxLines = 1) },
                        modifier = Modifier.testTag("model_chip_${option.modelId}")
                    )
                }
            }
            OutlinedTextField(
                value = customModelInput,
                onValueChange = { customModelInput = it },
                singleLine = true,
                label = { Text("Custom Model ID (Optional)") },
                placeholder = { Text("e.g., gemini-3.5-flash-lite") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_custom_model_input")
            )

            HorizontalDivider()

            // 3. Quota Saver Mode vs Turbo Mode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = if (quotaSaver) "Quota Saver Mode (ON)" else "Turbo Mode (ON)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (quotaSaver) {
                                "Packs 6 photos/call sequentially (concurrency = 1) to protect limit: 20 daily quota."
                            } else {
                                "3 parallel batches for higher-quota keys (faster, uses more requests)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = quotaSaver,
                    onCheckedChange = { quotaSaver = it },
                    modifier = Modifier.testTag("settings_quota_saver_switch")
                )
            }

            HorizontalDivider()

            // 4. Secondary Free Text Fallback Providers (Groq Free + OpenRouter Free)
            Text("Secondary Free Text Fallbacks", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Automatically activates if all Gemini keys are in cooldown (Groq → OpenRouter) for Notice & MCQ generation.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = groqKeyInput,
                onValueChange = { groqKeyInput = it },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text("Groq API Key (Free fast text fallback)") },
                placeholder = {
                    Text(if (settings.groqApiKey.isNotBlank()) StudioSettingsStore.maskKey(settings.groqApiKey) else "gsk_...")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_groq_key_input")
            )
            OutlinedTextField(
                value = openRouterKeyInput,
                onValueChange = { openRouterKeyInput = it },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text("OpenRouter API Key (:free model fallback)") },
                placeholder = {
                    Text(if (settings.openRouterApiKey.isNotBlank()) StudioSettingsStore.maskKey(settings.openRouterApiKey) else "sk-or-...")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_openrouter_key_input")
            )

            HorizontalDivider()

            // 5. Secondary Free / BYOK Image Providers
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

            // 6. Custom / Local Telegram Bot API Server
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

            // 7. Optional Backend / Cron Webhook URL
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
                            webhookUrlInput,
                            selectedModel,
                            customModelInput,
                            groqKeyInput,
                            openRouterKeyInput,
                            quotaSaver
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

@Composable
private fun KeyPoolItemRow(
    label: String,
    maskedKey: String,
    status: GeminiKeyStatusInfo,
    isTesting: Boolean,
    onTest: () -> Unit,
    onRemove: (() -> Unit)?
) {
    val badgeBg = when (status.state) {
        GeminiKeyState.ACTIVE -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
        GeminiKeyState.COOLDOWN -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
        GeminiKeyState.INVALID -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
    }
    val badgeFg = when (status.state) {
        GeminiKeyState.ACTIVE -> MaterialTheme.colorScheme.onTertiaryContainer
        GeminiKeyState.COOLDOWN -> MaterialTheme.colorScheme.onSecondaryContainer
        GeminiKeyState.INVALID -> MaterialTheme.colorScheme.onErrorContainer
    }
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
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "$label • $maskedKey",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg,
                    contentColor = badgeFg
                ) {
                    Text(
                        text = if (isTesting) "Testing…" else status.formatBadge(),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            TextButton(
                onClick = onTest,
                enabled = !isTesting,
                modifier = Modifier.height(48.dp)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Text("Test")
                }
            }
            if (onRemove != null) {
                IconButton(
                    onClick = onRemove,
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
}
