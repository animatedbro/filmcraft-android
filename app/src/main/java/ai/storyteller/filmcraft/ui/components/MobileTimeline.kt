package ai.storyteller.filmcraft.ui.components

import ai.storyteller.filmcraft.engine.Tick
import ai.storyteller.filmcraft.engine.Timecode
import ai.storyteller.filmcraft.media.MediaProber
import ai.storyteller.filmcraft.model.*
import ai.storyteller.filmcraft.ui.theme.FilmCraftColors
import ai.storyteller.filmcraft.ui.theme.JetBrainsMonoFamily
import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun MobileTimeline(
    sequence: Sequence,
    mediaPool: List<MediaAsset>,
    prober: MediaProber,
    playheadTick: Tick,
    selectedClipId: String?,
    onSeek: (Tick) -> Unit,
    onSelectClip: (String?) -> Unit,
    onTrimClip: (String, Tick, Tick) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var pxPerSecond by remember { mutableFloatStateOf(72f) }
    val scrollState = rememberScrollState()

    val totalSec = sequence.totalDurationTick().toSeconds().toFloat().coerceAtLeast(10f)
    val contentWidthDp = ((totalSec + 4f) * pxPerSecond).dp

    val zoomState = rememberTransformableState { zoomChange, _, _ ->
        pxPerSecond = (pxPerSecond * zoomChange).coerceIn(28f, 220f)
    }

    val playheadXdp = (playheadTick.toSeconds().toFloat() * pxPerSecond).dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(FilmCraftColors.BgTrack)
            .transformable(state = zoomState)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Fixed Track Headers on left
            Column(
                modifier = Modifier
                    .width(42.dp)
                    .fillMaxHeight()
                    .background(FilmCraftColors.BgPanel)
                    .border(0.5.dp, FilmCraftColors.BorderSubtle)
            ) {
                Box(modifier = Modifier.height(26.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("TC", fontSize = 9.sp, fontFamily = JetBrainsMonoFamily, color = FilmCraftColors.TextMuted)
                }
                TrackBadge("T1", FilmCraftColors.AmberMarker, 30.dp)
                TrackBadge("V1", FilmCraftColors.VioletPrimary, 66.dp)
                TrackBadge("A1", FilmCraftColors.TealAudio, 52.dp)
            }

            // Scrollable Timeline Tracks + Playhead
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(scrollState)
            ) {
                Box(modifier = Modifier.width(contentWidthDp).fillMaxHeight()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // 1. Timecode Ruler (tap or drag to scrub smoothly)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .background(FilmCraftColors.BgPanel)
                                .pointerInput(pxPerSecond) {
                                    detectTapGestures { offset ->
                                        val sec = (offset.x / density.density) / pxPerSecond
                                        onSeek(Tick.fromSeconds(sec.toDouble().coerceAtLeast(0.0)))
                                    }
                                }
                                .pointerInput(pxPerSecond) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        val sec = (change.position.x / density.density) / pxPerSecond
                                        onSeek(Tick.fromSeconds(sec.toDouble().coerceAtLeast(0.0)))
                                    }
                                }
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stepSec = if (pxPerSecond < 45f) 5 else if (pxPerSecond < 95f) 2 else 1
                                val maxSec = totalSec.toInt() + 4
                                for (s in 0..maxSec) {
                                    val x = s * pxPerSecond * density.density
                                    val isMajor = s % stepSec == 0
                                    drawLine(
                                        color = if (isMajor) FilmCraftColors.TextSecondary else FilmCraftColors.BorderSubtle,
                                        start = Offset(x, if (isMajor) 10f else 18f),
                                        end = Offset(x, size.height),
                                        strokeWidth = if (isMajor) 2f else 1f
                                    )
                                }
                            }
                            // Markers on ruler
                            sequence.markers.forEach { marker ->
                                val mx = (marker.tick.toSeconds().toFloat() * pxPerSecond).dp
                                Box(
                                    modifier = Modifier
                                        .offset(x = mx - 5.dp, y = 2.dp)
                                        .size(10.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color(marker.colorHex))
                                        .clickable { onSeek(marker.tick) }
                                )
                            }
                        }

                        // 2. Titles & Captions Lane (T1)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp)
                                .background(FilmCraftColors.BgObsidian.copy(alpha = 0.6f))
                        ) {
                            sequence.titles.forEach { title ->
                                val x = (title.startTick.toSeconds().toFloat() * pxPerSecond).dp
                                val w = (title.durationTick.toSeconds().toFloat() * pxPerSecond).dp.coerceAtLeast(24.dp)
                                Box(
                                    modifier = Modifier
                                        .offset(x = x, y = 3.dp)
                                        .width(w)
                                        .height(24.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color(0xFF78350F))
                                        .border(1.dp, FilmCraftColors.AmberMarker, RoundedCornerShape(5.dp))
                                        .clickable { onSeek(title.startTick) }
                                        .padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = title.text,
                                        fontSize = 10.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // 3. Video Lane (V1)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(66.dp)
                                .padding(vertical = 3.dp)
                        ) {
                            sequence.videoClips.forEach { clip ->
                                val asset = mediaPool.find { it.id == clip.mediaAssetId }
                                TimelineClipBlock(
                                    clip = clip,
                                    asset = asset,
                                    prober = prober,
                                    pxPerSecond = pxPerSecond,
                                    isSelected = clip.id == selectedClipId,
                                    isAudio = false,
                                    onSelect = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectClip(clip.id)
                                    },
                                    onTrim = { newStart, newDur -> onTrimClip(clip.id, newStart, newDur) }
                                )
                            }
                        }

                        // 4. Audio Lane (A1)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .padding(vertical = 3.dp)
                        ) {
                            sequence.audioClips.forEach { clip ->
                                TimelineClipBlock(
                                    clip = clip,
                                    asset = null,
                                    prober = prober,
                                    pxPerSecond = pxPerSecond,
                                    isSelected = clip.id == selectedClipId,
                                    isAudio = true,
                                    onSelect = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectClip(clip.id)
                                    },
                                    onTrim = { newStart, newDur -> onTrimClip(clip.id, newStart, newDur) }
                                )
                            }
                        }
                    }

                    // Playhead vertical line + handle
                    Box(
                        modifier = Modifier
                            .offset(x = playheadXdp - 1.dp)
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(Color.White)
                    )
                    Box(
                        modifier = Modifier
                            .offset(x = playheadXdp - 7.dp, y = 0.dp)
                            .size(width = 14.dp, height = 14.dp)
                            .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(FilmCraftColors.VioletBright)
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackBadge(label: String, color: Color, height: Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .border(0.5.dp, FilmCraftColors.BorderSubtle),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFamily,
            color = color
        )
    }
}

