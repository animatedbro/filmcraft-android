package ai.storyteller.filmcraft.feature.editor.components

import ai.storyteller.filmcraft.core.model.*
import ai.storyteller.filmcraft.core.ui.theme.FilmCraftColors
import ai.storyteller.filmcraft.core.ui.theme.JetBrainsMonoFamily
import ai.storyteller.filmcraft.engine.media.MediaProbeAndCache
import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Standard mobile NLE timeline: fixed center playhead with the multi-track canvas
 * scrolling beneath it, pinch-to-zoom time scale, virtualized thumbnails & waveforms,
 * 48dp trim handles, magnetic snapping, and end-of-track "+" add button.
 */
@Composable
fun TimelineCanvas(
    sequence: Sequence,
    sources: List<MediaSourceRef>,
    prober: MediaProbeAndCache,
    playheadTick: Tick,
    isPlaying: Boolean,
    selectedClipId: String?,
    multiSelectMode: Boolean,
    multiSelectedIds: Set<String>,
    hapticsEnabled: Boolean,
    snapPulseCounter: Int,
    onSeek: (Tick, Boolean) -> Unit,
    onSelectClip: (String?) -> Unit,
    onToggleMultiSelectClip: (String) -> Unit,
    onTrimClip: (String, Tick, Tick) -> Unit,
    onAddMediaClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    var pxPerSecond by remember { mutableFloatStateOf(76f) }
    var viewportWidthPx by remember { mutableIntStateOf(800) }
    val scrollState = rememberScrollState()

    LaunchedEffect(snapPulseCounter) {
        if (snapPulseCounter > 0 && hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val zoomState = rememberTransformableState { zoom, _, _ ->
        pxPerSecond = (pxPerSecond * zoom).coerceIn(28f, 240f)
    }

    val totalSec = sequence.totalDurationTick().toSeconds().toFloat().coerceAtLeast(8f)
    val halfViewportDp = with(density) { (viewportWidthPx / 2f).toDp() }
    val trackWidthDp = (totalSec * pxPerSecond).dp + 72.dp

    // Sync scroll position when playhead moves during playback
    LaunchedEffect(playheadTick, pxPerSecond, isPlaying) {
        if (isPlaying || !scrollState.isScrollInProgress) {
            val targetPx = (playheadTick.toSeconds().toFloat() * pxPerSecond * density.density).roundToInt()
            if (kotlin.math.abs(scrollState.value - targetPx) > 2) {
                scrollState.scrollTo(targetPx)
            }
        }
    }

    // Drive seek from user horizontal scroll/fling under fixed center playhead
    LaunchedEffect(scrollState.value, scrollState.isScrollInProgress) {
        if (scrollState.isScrollInProgress && !isPlaying) {
            val sec = (scrollState.value / (pxPerSecond * density.density)).toDouble().coerceAtLeast(0.0)
            onSeek(Tick.fromSeconds(sec), false)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(FilmCraftColors.BgTrack)
            .onSizeChanged { viewportWidthPx = it.width }
            .transformable(state = zoomState)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(scrollState)
        ) {
            // Left padding so t=0 aligns with the fixed center playhead
            Spacer(modifier = Modifier.width(halfViewportDp))

            Column(modifier = Modifier.width(trackWidthDp).fillMaxHeight()) {
                // Timecode Ruler + Markers
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .background(FilmCraftColors.BgPanel)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val maxSec = totalSec.toInt() + 2
                        val majorStep = if (pxPerSecond < 45f) 5 else if (pxPerSecond < 95f) 2 else 1
                        for (s in 0..maxSec) {
                            val x = s * pxPerSecond * density.density
                            val major = s % majorStep == 0
                            drawLine(
                                color = if (major) FilmCraftColors.TextSecondary else FilmCraftColors.BorderSubtle,
                                start = Offset(x, if (major) 8f else 16f),
                                end = Offset(x, size.height),
                                strokeWidth = if (major) 2f else 1f
                            )
                        }
                    }
                    sequence.markers.forEach { m ->
                        val mx = (m.tick.toSeconds().toFloat() * pxPerSecond).dp
                        Box(
                            modifier = Modifier
                                .offset(x = mx - 4.dp, y = 2.dp)
                                .size(8.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(m.colorHex))
                        )
                    }
                }

                // Text / Captions Lane
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .background(FilmCraftColors.BgObsidian.copy(alpha = 0.55f))
                ) {
                    sequence.textOverlays.forEach { txt ->
                        val x = (txt.startTick.toSeconds().toFloat() * pxPerSecond).dp
                        val w = (txt.durationTick.toSeconds().toFloat() * pxPerSecond).dp.coerceAtLeast(24.dp)
                        Box(
                            modifier = Modifier
                                .offset(x = x, y = 2.dp)
                                .width(w)
                                .height(22.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF78350F))
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(txt.text, fontSize = 10.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // Main Video Track (V1) + "+" button at end
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .padding(vertical = 3.dp)
                ) {
                    sequence.videoClips.forEach { clip ->
                        val src = sources.find { it.id == clip.sourceId }
                        val xPx = clip.startTick.toSeconds().toFloat() * pxPerSecond * density.density
                        val wPx = clip.durationTick.toSeconds().toFloat() * pxPerSecond * density.density
                        val isVisible = (xPx + wPx >= scrollState.value - viewportWidthPx) &&
                            (xPx <= scrollState.value + viewportWidthPx * 1.5f)

                        if (isVisible) {
                            TimelineClipView(
                                clip = clip,
                                source = src,
                                prober = prober,
                                pxPerSecond = pxPerSecond,
                                isSelected = clip.id == selectedClipId,
                                isMultiSelected = clip.id in multiSelectedIds,
                                multiSelectMode = multiSelectMode,
                                isAudio = false,
                                onTap = {
                                    if (multiSelectMode) onToggleMultiSelectClip(clip.id)
                                    else onSelectClip(if (clip.id == selectedClipId) null else clip.id)
                                },
                                onTrim = { s, d -> onTrimClip(clip.id, s, d) }
                            )
                        }
                    }

                    // "+" Add Media button at end of V1
                    val endX = (sequence.videoClips.maxOfOrNull { it.endTick }?.toSeconds()?.toFloat() ?: 0f) * pxPerSecond
                    Surface(
                        shape = CircleShape,
                        color = FilmCraftColors.VioletPrimary,
                        modifier = Modifier
                            .offset(x = endX.dp + 12.dp)
                            .align(Alignment.CenterStart)
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onAddMediaClick)
                            .semantics { contentDescription = "Add media clip" }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White)
                        }
                    }
                }

                // Audio + Voiceover Track (A1 / VO)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(vertical = 2.dp)
                ) {
                    (sequence.audioClips + sequence.voiceoverClips).forEach { clip ->
                        val src = sources.find { it.id == clip.sourceId }
                        TimelineClipView(
                            clip = clip,
                            source = src,
                            prober = prober,
                            pxPerSecond = pxPerSecond,
                            isSelected = clip.id == selectedClipId,
                            isMultiSelected = clip.id in multiSelectedIds,
                            multiSelectMode = multiSelectMode,
                            isAudio = true,
                            onTap = {
                                if (multiSelectMode) onToggleMultiSelectClip(clip.id)
                                else onSelectClip(if (clip.id == selectedClipId) null else clip.id)
                            },
                            onTrim = { s, d -> onTrimClip(clip.id, s, d) }
                        )
                    }
                }
            }

            // Right padding so end of timeline can scroll to center playhead
            Spacer(modifier = Modifier.width(halfViewportDp))
        }

        // Fixed Center Playhead Line
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(2.dp)
                .fillMaxHeight()
                .background(Color.White)
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(width = 14.dp, height = 10.dp)
                .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                .background(FilmCraftColors.VioletBright)
        )
    }
}

