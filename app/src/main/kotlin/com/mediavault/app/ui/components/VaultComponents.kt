package com.mediavault.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import com.mediavault.app.data.LocalCoverArtStore
import com.mediavault.core.model.MediaMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.animateDpAsState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediavault.app.R
import com.mediavault.core.queue.DownloadTask
import kotlin.math.roundToInt

@Composable
fun ScreenTitle(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.secondary
                        )
                    )
                )
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Interruptor segmentado de alto contraste para distinguir de inmediato entre Solo Audio y Video MP4.
 * La opción activa usa relleno sólido en color de acento con texto/ícono de alto contraste y marca de
 * verificación; la inactiva queda transparente y atenuada para evitar descargas en formato equivocado.
 */
@Composable
fun MediaModeSegmentedSwitch(
    selectedMode: MediaMode,
    onSelectMode: (MediaMode) -> Unit,
    modifier: Modifier = Modifier,
    audioLabel: String = stringResource(R.string.common_mode_audio_only),
    videoLabel: String = stringResource(R.string.common_mode_video_mp4)
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediaModeSegmentOption(
                label = audioLabel,
                icon = Icons.Rounded.AudioFile,
                selected = selectedMode == MediaMode.AUDIO,
                onClick = { onSelectMode(MediaMode.AUDIO) },
                modifier = Modifier.weight(1f)
            )
            MediaModeSegmentOption(
                label = videoLabel,
                icon = Icons.Rounded.VideoFile,
                selected = selectedMode == MediaMode.VIDEO,
                onClick = { onSelectMode(MediaMode.VIDEO) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MediaModeSegmentOption(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "mediaModeContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "mediaModeContent"
    )

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        shadowElevation = if (selected) 3.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (selected) {
                Spacer(Modifier.width(5.dp))
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
fun SubScreenHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(42.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.common_action_back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SettingsCategoryRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color = MaterialTheme.colorScheme.primary,
    badgeText: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "categoryScale"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.84f)
        ),
        border = BorderStroke(
            1.dp,
            if (pressed) accent.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SheetActionRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = tint
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SectionCard(
    title: String,
    icon: ImageVector,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.84f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                trailing?.invoke()
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
fun StatPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.95f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "statPillScale"
    )
    val clickMod = if (onClick != null) {
        modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    } else {
        modifier
    }
    Surface(
        modifier = clickMod,
        shape = MaterialTheme.shapes.medium,
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = if (pressed) 0.65f else 0.30f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                color = color,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PrimaryActionButton(
    text: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    reduceAnimations: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "ctaPressScale"
    )

    val powerSave = rememberIsPowerSaveMode()
    val animateGlow = enabled && !reduceAnimations && !powerSave && rememberIsAppForegroundOrWindowVisible()
    val glowAlpha: Float
    val shimmerShift: Float
    if (animateGlow) {
        val transition = rememberInfiniteTransition(label = "ctaGlow")
        val glow by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.72f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glowAlpha"
        )
        val shimmer by transition.animateFloat(
            initialValue = -0.5f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmerShift"
        )
        glowAlpha = glow
        shimmerShift = shimmer
    } else {
        glowAlpha = 0f
        shimmerShift = -1f
    }

    val shape = RoundedCornerShape(20.dp)
    val accent = MaterialTheme.colorScheme.primary
    val accentDark = androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.22f)
    val accentLight = androidx.compose.ui.graphics.lerp(accent, Color.White, 0.18f)
    val bgBrush = if (enabled) {
        Brush.horizontalGradient(listOf(accentDark, accent, accentLight))
    } else {
        Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.surfaceContainerHigh
            )
        )
    }

    val borderColor = if (enabled) {
        accentLight.copy(alpha = glowAlpha)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .graphicsLayer(scaleX = pressScale, scaleY = pressScale)
            .clip(shape)
            .background(bgBrush)
            .then(
                if (enabled) {
                    Modifier.background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            start = Offset(shimmerShift * 700f - 180f, 0f),
                            end = Offset(shimmerShift * 700f + 180f, 180f)
                        )
                    )
                } else {
                    Modifier
                }
            )
            .border(width = 1.2.dp, color = borderColor, shape = shape)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun StatusBanner(
    color: Color,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (action != null) {
                Spacer(Modifier.width(8.dp))
                action()
            }
        }
    }
}