@Composable
private fun TimelineClipBlock(
    clip: TimelineClip,
    asset: MediaAsset?,
    prober: MediaProber,
    pxPerSecond: Float,
    isSelected: Boolean,
    isAudio: Boolean,
    onSelect: () -> Unit,
    onTrim: (Tick, Tick) -> Unit
) {
    val density = LocalDensity.current
    val xDp = (clip.startTick.toSeconds().toFloat() * pxPerSecond).dp
    val wDp = (clip.durationTick.toSeconds().toFloat() * pxPerSecond).dp.coerceAtLeast(36.dp)

    var thumbBitmap by remember(asset?.uriString, clip.sourceInTick) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(asset?.uriString, clip.sourceInTick) {
        if (asset != null && !asset.isDemoAsset && asset.kind == MediaKind.VIDEO) {
            thumbBitmap = prober.getThumbnail(asset.uriString, clip.sourceInTick.toMillis() * 1000L)
        }
    }

    Box(
        modifier = Modifier
            .offset(x = xDp)
            .width(wDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(7.dp))
            .background(Color(clip.accentHex).copy(alpha = if (isAudio) 0.28f else 0.36f))
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) FilmCraftColors.VioletBright else Color(clip.accentHex),
                shape = RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onSelect)
    ) {
        if (!isAudio && thumbBitmap != null) {
            Image(
                bitmap = thumbBitmap!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.55f,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isAudio) {
            // Smooth procedural waveform visualization
            Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 6.dp)) {
                val bars = (size.width / 5f).toInt().coerceIn(8, 180)
                val midY = size.height / 2f
                for (i in 0 until bars) {
                    val norm = abs(sin(i * 0.45f + clip.id.hashCode() * 0.1f))
                    val barH = (size.height * 0.85f * norm).coerceAtLeast(4f)
                    val bx = i * (size.width / bars)
                    drawLine(
                        color = FilmCraftColors.TealAudio.copy(alpha = 0.85f),
                        start = Offset(bx, midY - barH / 2f),
                        end = Offset(bx, midY + barH / 2f),
                        strokeWidth = 2.5f
                    )
                }
            }
        }

        // Label pill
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

        // Thumb-friendly In/Out Trim Handles when selected
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(18.dp)
                    .fillMaxHeight()
                    .background(FilmCraftColors.VioletPrimary.copy(alpha = 0.85f))
                    .pointerInput(clip.id, pxPerSecond) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaSec = (dragAmount.x / density.density) / pxPerSecond
                            val deltaTick = Tick.fromSeconds(deltaSec.toDouble())
                            val newStart = (clip.startTick + deltaTick).coerceAtLeast(Tick.ZERO)
                            val newDur = (clip.durationTick - (newStart - clip.startTick))
                            if (newDur > Tick.fromMillis(250)) {
                                onTrim(newStart, newDur)
                            }
                        }
                    }
            )

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(18.dp)
                    .fillMaxHeight()
                    .background(FilmCraftColors.VioletPrimary.copy(alpha = 0.85f))
                    .pointerInput(clip.id, pxPerSecond) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaSec = (dragAmount.x / density.density) / pxPerSecond
                            val newDur = clip.durationTick + Tick.fromSeconds(deltaSec.toDouble())
                            if (newDur > Tick.fromMillis(250)) {
                                onTrim(clip.startTick, newDur)
                            }
                        }
                    }
            )
        }
    }
}
