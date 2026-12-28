package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ManageSearch
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.DiscoveredTelegramGroup
import com.example.model.WorkflowStage
import com.example.ui.theme.AuroraTeal
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EmeraldLuxe
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.PearlWhite
import com.example.ui.theme.SilverMist
import com.example.ui.theme.VelvetAbyss
import com.example.viewmodel.ChannelCheckState
import com.example.viewmodel.GroupDiscoveryState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeroHeaderCard(
    onOpenPolicySheet: () -> Unit,
    onOpenSettingsSheet: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_banner_luxe_1798462295775)
    } else null

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = VelvetAbyss,
        shadowElevation = 10.dp,
        border = premiumGlassBorder(accentGold = true)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(186.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_hero_banner_luxe_1798462295775,
                contentDescription = stringResource(R.string.cd_hero_banner),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                VelvetAbyss.copy(alpha = 0.86f),
                                MidnightNavy.copy(alpha = 0.52f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                VelvetAbyss.copy(alpha = 0.78f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ChampagneGold.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.42f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(GoldShimmer)
                                )
                                Text(
                                    text = "FUTURE VISION • STUDIO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldShimmer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "AI Broadcast Manager",
                            style = MaterialTheme.typography.headlineMedium,
                            color = PearlWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Ephemeral Notice & MCQ Studio",
                            style = MaterialTheme.typography.bodySmall,
                            color = SilverMist
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .clickable(onClick = onOpenSettingsSheet)
                                .testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Open Studio Settings",
                                tint = GoldShimmer,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .clickable(onClick = onOpenPolicySheet)
                                .testTag("policy_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = stringResource(R.string.cd_policy_info),
                                tint = PearlWhite,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HeroPolicyBadge(
                        icon = Icons.Rounded.Memory,
                        label = stringResource(R.string.policy_zero_storage),
                        tint = AuroraTeal
                    )
                    HeroPolicyBadge(
                        icon = Icons.Rounded.Public,
                        label = stringResource(R.string.policy_permanent_tg),
                        tint = ChampagneGold
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroPolicyBadge(
    icon: ImageVector,
    label: String,
    tint: Color
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = VelvetAbyss.copy(alpha = 0.56f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.50f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = PearlWhite
            )
        }
    }
}

@Composable
fun WorkflowStepper(
    stage: WorkflowStage,
    modifier: Modifier = Modifier
) {
    val activeStep = when (stage) {
        is WorkflowStage.Compose, is WorkflowStage.Generating -> 0
        is WorkflowStage.TemporaryPreview -> 1
        is WorkflowStage.AdminApproval -> 2
        is WorkflowStage.Publishing, is WorkflowStage.PublishFailed -> 3
        is WorkflowStage.PublishedAndCleared -> 4
    }
    val labels = listOf("Generate", "Preview", "Approve", "Publish", "Cleared")

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = premiumGlassBorder(accentGold = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                labels.forEachIndexed { index, _ ->
                    val isCompleted = index < activeStep || (index == 4 && activeStep == 4)
                    val isCurrent = index == activeStep && activeStep < 4
                    val circleColor by animateColorAsState(
                        targetValue = when {
                            isCompleted -> EmeraldLuxe
                            isCurrent -> ChampagneGold
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        label = "step_circle"
                    )

                    Box(
                        modifier = Modifier
                            .size(if (isCurrent) 30.dp else 26.dp)
                            .clip(CircleShape)
                            .background(
                                if (isCurrent) ChampagneGold.copy(alpha = 0.18f) else Color.Transparent
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(circleColor)
                                .border(
                                    width = if (isCurrent) 1.5.dp else 1.dp,
                                    color = when {
                                        isCurrent -> GoldShimmer
                                        isCompleted -> EmeraldLuxe
                                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    },
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCompleted) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiary,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }

                    if (index < labels.lastIndex) {
                        val lineActive = index < activeStep
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(2.dp)
                                .padding(horizontal = 4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (lineActive) {
                                        Brush.horizontalGradient(listOf(EmeraldLuxe, ChampagneGold))
                                    } else {
                                        Brush.horizontalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                            )
                                        )
                                    }
                                )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                labels.forEachIndexed { index, title ->
                    val isCompleted = index < activeStep || (index == 4 && activeStep == 4)
                    val isCurrent = index == activeStep && activeStep < 4
                    val textColor = when {
                        isCompleted -> EmeraldLuxe
                        isCurrent -> GoldShimmer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isCurrent || isCompleted) FontWeight.Bold else FontWeight.Normal,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelegramChannelCard(
    isGeminiKeyConfigured: Boolean,
    isBotTokenConfigured: Boolean,
    botTokenValidationError: String? = null,
    targetChatId: String,
    savedGroupName: String,
    onTargetChatIdChange: (String) -> Unit,
    channelCheckState: ChannelCheckState,
    groupDiscoveryState: GroupDiscoveryState,
    onDiscoverGroups: () -> Unit,
    onSelectGroup: (DiscoveredTelegramGroup) -> Unit,
    onVerifyGroup: () -> Unit,
    isCustomBotApiActive: Boolean = false,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = premiumGlassBorder(accentGold = false)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Secrets & Telegram Group Discovery",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SecretStatusPill(
                    label = if (isGeminiKeyConfigured) "Gemini Key Ready" else "Gemini Key Missing",
                    configured = isGeminiKeyConfigured
                )
                SecretStatusPill(
                    label = if (isBotTokenConfigured) "Bot Token Ready" else "Bot Token Missing",
                    configured = isBotTokenConfigured
                )
                if (isCustomBotApiActive) {
                    SecretStatusPill(
                        label = "Custom Bot API Active",
                        configured = true
                    )
                }
            }

            if (!isGeminiKeyConfigured || !isBotTokenConfigured) {
                val missingNames = buildList {
                    if (!isGeminiKeyConfigured) add("GEMINI_API_KEY")
                    if (!isBotTokenConfigured) add("TELEGRAM_BOT_TOKEN")
                }.joinToString(" & ")
                val bannerText = when {
                    !isBotTokenConfigured && !botTokenValidationError.isNullOrBlank() && isGeminiKeyConfigured ->
                        botTokenValidationError
                    !isBotTokenConfigured && !botTokenValidationError.isNullOrBlank() ->
                        "Configure $missingNames in Secrets, then rebuild. ($botTokenValidationError)"
                    else ->
                        "Configure $missingNames in the AI Studio Secrets panel, then rebuild the app."
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (savedGroupName.isNotBlank() && targetChatId.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Selected Group: $savedGroupName",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Saved Chat ID: ${targetChatId.trim()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = targetChatId,
                onValueChange = onTargetChatIdChange,
                enabled = enabled,
                singleLine = true,
                label = { Text("Target Group / Channel Chat ID") },
                placeholder = { Text("-1001234567890 or @group") },
                textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("target_chat_id_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDiscoverGroups,
                    enabled = enabled && groupDiscoveryState !is GroupDiscoveryState.Loading,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("discover_groups_button")
                ) {
                    if (groupDiscoveryState is GroupDiscoveryState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scanning…")
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ManageSearch,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Discover Groups")
                    }
                }

                FilledTonalButton(
                    onClick = onVerifyGroup,
                    enabled = enabled && channelCheckState !is ChannelCheckState.Checking,
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("verify_group_button")
                ) {
                    if (channelCheckState is ChannelCheckState.Checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Verifying…")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = stringResource(R.string.cd_verify_channel),
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Verify Group")
                    }
                }
            }

            AnimatedVisibility(visible = groupDiscoveryState !is GroupDiscoveryState.Idle) {
                when (groupDiscoveryState) {
                    is GroupDiscoveryState.Loaded -> {
                        if (groupDiscoveryState.groups.isEmpty()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "No groups found in recent Telegram updates. Ensure the bot is added to your group (e.g. FV Class 11th) and send a group message or re-add the bot, then tap Discover Groups.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp)
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Discovered Telegram Groups (${groupDiscoveryState.groups.size}) — Tap to select & save Chat ID:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                groupDiscoveryState.groups.forEach { group ->
                                    val isSelected = targetChatId.trim() == group.chatId
                                    DiscoveredGroupItemCard(
                                        group = group,
                                        isSelected = isSelected,
                                        onClick = { onSelectGroup(group) }
                                    )
                                }
                            }
                        }
                    }

                    is GroupDiscoveryState.Failed -> {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = groupDiscoveryState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    else -> Unit
                }
            }

            AnimatedVisibility(visible = channelCheckState !is ChannelCheckState.Idle) {
                when (channelCheckState) {
                    is ChannelCheckState.Verified -> {
                        val title = channelCheckState.status.chatTitle ?: "Target Chat"
                        val botName = channelCheckState.status.botUsername?.let { "@$it" } ?: "Bot"
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Verified via getChat: $title",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                                Text(
                                    text = "Chat ID: ${channelCheckState.status.chatId} • $botName Status: ${channelCheckState.status.membershipStatus}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    is ChannelCheckState.Failed -> {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = channelCheckState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun DiscoveredGroupItemCard(
    group: DiscoveredTelegramGroup,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("discovered_group_${group.chatId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = group.groupName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Chat ID: ${group.chatId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Bot Status: ${group.membershipStatusLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected group",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun SecretStatusPill(
    label: String,
    configured: Boolean
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (configured) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (configured) {
                    Icons.Outlined.Lock
                } else {
                    Icons.Rounded.WarningAmber
                },
                contentDescription = null,
                tint = if (configured) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (configured) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PolicyModalSheet(
    onDismiss: () -> Unit
) {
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
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Governance & Ephemeral Policy",
                    style = MaterialTheme.typography.headlineSmall
                )
            }

            PolicySection(
                icon = Icons.Rounded.Memory,
                title = "Data Storage Policy",
                bullets = listOf(
                    "Unpublished AI notices and MCQ drafts exist only in temporary RAM during preview and admin approval.",
                    "Drafts are wiped immediately after verified Telegram publishing or admin rejection.",
                    "Published quiz poll metadata and synced student answers are stored locally on-device for Check Details (no Firebase required).",
                    "You can delete local quiz tracking records anytime without affecting Telegram messages."
                )
            )

            HorizontalDivider()

            PolicySection(
                icon = Icons.Rounded.Public,
                title = "Telegram Permanent Message Policy",
                bullets = listOf(
                    "Approved notices and quiz polls remain permanently in your Telegram group.",
                    "This app never calls deleteMessage, deleteMessages, or edit APIs, and never sets poll expiration timers.",
                    "Clearing temporary app memory never affects already-published Telegram posts."
                )
            )

            HorizontalDivider()

            PolicySection(
                icon = Icons.Outlined.VerifiedUser,
                title = "Security & Privacy",
                bullets = listOf(
                    "GEMINI_API_KEY and TELEGRAM_BOT_TOKEN are stored via AI Studio Secrets and redacted from error messages.",
                    "AI notice bodies and quiz questions are never written to system logs."
                )
            )
        }
    }
}

@Composable
private fun PolicySection(
    icon: ImageVector,
    title: String,
    bullets: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium
            )
        }
        bullets.forEach { line ->
            Row(
                modifier = Modifier.padding(start = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
