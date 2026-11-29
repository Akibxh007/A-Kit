package com.example.feature.aod

import android.os.SystemClock
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.MontserratAlternatesFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom 12-point scalloped / "cookie" polygon shape inspired by Material 3 Expressive media controls.
 * Morphs cleanly between a pronounced 12-lobe cookie while playing and a soft rounded badge when paused.
 */
class ScallopedCookieShape(
    private val lobes: Int = 12,
    private val lobeDepthFraction: Float = 0.095f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseRadius = minOf(cx, cy) * (1f - lobeDepthFraction)
        val amplitude = minOf(cx, cy) * lobeDepthFraction
        val steps = lobes * 12

        val path = Path()
        for (i in 0..steps) {
            val theta = (i.toFloat() / steps.toFloat()) * (2f * PI.toFloat())
            val r = baseRadius + amplitude * cos(lobes * theta)
            val x = cx + r * cos(theta)
            val y = cy + r * sin(theta)
            if (i == 0) {
                path.moveTo(x, y)
            } else {
                path.lineTo(x, y)
            }
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Material 3 Expressive AOD Media Player featuring:
 * - Album art thumbnail (or tinted music badge fallback), track title & artist.
 * - Rotating 12-point scalloped cookie Play/Pause button flanked by rounded-square Previous/Next controls.
 * - Animated Material You squiggly / wavy progress bar with live elapsed/total timestamps and seek support.
 */
@Composable
fun AodExpressiveMediaPlayerCard(
    media: AodMediaSnapshot?,
    accent: Color,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    compactMode: Boolean = false,
    showMockFallback: Boolean = false,
) {
    val activeMedia = media ?: if (showMockFallback) {
        AodMediaSnapshot(
            title = "Midnight Telemetry",
            artist = "Ambient Audio",
            isPlaying = true,
            packageName = "preview",
            albumArt = null,
            durationMs = 225_000L, // 3:45
            positionMs = 31_000L,  // 0:31
            playbackSpeed = 1f,
            lastPositionUpdateElapsedMs = SystemClock.elapsedRealtime(),
        )
    } else {
        null
    } ?: return

    val isPlaying = activeMedia.isPlaying
    val effectiveDurationMs = if (activeMedia.durationMs > 0L) activeMedia.durationMs else 225_000L

    // Live interpolated playback position (ticks smoothly while playing)
    var livePositionMs by remember(
        activeMedia.title,
        activeMedia.positionMs,
        activeMedia.lastPositionUpdateElapsedMs,
        activeMedia.isPlaying,
    ) {
        mutableLongStateOf(
            computeCurrentPositionMs(
                snapshot = activeMedia,
                durationMs = effectiveDurationMs,
            ),
        )
    }

    LaunchedEffect(
        activeMedia.title,
        activeMedia.positionMs,
        activeMedia.lastPositionUpdateElapsedMs,
        activeMedia.isPlaying,
        effectiveDurationMs,
    ) {
        livePositionMs = computeCurrentPositionMs(activeMedia, effectiveDurationMs)
        if (!activeMedia.isPlaying) return@LaunchedEffect
        while (isActive) {
            delay(250L)
            livePositionMs = computeCurrentPositionMs(activeMedia, effectiveDurationMs)
        }
    }

    val progressFraction = (livePositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)

    // Smooth continuous rotation while playing; holds exact angle without snapping when paused
    var cookieRotationDeg by remember { mutableFloatStateOf(0f) }
    var wavePhaseRad by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    cookieRotationDeg = (cookieRotationDeg + dtSec * 20f) % 360f
                    wavePhaseRad = (wavePhaseRad + dtSec * 5.2f) % (2f * PI.toFloat())
                }
                lastNanos = frameNanos
            }
        }
    }

    // Morph 12-point cookie scallops smoothly when toggling Play <-> Pause
    val animatedLobeDepth by animateFloatAsState(
        targetValue = if (isPlaying) 0.095f else 0.022f,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "cookie_lobe_depth",
    )
    val animatedWaveAmplitude by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "wavy_bar_amplitude",
    )

    val cardShape = RoundedCornerShape(if (compactMode) 14.dp else 24.dp)
    val albumBitmap = remember(activeMedia.albumArt) {
        activeMedia.albumArt?.let { runCatching { it.asImageBitmap() }.getOrNull() }
    }

    Surface(
        shape = cardShape,
        color = Color(0xFF0C1116),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accent.copy(alpha = 0.36f),
                    Color.White.copy(alpha = 0.08f),
                ),
            ),
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("aod_expressive_media_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compactMode) 8.dp else 14.dp,
                    vertical = if (compactMode) 7.dp else 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(if (compactMode) 5.dp else 10.dp),
        ) {
            // Top Row: Album Art + Track Metadata + Expressive Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compactMode) 6.dp else 10.dp),
            ) {
                // Album Art Thumbnail or Stylized Music Badge Fallback
                Box(
                    modifier = Modifier
                        .size(if (compactMode) 24.dp else 44.dp)
                        .clip(RoundedCornerShape(if (compactMode) 7.dp else 13.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.28f),
                                    Color(0xFF16212B),
                                ),
                            ),
                        )
                        .border(
                            width = 0.8.dp,
                            color = accent.copy(alpha = 0.38f),
                            shape = RoundedCornerShape(if (compactMode) 7.dp else 13.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (albumBitmap != null) {
                        Image(
                            bitmap = albumBitmap,
                            contentDescription = "Album art for ${activeMedia.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(if (compactMode) 13.dp else 22.dp),
                        )
                    }
                }

                // Track Title & Artist
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(if (compactMode) 0.dp else 2.dp),
                ) {
                    Text(
                        text = activeMedia.title,
                        style = TextStyle(
                            fontFamily = MontserratAlternatesFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compactMode) 8.5.sp else 13.5.sp,
                        ),
                        color = Color(0xFFF5F8FC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = activeMedia.artist,
                        style = MonoLabelStyle.copy(
                            fontSize = if (compactMode) 6.8.sp else 10.5.sp,
                        ),
                        color = Color(0xFF8EA1B4),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Expressive Transport Controls: Rounded-Square Prev | Rotating 12-Lobe Cookie Play/Pause | Rounded-Square Next
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compactMode) 3.dp else 6.dp),
                ) {
                    ExpressiveSkipButton(
                        icon = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous track",
                        accent = accent,
                        compactMode = compactMode,
                        onClick = onPrevious,
                        testTag = "aod_media_prev",
                    )

                    ExpressiveScallopedPlayPauseButton(
                        isPlaying = isPlaying,
                        rotationDeg = cookieRotationDeg,
                        lobeDepthFraction = animatedLobeDepth,
                        accent = accent,
                        compactMode = compactMode,
                        onClick = onPlayPause,
                    )

                    ExpressiveSkipButton(
                        icon = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        accent = accent,
                        compactMode = compactMode,
                        onClick = onNext,
                        testTag = "aod_media_next",
                    )
                }
            }

            // Bottom Row: Material You Squiggly / Wavy Progress Bar + Elapsed / Total Timestamps
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compactMode) 4.dp else 8.dp),
            ) {
                Text(
                    text = formatMediaTimestamp(livePositionMs),
                    style = MonoLabelStyle.copy(
                        fontSize = if (compactMode) 6.5.sp else 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = accent.copy(alpha = 0.92f),
                    maxLines = 1,
                    softWrap = false,
                )

                WavyMediaProgressBar(
                    progress = progressFraction,
                    waveAmplitudeFactor = animatedWaveAmplitude,
                    wavePhaseRad = wavePhaseRad,
                    accent = accent,
                    compactMode = compactMode,
                    interactive = !compactMode && activeMedia.durationMs > 0L,
                    onSeekFraction = { fraction ->
                        val targetMs = (fraction.coerceIn(0f, 1f) * effectiveDurationMs).toLong()
                        livePositionMs = targetMs
                        onSeekTo(targetMs)
                    },
                    modifier = Modifier.weight(1f),
                )

                Text(
                    text = formatMediaTimestamp(effectiveDurationMs),
                    style = MonoLabelStyle.copy(
                        fontSize = if (compactMode) 6.5.sp else 10.sp,
                    ),
                    color = Color(0xFF7B8E9F),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun ExpressiveSkipButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    accent: Color,
    compactMode: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val visualSize = if (compactMode) 18.dp else 40.dp
    val corner = if (compactMode) 6.dp else 13.dp
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = Modifier
            .then(if (compactMode) Modifier.size(visualSize) else Modifier.size(48.dp))
            .clip(shape)
            .then(
                if (compactMode) {
                    Modifier
                } else {
                    Modifier.clickable(onClick = onClick)
                },
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = shape,
            color = Color(0xFF151E26),
            border = BorderStroke(0.8.dp, accent.copy(alpha = 0.24f)),
            modifier = Modifier.size(visualSize),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = Color(0xFFE1ECF7),
                    modifier = Modifier.size(if (compactMode) 11.dp else 20.dp),
                )
            }
        }
    }
}

