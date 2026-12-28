package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AssistantUiState
import com.example.model.AttachedAssistantNote
import com.example.model.AttachedNoteKind
import com.example.model.VoiceAvatarState
import com.example.ui.theme.AuroraTeal
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EmeraldLuxe
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.PearlWhite
import com.example.ui.theme.RoseCrimson
import com.example.ui.theme.SilverMist
import com.example.ui.theme.VelvetAbyss
import kotlin.math.roundToInt

/**
 * Global floating, draggable Female AI Voice Avatar Assistant available across every tab
 * (Notice, MCQ Quiz, AI Poster, Gallery Media, and Check Details).
 */
@Composable
fun FloatingVoiceAssistantOverlay(
    state: AssistantUiState,
    onTogglePanel: () -> Unit,
    onClosePanel: () -> Unit,
    onToggleVoice: (Boolean) -> Unit,
    onMicClick: () -> Unit,
    onStopSpeakingClick: () -> Unit,
    onAttachNotesClick: () -> Unit,
    onRemoveAttachedNote: () -> Unit,
    onSubmitTextCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val fabSizePx = with(density) { 64.dp.toPx() }
        val marginPx = with(density) { 16.dp.toPx() }

        // Default position: bottom-end corner above gesture inset
        var offsetX by remember(maxWidthPx) {
            mutableFloatStateOf((maxWidthPx - fabSizePx - marginPx).coerceAtLeast(marginPx))
        }
        var offsetY by remember(maxHeightPx) {
            mutableFloatStateOf((maxHeightPx - fabSizePx - with(density) { 36.dp.toPx() }).coerceAtLeast(marginPx))
        }

        // Dim scrim when expanded so the compact assistant panel pops cleanly
        AnimatedVisibility(
            visible = state.isPanelOpen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(onClick = onClosePanel)
            )
        }

        // Draggable Floating Female AI Avatar Button
        if (!state.isPanelOpen) {
            DraggableAvatarFab(
                avatarState = state.avatarState,
                isVoiceEnabled = state.isVoiceEnabled,
                onClick = onTogglePanel,
                modifier = Modifier
                    .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                    .pointerInput(maxWidthPx, maxHeightPx) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            offsetX = (offsetX + dragAmount.x).coerceIn(
                                marginPx,
                                (maxWidthPx - fabSizePx - marginPx).coerceAtLeast(marginPx)
                            )
                            offsetY = (offsetY + dragAmount.y).coerceIn(
                                with(density) { 72.dp.toPx() },
                                (maxHeightPx - fabSizePx - marginPx).coerceAtLeast(marginPx)
                            )
                        }
                    }
                    .testTag("floating_ai_avatar_button")
            )
        }

        // Expanded Compact Voice Avatar Panel anchored cleanly at bottom-end / bottom-center
        AnimatedVisibility(
            visible = state.isPanelOpen,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            VoiceAssistantPanel(
                state = state,
                onClosePanel = onClosePanel,
                onToggleVoice = onToggleVoice,
                onMicClick = onMicClick,
                onStopSpeakingClick = onStopSpeakingClick,
                onAttachNotesClick = onAttachNotesClick,
                onRemoveAttachedNote = onRemoveAttachedNote,
                onSubmitTextCommand = onSubmitTextCommand
            )
        }
    }
}