@Composable
fun ActiveTransferBar(
    activeTask: DownloadTask?,
    activeCount: Int,
    onClick: () -> Unit,
    isVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(activeTask == null) {
        if (activeTask == null) expanded = false
    }

    AnimatedVisibility(
        visible = isVisible && activeTask != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        if (activeTask != null) {
            val animatedProgress by animateFloatAsState(
                targetValue = (activeTask.progressPercent / 100f).coerceIn(0f, 1f),
                animationSpec = tween(250),
                label = "transferProgress"
            )
            val playlistPrefix = if (activeTask.playlistIndex != null && activeTask.playlistTotal != null) {
                "[${activeTask.playlistIndex}/${activeTask.playlistTotal}] "
            } else ""
            val isIndeterminate = activeTask.isIndeterminateProgress
            val sizeLabel = formatTransferBytes(
                downloadedBytes = activeTask.downloadedBytes,
                totalBytes = activeTask.totalBytes,
                isEstimatedTotal = activeTask.isEstimatedTotal
            )
            val etaLabel = activeTask.etaSeconds?.let {
                " • " + stringResource(R.string.player_transfer_eta, formatEta(it))
            }.orEmpty()
            val countLabel = if (activeCount > 1) {
                stringResource(R.string.player_transfer_downloading_count, activeCount)
            } else {
                stringResource(R.string.player_transfer_downloading)
            }
            val compactBadge = if (isIndeterminate) {
                activeTask.stageLabel.ifBlank { stringResource(R.string.player_transfer_preparing) }
            } else {
                "${activeTask.progressPercent.toInt()}%"
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .animateContentSize()
                    .clickable {
                        if (expanded) onClick() else expanded = true
                    },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f))
            ) {
                if (!expanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = countLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            text = compactBadge,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                        if (isIndeterminate) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                strokeCap = StrokeCap.Round
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                strokeCap = StrokeCap.Round
                            )
                        }
                        IconButton(
                            onClick = { expanded = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = stringResource(R.string.player_transfer_cd_expand),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RemoteThumbnail(
                                thumbnailUrl = activeTask.thumbnailUrl,
                                mode = activeTask.config.mode,
                                modifier = Modifier
                                    .size(width = 44.dp, height = 34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlistPrefix + activeTask.title.ifBlank { stringResource(R.string.player_transfer_fetching_title) },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val detailLine = if (isIndeterminate) {
                                    activeTask.stageLabel.ifBlank { stringResource(R.string.player_transfer_preparing_download) }
                                } else {
                                    buildList {
                                        add("${activeTask.progressPercent.toInt()}%")
                                        if (sizeLabel.isNotBlank()) add(sizeLabel)
                                        activeTask.speedLabel.takeIf { it.isNotBlank() && it != "--" }?.let { add(it) }
                                    }.joinToString(" • ") + etaLabel
                                }
                                Text(
                                    text = detailLine,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { expanded = false },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ExpandLess,
                                    contentDescription = stringResource(R.string.player_transfer_cd_collapse),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(7.dp))
                        if (isIndeterminate) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                strokeCap = StrokeCap.Round
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                strokeCap = StrokeCap.Round
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (activeCount > 1) {
                                    stringResource(R.string.player_transfer_more_queued, activeCount - 1)
                                } else {
                                    stringResource(R.string.player_transfer_active_download)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                modifier = Modifier.clickable(onClick = onClick),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = stringResource(R.string.player_transfer_view_queue),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Formatea el progreso de bytes de descarga en MB/GB limpios (ej. `18.4 / 52.1 MB` o `~18.4 / 52.1 MB`).
 */
fun formatTransferBytes(
    downloadedBytes: Long,
    totalBytes: Long?,
    isEstimatedTotal: Boolean = false
): String {
    if (downloadedBytes <= 0L && (totalBytes == null || totalBytes <= 0L)) return ""
    val prefix = if (isEstimatedTotal) "~" else ""
    val useGb = (totalBytes ?: downloadedBytes) >= 1024L * 1024L * 1024L
    if (useGb) {
        val gb = 1024.0 * 1024.0 * 1024.0
        val dl = "%.2f".format(downloadedBytes / gb)
        return if (totalBytes != null && totalBytes > 0L) {
            "$prefix$dl / ${"%.2f".format(totalBytes / gb)} GB"
        } else {
            "$dl GB"
        }
    }
    val mb = 1024.0 * 1024.0
    val dl = "%.1f".format(downloadedBytes / mb)
    return if (totalBytes != null && totalBytes > 0L) {
        "$prefix$dl / ${"%.1f".format(totalBytes / mb)} MB"
    } else {
        "$dl MB"
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
fun StepSlider(
    title: String,
    value: Int,
    valueRange: IntRange,
    valueLabel: (Int) -> String,
    onValueChangeFinished: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var sliderPos by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val steps = (valueRange.last - valueRange.first - 1).coerceAtLeast(0)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueLabel(sliderPos.roundToInt()),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = sliderPos,
            onValueChange = { sliderPos = it },
            valueRange = valueRange.first.toFloat()..valueRange.last.toFloat(),
            steps = steps,
            onValueChangeFinished = { onValueChangeFinished(sliderPos.roundToInt()) },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
    }
}

@Composable
fun <T> ChipRow(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (item in items) {
            val isSelected = item == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(item) },
                label = {
                    Text(
                        text = labelOf(item),
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                )
            )
        }
    }
}

fun formatEta(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    val mins = s / 60
    val rem = s % 60
    val hrs = mins / 60
    return if (hrs > 0) "%02d:%02d:%02d".format(hrs, mins % 60, rem)
    else "%02d:%02d".format(mins, rem)
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}

internal object ThumbnailMemoryCache {
    private const val MAX_CACHE_KB = 20 * 1024 // 20 MB tope real en RAM
    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            val bytes = runCatching { value.asAndroidBitmap().allocationByteCount }
                .getOrElse { value.width * value.height * 4 }
            return (bytes / 1024).coerceAtLeast(1)
        }
    }
    private val accentCache = LruCache<String, Color>(128)
    private val failedLocalArtworkKeys = ConcurrentHashMap.newKeySet<String>()
    internal val localDecodeSemaphore = Semaphore(3)

    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bmp: ImageBitmap) {
        failedLocalArtworkKeys.remove(key)
        cache.put(key, bmp)
    }
    fun getAccent(key: String): Color? = accentCache.get(key)
    fun putAccent(key: String, color: Color) { accentCache.put(key, color) }
    fun isKnownMissingLocal(key: String): Boolean = key in failedLocalArtworkKeys
    fun markMissingLocal(key: String) {
        if (failedLocalArtworkKeys.size > 2_000) failedLocalArtworkKeys.clear()
        failedLocalArtworkKeys.add(key)
    }
    fun invalidateMatching(pathOrKey: String) {
        if (pathOrKey.isBlank()) return
        val keys = cache.snapshot().keys.filter { it.contains(pathOrKey) }
        keys.forEach {
            cache.remove(it)
            accentCache.remove(it)
        }
        failedLocalArtworkKeys.removeIf { it.contains(pathOrKey) }
    }
    fun clear() {
        cache.evictAll()
        accentCache.evictAll()
        failedLocalArtworkKeys.clear()
    }
}

@Composable
fun RemoteThumbnail(
    thumbnailUrl: String?,
    mode: MediaMode,
    modifier: Modifier = Modifier,
    preserveOriginalAspect: Boolean = false,
    maxEdgePx: Int = 192,
    onAccentExtracted: ((Color?) -> Unit)? = null
) {
    val safeEdgePx = if (onAccentExtracted != null) maxOf(maxEdgePx, 512) else maxEdgePx
    val cacheKey = remember(thumbnailUrl, preserveOriginalAspect, safeEdgePx) {
        thumbnailUrl?.let { "r:${if (preserveOriginalAspect) "orig:" else ""}$safeEdgePx:$it" }
    }
    var bitmap by remember(cacheKey) {
        mutableStateOf(cacheKey?.let { ThumbnailMemoryCache.get(it) })
    }

    LaunchedEffect(cacheKey, onAccentExtracted != null) {
        val url = thumbnailUrl?.takeIf { it.isNotBlank() } ?: run {
            onAccentExtracted?.invoke(null)
            return@LaunchedEffect
        }
        val effectiveKey = cacheKey ?: url
        val cachedBmp = ThumbnailMemoryCache.get(effectiveKey)
        val cachedAccent = ThumbnailMemoryCache.getAccent(effectiveKey)
        if (cachedBmp != null) {
            bitmap = cachedBmp
            if (onAccentExtracted != null && cachedAccent != null) {
                onAccentExtracted(cachedAccent)
                return@LaunchedEffect
            }
            if (onAccentExtracted == null) return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 5_000
                    readTimeout = 5_000
                }
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                    val rawBytes = conn.inputStream.use { it.readBytes() }
                    val decoded = decodeBoundedBitmap(
                        bytes = rawBytes,
                        maxEdgePx = safeEdgePx,
                        trimLetterbox = !preserveOriginalAspect
                    ) ?: return@runCatching null
                    val accent = if (onAccentExtracted != null) LocalCoverArtStore.extractVibrantAccentColor(decoded) else null
                    decoded.asImageBitmap() to accent
                } finally {
                    runCatching { conn.errorStream?.close() }
                    conn.disconnect()
                }
            }.getOrNull()
        }
        if (loaded != null) {
            ThumbnailMemoryCache.put(effectiveKey, loaded.first)
            loaded.second?.let { ThumbnailMemoryCache.putAccent(effectiveKey, it) }
            bitmap = loaded.first
            onAccentExtracted?.invoke(loaded.second)
        } else {
            onAccentExtracted?.invoke(null)
        }
    }

    Box(
        modifier = modifier
            .background(if (preserveOriginalAspect) Color.Black else MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current,
                contentDescription = stringResource(R.string.player_cd_cover),
                contentScale = if (preserveOriginalAspect) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Icon(
                imageVector = if (mode == MediaMode.AUDIO) Icons.Rounded.AudioFile else Icons.Rounded.VideoFile,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Carga portadas locales desde el almacén persistente (`coverPath`) o, en su defecto, extrae
 * carátulas embebidas / fotogramas de archivos de Bóveda en segundo plano con caché LRU compartida.
 */
@Composable
fun LocalMediaThumbnail(
    filePath: String,
    mode: MediaMode,
    modifier: Modifier = Modifier,
    iconSizeDp: Int = 24,
    coverPath: String? = null,
    preserveOriginalAspect: Boolean = false,
    maxEdgePx: Int = 192,
    onAccentExtracted: ((Color?) -> Unit)? = null
) {
    val effectiveCover = coverPath?.takeIf { it.isNotBlank() }
    val safeEdgePx = if (onAccentExtracted != null) maxOf(maxEdgePx, 512) else maxEdgePx
    val cacheKey = remember(filePath, effectiveCover, mode, preserveOriginalAspect, safeEdgePx) {
        "local:${mode.name}:${if (preserveOriginalAspect) "orig:" else ""}$safeEdgePx:${effectiveCover ?: filePath}"
    }
    var bitmap by remember(cacheKey) {
        mutableStateOf(ThumbnailMemoryCache.get(cacheKey))
    }

    LaunchedEffect(cacheKey, onAccentExtracted != null) {
        if (filePath.isBlank() && effectiveCover == null) {
            onAccentExtracted?.invoke(null)
            return@LaunchedEffect
        }
        val cachedBmp = ThumbnailMemoryCache.get(cacheKey)
        val cachedAccent = ThumbnailMemoryCache.getAccent(cacheKey)
        if (cachedBmp != null) {
            bitmap = cachedBmp
            if (onAccentExtracted != null && cachedAccent != null) {
                onAccentExtracted(cachedAccent)
                return@LaunchedEffect
            }
            if (onAccentExtracted == null) return@LaunchedEffect
        }
        if (ThumbnailMemoryCache.isKnownMissingLocal(cacheKey)) {
            onAccentExtracted?.invoke(null)
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            val rawBmp = decodeLocalCoverBitmap(effectiveCover, maxEdgePx = safeEdgePx, trimLetterbox = !preserveOriginalAspect)
                ?: ThumbnailMemoryCache.localDecodeSemaphore.withPermit {
                    extractLocalMediaAndroidBitmap(filePath, mode, maxEdgePx = safeEdgePx, trimLetterbox = !preserveOriginalAspect)
                }
                ?: return@withContext null
            val accent = if (onAccentExtracted != null) LocalCoverArtStore.extractVibrantAccentColor(rawBmp) else null
            rawBmp.asImageBitmap() to accent
        }
        if (loaded != null) {
            ThumbnailMemoryCache.put(cacheKey, loaded.first)
            loaded.second?.let { ThumbnailMemoryCache.putAccent(cacheKey, it) }
            bitmap = loaded.first
            onAccentExtracted?.invoke(loaded.second)
        } else {
            ThumbnailMemoryCache.markMissingLocal(cacheKey)
            onAccentExtracted?.invoke(null)
        }
    }

    Box(
        modifier = modifier
            .background(if (preserveOriginalAspect) Color.Black else MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current,
                contentDescription = stringResource(R.string.player_cd_local_cover),
                contentScale = if (preserveOriginalAspect) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Icon(
                imageVector = if (mode == MediaMode.AUDIO) Icons.Rounded.AudioFile else Icons.Rounded.VideoFile,
                contentDescription = null,
                tint = if (mode == MediaMode.AUDIO) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(iconSizeDp.dp)
            )
        }
    }
}

private fun decodeLocalCoverBitmap(coverPath: String?, maxEdgePx: Int, trimLetterbox: Boolean = true): Bitmap? {
    if (coverPath.isNullOrBlank()) return null
    val coverFile = File(coverPath)
    if (!coverFile.isFile || coverFile.length() < 512L) return null
    return runCatching {
        decodeBoundedBitmap(coverFile.readBytes(), maxEdgePx = maxEdgePx, trimLetterbox = trimLetterbox)
    }.getOrNull()
}

private fun decodeBoundedBitmap(bytes: ByteArray, maxEdgePx: Int, trimLetterbox: Boolean = true): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxEdgePx || bounds.outHeight / sample > maxEdgePx) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        if (bounds.outMimeType.equals("image/jpeg", ignoreCase = true)) {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
    }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
    if (!trimLetterbox) return decoded
    val trimmed = LocalCoverArtStore.trimBlackLetterboxBars(decoded)
    if (trimmed !== decoded) {
        decoded.recycle()
    }
    return trimmed
}

private fun extractLocalMediaAndroidBitmap(
    filePath: String,
    mode: MediaMode,
    maxEdgePx: Int,
    trimLetterbox: Boolean = true
): Bitmap? {
    if (filePath.isBlank()) return null
    val file = File(filePath)
    if (!file.isFile) return null
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        if (mode == MediaMode.AUDIO) {
            val embedded = retriever.embeddedPicture
            if (embedded != null && embedded.isNotEmpty()) {
                decodeBoundedBitmap(embedded, maxEdgePx = maxEdgePx, trimLetterbox = trimLetterbox)
            } else {
                null
            }
        } else {
            val targetW = maxOf(192, maxEdgePx)
            val targetH = (targetW * 9) / 16
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    2_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetW,
                    targetH
                ) ?: retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetW,
                    targetH
                )
            } else {
                retriever.getFrameAtTime(2_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        }
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

/**
 * Barra vertical moderna de desplazamiento rápido para listas largas (playlists y Bóveda).
 * Consistente con el lenguaje Material 3 / OLED puro de YtDw: píldora sutil en reposo que se
 * expande e ilumina con el color de acento al deslizar, con área táctil generosa y burbuja de posición.
 */
@Composable
fun VerticalFastScrollbar(
    listState: LazyListState,
    itemCount: Int,
    modifier: Modifier = Modifier,
    headerCount: Int = 0,
    minItemsToShow: Int = 10,
    labelForIndex: ((Int) -> String)? = null
) {
    if (itemCount < minItemsToShow) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var dragTargetIndex by remember { mutableStateOf(0) }

    val scrollFraction by remember(listState, itemCount, headerCount) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty() || itemCount <= 1) return@derivedStateOf 0f
            val firstDataVisible = visibleItems.firstOrNull { it.index >= headerCount } ?: visibleItems.first()
            val visibleDataCount = visibleItems.count { it.index >= headerCount }.coerceAtLeast(1)
            val maxFirst = (itemCount - visibleDataCount).coerceAtLeast(1)
            val baseIndex = (firstDataVisible.index - headerCount).coerceIn(0, maxFirst).toFloat()
            val itemFraction = if (firstDataVisible.size > 0) {
                ((-firstDataVisible.offset).toFloat() / firstDataVisible.size.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            ((baseIndex + itemFraction) / maxFirst.toFloat()).coerceIn(0f, 1f)
        }
    }

    val isActive = isDragging || listState.isScrollInProgress
    val activeFraction = if (isDragging) dragFraction else scrollFraction

    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 8.dp else if (isActive) 6.dp else 4.dp,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "scrollbarThumbWidth"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "scrollbarThumbColor"
    )
    val trackAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.28f else if (isActive) 0.14f else 0.06f,
        animationSpec = tween(durationMillis = 180),
        label = "scrollbarTrackAlpha"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(30.dp)
            .padding(vertical = 8.dp)
    ) {
        val trackHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val thumbHeightDp = 46.dp
        val thumbHeightPx = with(density) { thumbHeightDp.toPx() }.coerceAtMost(trackHeightPx * 0.5f)
        val usableTrackPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val thumbOffsetPx = (activeFraction * usableTrackPx).roundToInt()

        fun jumpToY(yPx: Float) {
            val fraction = ((yPx - thumbHeightPx / 2f) / usableTrackPx).coerceIn(0f, 1f)
            dragFraction = fraction
            val targetIdx = (fraction * (itemCount - 1)).roundToInt().coerceIn(0, itemCount - 1)
            dragTargetIndex = targetIdx
            scope.launch {
                listState.scrollToItem(targetIdx + headerCount)
            }
        }

        // Carril vertical interactivo con zona táctil cómoda de 30 dp
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(30.dp)
                .align(Alignment.CenterEnd)
                .pointerInput(itemCount, headerCount, usableTrackPx) {
                    detectTapGestures { offset ->
                        jumpToY(offset.y)
                    }
                }
                .pointerInput(itemCount, headerCount, usableTrackPx) {
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            isDragging = true
                            jumpToY(startOffset.y)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            jumpToY(change.position.y)
                        }
                    )
                },
            contentAlignment = Alignment.TopEnd
        ) {
            // Riel sutil de fondo
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(end = 3.dp)
                    .width(3.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = trackAlpha))
            )

            // Píldora deslizable principal
            Box(
                modifier = Modifier
                    .offset { IntOffset(x = 0, y = thumbOffsetPx) }
                    .padding(end = 1.dp)
                    .width(thumbWidth)
                    .height(thumbHeightDp)
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }

        // Burbuja flotante de posición mientras se arrastra la barra
        if (isDragging) {
            val bubbleText = labelForIndex?.invoke(dragTargetIndex) ?: "#${dragTargetIndex + 1}"
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(x = -with(density) { 36.dp.roundToPx() }, y = thumbOffsetPx) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                shadowElevation = 6.dp
            ) {
                Text(
                    text = bubbleText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