@Composable
private fun ExpressiveScallopedPlayPauseButton(
    isPlaying: Boolean,
    rotationDeg: Float,
    lobeDepthFraction: Float,
    accent: Color,
    compactMode: Boolean,
    onClick: () -> Unit,
) {
    val buttonSize = if (compactMode) 24.dp else 50.dp
    val cookieShape = remember(lobeDepthFraction) {
        ScallopedCookieShape(lobes = 12, lobeDepthFraction = lobeDepthFraction)
    }

    Box(
        modifier = Modifier
            .size(buttonSize)
            .then(
                if (compactMode) {
                    Modifier
                } else {
                    Modifier
                        .clip(cookieShape)
                        .clickable(onClick = onClick)
                },
            )
            .testTag("aod_media_play_pause"),
        contentAlignment = Alignment.Center,
    ) {
        // Rotating 12-point scalloped cookie polygon layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotationDeg }
                .clip(cookieShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            accent,
                            accent.copy(alpha = 0.80f),
                        ),
                    ),
                ),
        )

        // Upright Play / Pause glyph centered cleanly on top
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = Color(0xFF061015),
            modifier = Modifier.size(if (compactMode) 13.dp else 24.dp),
        )
    }
}

@Composable
private fun WavyMediaProgressBar(
    progress: Float,
    waveAmplitudeFactor: Float,
    wavePhaseRad: Float,
    accent: Color,
    compactMode: Boolean,
    interactive: Boolean,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val barHeight = if (compactMode) 12.dp else 24.dp
    val interactionModifier = if (interactive) {
        Modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (size.width > 0) {
                        onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        onSeekFraction((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .height(barHeight)
            .then(interactionModifier)
            .testTag("aod_media_wavy_progress"),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 2f) return@Canvas

        val centerY = h * 0.5f
        val strokePx = if (compactMode) 1.8.dp.toPx() else 2.8.dp.toPx()
        val maxAmpPx = if (compactMode) 1.9.dp.toPx() else 3.4.dp.toPx()
        val ampPx = maxAmpPx * waveAmplitudeFactor.coerceIn(0f, 1f)
        val waveLengthPx = if (compactMode) 11.dp.toPx() else 18.dp.toPx()

        val clampedProgress = progress.coerceIn(0f, 1f)
        val thumbX = (w * clampedProgress).coerceIn(strokePx, w - strokePx)
        val gapPx = if (compactMode) 3.dp.toPx() else 5.dp.toPx()

        // 1. Remaining unplayed track (subtle straight line)
        val inactiveStartX = (thumbX + gapPx).coerceAtMost(w)
        if (inactiveStartX < w - strokePx) {
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(inactiveStartX, centerY),
                end = Offset(w, centerY),
                strokeWidth = strokePx * 0.85f,
                cap = StrokeCap.Round,
            )
        }

        // 2. Played active track (smooth sinusoidal Material You squiggly wave; flattens when paused)
        val activeEndX = (thumbX - gapPx * 0.6f).coerceAtLeast(0f)
        if (activeEndX > 1f) {
            val wavePath = Path()
            val stepPx = 2.5f
            var x = 0f
            var first = true
            while (x <= activeEndX) {
                // Smooth envelope fade near the thumb so the wave meets the thumb cleanly
                val edgeTaper = ((activeEndX - x) / (waveLengthPx * 0.45f)).coerceIn(0f, 1f)
                val y = centerY + ampPx * edgeTaper * sin((x / waveLengthPx) * (2f * PI.toFloat()) - wavePhaseRad)
                if (first) {
                    wavePath.moveTo(x, y)
                    first = false
                } else {
                    wavePath.lineTo(x, y)
                }
                x += stepPx
            }
            wavePath.lineTo(activeEndX, centerY)

            drawPath(
                path = wavePath,
                color = accent,
                style = Stroke(
                    width = strokePx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }

        // 3. Expressive vertical rounded pill thumb
        val thumbWidth = if (compactMode) 2.5.dp.toPx() else 4.dp.toPx()
        val thumbHeight = if (compactMode) 8.dp.toPx() else 15.dp.toPx()
        drawRoundRect(
            color = accent,
            topLeft = Offset(thumbX - thumbWidth * 0.5f, centerY - thumbHeight * 0.5f),
            size = Size(thumbWidth, thumbHeight),
            cornerRadius = CornerRadius(thumbWidth * 0.5f, thumbWidth * 0.5f),
        )
    }
}

private fun computeCurrentPositionMs(
    snapshot: AodMediaSnapshot,
    durationMs: Long,
): Long {
    val base = snapshot.positionMs.coerceAtLeast(0L)
    if (!snapshot.isPlaying || snapshot.lastPositionUpdateElapsedMs <= 0L) {
        return base.coerceIn(0L, durationMs)
    }
    val deltaMs = (SystemClock.elapsedRealtime() - snapshot.lastPositionUpdateElapsedMs).coerceAtLeast(0L)
    val speed = snapshot.playbackSpeed.takeIf { it > 0f } ?: 1f
    val computed = base + (deltaMs * speed).toLong()
    return if (durationMs > 0L) computed.coerceIn(0L, durationMs) else computed
}

private fun formatMediaTimestamp(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1_000L)
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
