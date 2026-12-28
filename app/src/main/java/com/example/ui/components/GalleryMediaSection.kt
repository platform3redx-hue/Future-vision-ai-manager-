package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.GalleryMediaDraft
import com.example.model.GalleryMediaKind
import com.example.model.GalleryPhotoSendMode
import com.example.model.NoticeDraft
import com.example.model.PosterErrorInfo
import com.example.model.PosterImageModel
import com.example.model.SelectedGalleryMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.ceil

private val QUICK_CAPTION_EMOJIS = listOf("📢", "🎓", "🔥", "📌", "✅", "⏰")

/**
 * Compact, human-readable quota/rate-limit warning card for AI Poster generation.
 * Displays the failed model name, clean reason, live ticking retry countdown,
 * direct AI Studio rate-limit links, and one-tap fallback model switching.
 */
@Composable
fun PosterQuotaWarningCard(
    errorInfo: PosterErrorInfo,
    onSwitchFallbackModel: (PosterImageModel) -> Unit,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    val initialRemaining = remember(errorInfo.retryUntilEpochMs) {
        val target = errorInfo.retryUntilEpochMs ?: return@remember 0
        ceil(((target - System.currentTimeMillis()).coerceAtLeast(0L)) / 1000.0).toInt()
    }
    var remainingSeconds by remember(errorInfo.retryUntilEpochMs) {
        mutableIntStateOf(initialRemaining)
    }

    LaunchedEffect(errorInfo.retryUntilEpochMs) {
        val target = errorInfo.retryUntilEpochMs ?: return@LaunchedEffect
        while (true) {
            val left = ceil(((target - System.currentTimeMillis()).coerceAtLeast(0L)) / 1000.0).toInt()
            remainingSeconds = left
            if (left <= 0) break
            delay(1_000L)
        }
    }

    val containerColor = if (errorInfo.isQuotaOrRateLimit) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (errorInfo.isQuotaOrRateLimit) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    val borderColor = if (errorInfo.isQuotaOrRateLimit) {
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("poster_error_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = if (errorInfo.isQuotaOrRateLimit) {
                        Icons.Rounded.WarningAmber
                    } else {
                        Icons.Rounded.ErrorOutline
                    },
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (errorInfo.isQuotaOrRateLimit) {
                            "Quota / Rate Limit • ${errorInfo.modelName}"
                        } else {
                            "Poster Error • ${errorInfo.modelName}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = contentColor
                    )
                    Text(
                        text = errorInfo.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor
                    )
                }
            }

            if (errorInfo.retryUntilEpochMs != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (remainingSeconds > 0) {
                            "Retry available in ${remainingSeconds}s"
                        } else {
                            "Cooldown complete — you can retry now"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor
                    )
                }
            }

            if (errorInfo.suggestedFallbackModel != null) {
                OutlinedButton(
                    onClick = { onSwitchFallbackModel(errorInfo.suggestedFallbackModel) },
                    border = BorderStroke(1.dp, borderColor),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("switch_fallback_poster_model_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Switch to ${errorInfo.suggestedFallbackModel.displayName}",
                        maxLines = 1
                    )
                }
            }

            if (errorInfo.isQuotaOrRateLimit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = { uriHandler.openUri(PosterErrorInfo.RATE_LIMIT_DASHBOARD_URL) },
                        colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_rate_limit_dashboard")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Rate Limit", maxLines = 1)
                    }
                    TextButton(
                        onClick = { uriHandler.openUri(PosterErrorInfo.RATE_LIMIT_DOCS_URL) },
                        colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_rate_limit_docs")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Quota Docs", maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Gallery Media composer inside the "Gallery" tab.
 * Lets admins pick photos (<=100 MB) or videos (<=300 MB) via zero-permission PickVisualMedia,
 * preview them inline, choose compression/document routing for large photos, and schedule auto-upload.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GalleryMediaComposeCard(
    media: SelectedGalleryMedia?,
    caption: String,
    photoSendMode: GalleryPhotoSendMode = GalleryPhotoSendMode.AUTO_COMPRESS_PHOTO,
    hasCustomBotApiUrl: Boolean = false,
    hasWebhookConfigured: Boolean = false,
    isLoadingMedia: Boolean,
    errorMessage: String?,
    onPickMediaClick: () -> Unit,
    onRemoveMediaClick: () -> Unit,
    onCaptionChange: (String) -> Unit,
    onPhotoSendModeChange: (GalleryPhotoSendMode) -> Unit = {},
    onOpenSettingsClick: () -> Unit = {},
    onScheduleGallery: ((Long, Boolean) -> Unit)? = null,
    onProceedToPreviewClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PermMedia,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Direct Gallery Media to Telegram",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Photos: JPEG, PNG, WebP (max 100 MB) • Videos: MP4, MOV, WebM (max 300 MB)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Smart Telegram routing & limits banner
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (hasCustomBotApiUrl) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (hasCustomBotApiUrl) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (hasCustomBotApiUrl) {
                                "Custom / Local Bot API active — large videos up to 300 MB enabled."
                            } else {
                                "Cloud api.telegram.org allows ~50 MB (10 MB sendPhoto). Photos >10 MB can auto-compress or send via sendDocument; videos >50 MB need a Local Bot API URL in Settings."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasCustomBotApiUrl) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (!hasCustomBotApiUrl) {
                            TextButton(
                                onClick = onOpenSettingsClick,
                                modifier = Modifier.testTag("gallery_open_settings_button")
                            ) {
                                Text("Settings", maxLines = 1)
                            }
                        }
                    }
                }

                if (media != null) {
                    GalleryMediaPreviewContent(media = media)

                    if (media.kind == GalleryMediaKind.PHOTO &&
                        media.sizeBytes > GalleryMediaKind.STANDARD_PHOTO_LIMIT_BYTES
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Large Photo (>10 MB) Routing:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                GalleryPhotoSendMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = photoSendMode == mode,
                                        onClick = { onPhotoSendModeChange(mode) },
                                        label = { Text(mode.label, maxLines = 1) },
                                        modifier = Modifier.testTag("gallery_photo_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPickMediaClick,
                        enabled = !isLoadingMedia,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pick_gallery_media_button")
                    ) {
                        if (isLoadingMedia) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Loading Media…")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PermMedia,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (media == null) "Upload Photo / Video" else "Change")
                        }
                    }

                    if (media != null && !isLoadingMedia) {
                        TextButton(
                            onClick = onRemoveMediaClick,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("remove_gallery_media_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove selected gallery media",
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Remove")
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick Caption Emojis",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${caption.length} / ${NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (caption.length >= NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                QUICK_CAPTION_EMOJIS.forEach { emoji ->
                    AssistChip(
                        onClick = {
                            val separator = if (caption.isEmpty() || caption.endsWith(" ") || caption.endsWith("\n")) "" else " "
                            onCaptionChange((caption + separator + emoji).take(NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT))
                        },
                        label = { Text(emoji) }
                    )
                }
            }
        }

        OutlinedTextField(
            value = caption,
            onValueChange = onCaptionChange,
            label = { Text("Caption for Telegram (Optional)") },
            placeholder = { Text("e.g., 📢 Class 12 Physics revision clip — watch before tomorrow's test!") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gallery_caption_input")
        )

        Button(
            onClick = onProceedToPreviewClick,
            enabled = media != null && !isLoadingMedia,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("preview_gallery_media_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                when (media?.kind) {
                    GalleryMediaKind.VIDEO -> "Preview & Approve Video"
                    GalleryMediaKind.PHOTO -> "Preview & Approve Photo"
                    null -> "Select Media to Continue"
                }
            )
        }

        if (onScheduleGallery != null) {
            InlineScheduleControl(
                sectionLabel = "Gallery Media",
                canSchedule = media != null && !isLoadingMedia,
                disabledHint = "Select a photo or video first to add it to the schedule queue.",
                hasWebhookConfigured = hasWebhookConfigured,
                onSchedule = onScheduleGallery
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GalleryMediaPreviewEditor(
    draft: GalleryMediaDraft,
    onCaptionChange: (String) -> Unit,
    onPhotoSendModeChange: (GalleryPhotoSendMode) -> Unit = {},
    hasWebhookConfigured: Boolean = false,
    onScheduleGallery: ((Long, Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (draft.media.kind == GalleryMediaKind.VIDEO) {
                        "Gallery Video Draft"
                    } else {
                        "Gallery Photo Draft"
                    },
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${draft.caption.length} / ${NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            GalleryMediaPreviewContent(media = draft.media)

            if (draft.media.kind == GalleryMediaKind.PHOTO &&
                draft.media.sizeBytes > GalleryMediaKind.STANDARD_PHOTO_LIMIT_BYTES
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GalleryPhotoSendMode.entries.forEach { mode ->
                        FilterChip(
                            selected = draft.photoSendMode == mode,
                            onClick = { onPhotoSendModeChange(mode) },
                            label = { Text(mode.label, maxLines = 1) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = draft.caption,
                onValueChange = onCaptionChange,
                label = { Text("Telegram Caption (Optional)") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gallery_preview_caption_input")
            )

            Text(
                text = when {
                    draft.media.kind == GalleryMediaKind.VIDEO ->
                        "Will publish permanently via Telegram sendVideo with live upload progress."
                    draft.photoSendMode == GalleryPhotoSendMode.SEND_AS_DOCUMENT ->
                        "Will publish uncompressed via Telegram sendDocument with live upload progress."
                    draft.media.sizeBytes > GalleryMediaKind.STANDARD_PHOTO_LIMIT_BYTES ->
                        "Will auto-compress in RAM to JPEG and publish via Telegram sendPhoto."
                    else ->
                        "Will publish permanently via Telegram sendPhoto with live upload progress."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )

            if (onScheduleGallery != null) {
                InlineScheduleControl(
                    sectionLabel = "Gallery Media",
                    canSchedule = draft.caption.length <= NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT,
                    disabledHint = "Shorten caption to under 1,024 chars before scheduling.",
                    hasWebhookConfigured = hasWebhookConfigured,
                    onSchedule = onScheduleGallery
                )
            }
        }
    }
}

@Composable
fun GalleryMediaPreviewContent(
    media: SelectedGalleryMedia,
    showInlineVideoPlayer: Boolean = true,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (media.kind == GalleryMediaKind.PHOTO) {
            val context = LocalContext.current
            val thumbnail by produceState<Bitmap?>(initialValue = null, key1 = media.uriString) {
                value = withContext(Dispatchers.IO) {
                    decodeSampledBitmapFromUri(context, Uri.parse(media.uriString), maxDimPx = 1080)
                }
            }
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail!!.asImageBitmap(),
                    contentDescription = "Selected gallery photo preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(12.dp))
                        .testTag("gallery_photo_preview")
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
        } else if (showInlineVideoPlayer) {
            InlineVideoPreview(
                uriString = media.uriString,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .testTag("gallery_video_preview")
            )
        }

        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (media.kind == GalleryMediaKind.VIDEO) {
                        Icons.Rounded.Videocam
                    } else {
                        Icons.Rounded.Image
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = media.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                    Text(
                        text = "${media.kind.label} • ${media.mimeType.substringAfter('/').uppercase()} • ${media.formattedSize} (limit ${media.kind.maxLabel})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineVideoPreview(
    uriString: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val videoView = remember(uriString) {
        VideoView(context).apply {
            val controller = MediaController(context)
            controller.setAnchorView(this)
            setMediaController(controller)
            setOnPreparedListener { mp ->
                mp.isLooping = false
                try {
                    seekTo(1)
                } catch (_: Exception) {
                    // Some codecs ignore seekTo before play
                }
            }
            setVideoURI(Uri.parse(uriString))
        }
    }

    DisposableEffect(videoView) {
        onDispose {
            try {
                videoView.stopPlayback()
            } catch (_: Exception) {
                // Safe cleanup
            }
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { videoView },
            modifier = Modifier.fillMaxSize()
        )
    }
}

private fun decodeSampledBitmapFromUri(
    context: android.content.Context,
    uri: Uri,
    maxDimPx: Int
): Bitmap? {
    return try {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > maxDimPx || boundsOpts.outHeight / sampleSize > maxDimPx) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    } catch (_: Exception) {
        null
    }
}