@Composable
private fun TimelineClipView(
    clip: MediaClip,
    source: MediaSourceRef?,
    prober: MediaProbeAndCache,
    pxPerSecond: Float,
    isSelected: Boolean,
    isMultiSelected: Boolean,
    multiSelectMode: Boolean,
    isAudio: Boolean,
    onTap: () -> Unit,
    onTrim: (Tick, Tick) -> Unit
) {
    val density = LocalDensity.current
    val xDp = (clip.startTick.toSeconds().toFloat() * pxPerSecond).dp
    val wDp = (clip.durationTick.toSeconds().toFloat() * pxPerSecond).dp.coerceAtLeast(36.dp)

    var thumb by remember(source?.uriString, clip.sourceInTick) { mutableStateOf<Bitmap?>(null) }
    var peaks by remember(source?.id) { mutableStateOf<List<Float>>(emptyList()) }

    LaunchedEffect(source?.uriString, clip.sourceInTick, isAudio) {
        if (source == null || source.isMissing) return@LaunchedEffect
        if (isAudio) {
            peaks = prober.getWaveformPeaks(source.id, source.uriString)
        } else if (source.kind == MediaKind.VIDEO) {
            thumb = prober.getThumbnail(source.uriString, clip.sourceInTick.toMicros())
        }
    }

    Box(
        modifier = Modifier
            .offset(x = xDp)
            .width(wDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(clip.accentHex).copy(alpha = if (isAudio) 0.28f else 0.36f))
            .border(
                width = if (isSelected || isMultiSelected) 2.dp else 1.dp,
                color = if (isSelected || isMultiSelected) Color.White else Color(clip.accentHex),
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onTap)
    ) {
        if (!isAudio && thumb != null) {
            Image(
                bitmap = thumb!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.6f,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (isAudio && peaks.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 4.dp)) {
                val midY = size.height / 2f
                val step = size.width / peaks.size
                peaks.forEachIndexed { idx, amp ->
                    val h = (size.height * 0.85f * amp).coerceAtLeast(3f)
                    drawLine(
                        color = FilmCraftColors.TealAudio.copy(alpha = 0.85f),
                        start = Offset(idx * step, midY - h / 2f),
                        end = Offset(idx * step, midY + h / 2f),
                        strokeWidth = 2.5f
                    )
                }
            }
        }

        Text(
            text = if (clip.speed != 1f) "${clip.label} (${clip.speed}x)" else clip.label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )

        if (multiSelectMode && isMultiSelected) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "Selected",
                tint = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(16.dp)
            )
        }

        // 48dp touch-friendly trim handles when selected
        if (isSelected && !multiSelectMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(22.dp)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = 0.9f))
                    .pointerInput(clip.id, pxPerSecond) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            val dt = Tick.fromSeconds(((drag.x / density.density) / pxPerSecond).toDouble())
                            val ns = (clip.startTick + dt).coerceAtLeast(Tick.ZERO)
                            val nd = clip.durationTick - (ns - clip.startTick)
                            if (nd >= Tick.fromMillis(250)) onTrim(ns, nd)
                        }
                    }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(22.dp)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = 0.9f))
                    .pointerInput(clip.id, pxPerSecond) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            val dt = Tick.fromSeconds(((drag.x / density.density) / pxPerSecond).toDouble())
                            val nd = clip.durationTick + dt
                            if (nd >= Tick.fromMillis(250)) onTrim(clip.startTick, nd)
                        }
                    }
            )
        }
    }
}