@Composable
private fun DraggableAvatarFab(
    avatarState: VoiceAvatarState,
    isVoiceEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "fab_pulse")
    val pulseScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (avatarState == VoiceAvatarState.IDLE) 1.07f else 1.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (avatarState == VoiceAvatarState.LISTENING) 650 else 1600,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fab_scale"
    )
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_voice_avatar_1798171813052)
    } else null

    val ringColor = when (avatarState) {
        VoiceAvatarState.LISTENING -> RoseCrimson
        VoiceAvatarState.THINKING -> ChampagneGold
        VoiceAvatarState.SPEAKING -> AuroraTeal
        VoiceAvatarState.IDLE -> if (isVoiceEnabled) GoldShimmer else MaterialTheme.colorScheme.primary
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(64.dp)
    ) {
        // Subtle animated glow ring
        Box(
            modifier = Modifier
                .size(62.dp)
                .scale(pulseScale)
                .clip(CircleShape)
                .background(ringColor.copy(alpha = 0.25f))
        )
        Surface(
            shape = CircleShape,
            shadowElevation = 10.dp,
            border = BorderStroke(2.dp, ringColor),
            color = VelvetAbyss,
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
        ) {
            AsyncImage(
                model = R.drawable.img_voice_avatar_1798171813052,
                contentDescription = "Open Female AI Voice Assistant",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        // Corner active dot
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(3.dp)
                .size(14.dp)
                .clip(CircleShape)
                .background(if (isVoiceEnabled) EmeraldLuxe else SilverMist)
                .border(2.dp, PearlWhite, CircleShape)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceAssistantPanel(
    state: AssistantUiState,
    onClosePanel: () -> Unit,
    onToggleVoice: (Boolean) -> Unit,
    onMicClick: () -> Unit,
    onStopSpeakingClick: () -> Unit,
    onAttachNotesClick: () -> Unit,
    onRemoveAttachedNote: () -> Unit,
    onSubmitTextCommand: (String) -> Unit
) {
    var textCommand by remember { mutableStateOf("") }

    ElevatedCard(
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 10.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .testTag("ai_avatar_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar: Title + Voice ON/OFF toggle + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Voice Assistant",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append(state.avatarState.statusLabel)
                            if (state.voiceLocaleUsed.isNotBlank()) {
                                append(" • ${state.voiceLocaleUsed}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when (state.avatarState) {
                            VoiceAvatarState.LISTENING -> MaterialTheme.colorScheme.error
                            VoiceAvatarState.THINKING -> MaterialTheme.colorScheme.secondary
                            VoiceAvatarState.SPEAKING -> MaterialTheme.colorScheme.primary
                            VoiceAvatarState.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (state.isVoiceEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                        contentDescription = null,
                        tint = if (state.isVoiceEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Switch(
                        checked = state.isVoiceEnabled,
                        onCheckedChange = onToggleVoice,
                        modifier = Modifier.testTag("avatar_voice_toggle")
                    )
                    IconButton(
                        onClick = onClosePanel,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_avatar_panel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Minimize voice assistant"
                        )
                    }
                }
            }

            // Animated Stylized Female Avatar Stage
            AnimatedFemaleAvatarStage(
                avatarState = state.avatarState,
                onStopSpeaking = onStopSpeakingClick
            )

            // Live Transcript Bubbles
            if (state.partialTranscript.isNotBlank() || state.userTranscript.isNotBlank()) {
                val displayText = state.partialTranscript.ifBlank { state.userTranscript }
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 4.dp,
                        bottomStart = 16.dp,
                        bottomEnd = 16.dp
                    ),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .align(Alignment.End)
                ) {
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (state.assistantReply.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 4.dp,
                        topEnd = 16.dp,
                        bottomStart = 16.dp,
                        bottomEnd = 16.dp
                    ),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .align(Alignment.Start)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = state.assistantReply,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // Inline mic/permission/status notice
            val bannerText = state.errorMessage ?: state.statusNotice
            if (!bannerText.isNullOrBlank()) {
                val isError = state.errorMessage != null
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            // Attached Notes Chip
            if (state.attachedNote != null) {
                AttachedNoteChip(
                    note = state.attachedNote,
                    onRemove = onRemoveAttachedNote
                )
            }

            // Quick Attach Notes + Mic Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onAttachNotesClick,
                    enabled = !state.isLoadingNote && !state.isProcessingCommand,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("avatar_attach_notes_button")
                ) {
                    if (state.isLoadingNote) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Loading…", maxLines = 1)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = "Attach notes",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.attachedNote == null) "Attach Notes (Img/Text/PDF)" else "Change Notes",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                val isListening = state.avatarState == VoiceAvatarState.LISTENING
                FilledIconButton(
                    onClick = onMicClick,
                    enabled = !state.isProcessingCommand,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isListening) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    ),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("avatar_mic_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Speak command in Hindi or Hinglish"
                    )
                }
            }

            // Text Command Fallback Input
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = textCommand,
                    onValueChange = { textCommand = it },
                    enabled = !state.isProcessingCommand,
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "Type Hinglish/English command…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (textCommand.isNotBlank() && !state.isProcessingCommand) {
                                onSubmitTextCommand(textCommand)
                                textCommand = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("avatar_text_command_input")
                )
                FilledIconButton(
                    onClick = {
                        if (textCommand.isNotBlank() && !state.isProcessingCommand) {
                            onSubmitTextCommand(textCommand)
                            textCommand = ""
                        }
                    },
                    enabled = textCommand.isNotBlank() && !state.isProcessingCommand,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("avatar_send_command_button")
                ) {
                    if (state.isProcessingCommand) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send command"
                        )
                    }
                }
            }

            // Quick example command chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val samples = listOf(
                    "Isme se 5 important objective questions number wise shaam 6 baje schedule karo",
                    "Kal subah 9 baje exam notice draft karo"
                )
                samples.forEach { sample ->
                    AssistChip(
                        onClick = { textCommand = sample },
                        label = {
                            Text(
                                text = sample,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedFemaleAvatarStage(
    avatarState: VoiceAvatarState,
    onStopSpeaking: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "avatar_stage")
    val ringScale by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "listening_ring"
    )
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "thinking_spin"
    )
    val wave1 by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(340), RepeatMode.Reverse), "w1")
    val wave2 by transition.animateFloat(0.95f, 0.3f, infiniteRepeatable(tween(260), RepeatMode.Reverse), "w2")
    val wave3 by transition.animateFloat(0.4f, 1f, infiniteRepeatable(tween(420), RepeatMode.Reverse), "w3")
    val wave4 by transition.animateFloat(0.85f, 0.2f, infiniteRepeatable(tween(300), RepeatMode.Reverse), "w4")

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_voice_avatar_1798171813052)
    } else null

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = VelvetAbyss,
        border = premiumGlassBorder(accentGold = true),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(84.dp)
            ) {
                when (avatarState) {
                    VoiceAvatarState.LISTENING -> {
                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .scale(ringScale)
                                .clip(CircleShape)
                                .background(RoseCrimson.copy(alpha = 0.28f))
                        )
                    }
                    VoiceAvatarState.THINKING -> {
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .rotate(rotation)
                                .clip(CircleShape)
                                .border(
                                    width = 3.dp,
                                    brush = Brush.sweepGradient(
                                        listOf(AuroraTeal, GoldShimmer, Color.Transparent)
                                    ),
                                    shape = CircleShape
                                )
                        )
                    }
                    VoiceAvatarState.SPEAKING -> {
                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .scale(ringScale * 0.96f)
                                .clip(CircleShape)
                                .background(AuroraTeal.copy(alpha = 0.26f))
                        )
                    }
                    VoiceAvatarState.IDLE -> {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, ChampagneGold.copy(alpha = 0.45f), CircleShape)
                        )
                    }
                }

                AsyncImage(
                    model = R.drawable.img_voice_avatar_1798171813052,
                    contentDescription = "Future Vision AI Voice Avatar",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(70.dp)
                        .clip(CircleShape)
                        .border(2.dp, GoldShimmer, CircleShape)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Ananya • AI Study Assistant",
                    style = MaterialTheme.typography.titleSmall,
                    color = PearlWhite
                )
                Text(
                    text = when (avatarState) {
                        VoiceAvatarState.IDLE -> "Voice toggle ON karke Hindi ya Hinglish me boliye."
                        VoiceAvatarState.LISTENING -> "Sun rahi hoon Piyush sir… apna command boliye."
                        VoiceAvatarState.THINKING -> "Notes & schedule samajh rahi hoon…"
                        VoiceAvatarState.SPEAKING -> "Bol rahi hoon…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverMist
                )

                // Voice wave bar animation synced to SPEAKING / LISTENING / THINKING
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.height(22.dp)
                ) {
                    if (avatarState == VoiceAvatarState.SPEAKING || avatarState == VoiceAvatarState.LISTENING) {
                        val barColor = if (avatarState == VoiceAvatarState.LISTENING) RoseCrimson else AuroraTeal
                        listOf(wave1, wave2, wave3, wave4, wave2).forEach { factor ->
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height((6 + (factor * 14)).dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(barColor)
                            )
                        }
                        if (avatarState == VoiceAvatarState.SPEAKING) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable(onClick = onStopSpeaking)
                                    .testTag("avatar_stop_speaking_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = "Stop speaking",
                                        tint = PearlWhite,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text("Stop", style = MaterialTheme.typography.labelSmall, color = PearlWhite)
                                }
                            }
                        }
                    } else if (avatarState == VoiceAvatarState.THINKING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = GoldShimmer
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Processing with Gemini…", style = MaterialTheme.typography.labelSmall, color = GoldShimmer)
                    } else {
                        Text(
                            text = "Hindi • Hinglish • English",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuroraTeal
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachedNoteChip(
    note: AttachedAssistantNote,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = when (note.kind) {
                    AttachedNoteKind.IMAGE -> Icons.Rounded.Image
                    AttachedNoteKind.PDF -> Icons.Rounded.PictureAsPdf
                    AttachedNoteKind.TEXT -> Icons.Rounded.Description
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = note.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${note.kind.label} • ${note.sizeSummary} (RAM only)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove attached note"
                )
            }
        }
    }
}
