package ai.storyteller.filmcraft.feature.editor.components

import ai.storyteller.filmcraft.core.model.*
import ai.storyteller.filmcraft.core.ui.theme.FilmCraftColors
import ai.storyteller.filmcraft.core.ui.theme.InterFontFamily
import ai.storyteller.filmcraft.core.ui.theme.JetBrainsMonoFamily
import ai.storyteller.filmcraft.core.ui.theme.NotoSerifFamily
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

@OptIn(UnstableApi::class)
@Composable
fun PreviewCanvas(
    sequence: Sequence,
    sources: List<MediaSourceRef>,
    playheadTick: Tick,
    isPlaying: Boolean,
    isLooping: Boolean,
    isFullscreen: Boolean,
    showSafeGuides: Boolean,
    selectedClip: MediaClip?,
    exoPlayer: ExoPlayer,
    onTogglePlay: () -> Unit,
    onStepFrames: (Int) -> Unit,
    onToggleLoop: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleSafeGuides: () -> Unit,
    onUpdateTransform: (MotionTransform) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeClip = remember(sequence.videoClips, playheadTick) {
        sequence.videoClips.firstOrNull { playheadTick >= it.startTick && playheadTick < it.endTick }
    }
    val activeSource = remember(activeClip, sources) {
        activeClip?.let { c -> sources.find { it.id == c.sourceId } }
    }
    val activeTexts = remember(sequence.textOverlays, playheadTick) {
        sequence.textOverlays.filter { playheadTick >= it.startTick && playheadTick < it.endTick }
    }
    val activeCaption = remember(sequence.captions, playheadTick) {
        sequence.captions.firstOrNull { playheadTick >= it.startTick && playheadTick < it.endTick }
    }

    val transform = activeClip?.transform ?: MotionTransform()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(FilmCraftColors.BgObsidian),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .aspectRatio(sequence.aspectRatio.ratio, matchHeightConstraintsFirst = true)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(sequence.backgroundHex))
                    .border(1.dp, FilmCraftColors.BorderSubtle, RoundedCornerShape(10.dp))
                    .clipToBounds()
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { onTogglePlay() })
                    }
                    .pointerInput(selectedClip?.id) {
                        detectTransformGestures { _, pan, zoom, rotation ->
                            val target = selectedClip ?: return@detectTransformGestures
                            val tr = target.transform
                            onUpdateTransform(
                                tr.copy(
                                    scale = (tr.scale * zoom).coerceIn(0.25f, 3.0f),
                                    posX = (tr.posX + pan.x / 300f).coerceIn(-1f, 1f),
                                    posY = (tr.posY + pan.y / 300f).coerceIn(-1f, 1f),
                                    rotationDeg = (tr.rotationDeg + rotation) % 360f
                                )
                            )
                        }
                    }
            ) {
                if (activeSource != null && !activeSource.isMissing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = if (transform.flipHorizontal) -transform.scale else transform.scale
                                scaleY = if (transform.flipVertical) -transform.scale else transform.scale
                                translationX = transform.posX * size.width * 0.5f
                                translationY = transform.posY * size.height * 0.5f
                                rotationZ = transform.rotationDeg
                                alpha = transform.opacity
                            }
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    player = exoPlayer
                                }
                            },
                            update = { view ->
                                if (view.player !== exoPlayer) view.player = exoPlayer
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (sequence.videoClips.isEmpty()) "Tap + on timeline to add video" else "Media offline",
                            fontSize = 12.sp,
                            color = FilmCraftColors.TextMuted
                        )
                    }
                }

                // Vignette preview
                val vig = activeClip?.colorGrade?.vignette ?: 0f
                if (vig > 0.01f && activeClip?.colorGrade?.enabled == true) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = (vig * 0.85f).coerceIn(0f, 0.9f))),
                                center = center,
                                radius = size.maxDimension * 0.72f
                            )
                        )
                    }
                }

                // Text Overlays
                activeTexts.forEach { title ->
                    val font = when (title.fontStyle) {
                        TitleFontStyle.INTER -> InterFontFamily
                        TitleFontStyle.NOTO_SERIF -> NotoSerifFamily
                        TitleFontStyle.JETBRAINS_MONO -> JetBrainsMonoFamily
                    }
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = title.text,
                            fontFamily = font,
                            fontWeight = FontWeight.Bold,
                            fontSize = (title.fontSizeSp * 0.75f).sp,
                            color = Color(title.colorHex),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .graphicsLayer {
                                    translationX = (title.posX - 0.5f) * 200f
                                    translationY = (title.posY - 0.5f) * 240f
                                }
                                .background(Color(title.backgroundHex), RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Captions
                if (activeCaption != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(12.dp)
                            .background(Color(0xCC09090D), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(activeCaption.text, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                }

                // Broadcast Safe-Area Guides
                if (showSafeGuides) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ax = size.width * 0.05f
                        val ay = size.height * 0.05f
                        val tx = size.width * 0.10f
                        val ty = size.height * 0.10f
                        drawRect(Color.White.copy(alpha = 0.35f), Offset(ax, ay), Size(size.width - ax * 2, size.height - ay * 2), style = Stroke(1.5f))
                        drawRect(FilmCraftColors.VioletBright.copy(alpha = 0.45f), Offset(tx, ty), Size(size.width - tx * 2, size.height - ty * 2), style = Stroke(1.5f))
                    }
                }
            }
        }

        // Transport Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${Timecode.formatCompact(playheadTick)} / ${Timecode.formatCompact(sequence.totalDurationTick())}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                color = FilmCraftColors.TextSecondary
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { onStepFrames(-1) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Step back 1 frame", tint = FilmCraftColors.TextPrimary)
                }
                FilledIconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.size(42.dp),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play"
                    )
                }
                IconButton(onClick = { onStepFrames(1) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Step forward 1 frame", tint = FilmCraftColors.TextPrimary)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleLoop, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Rounded.Repeat,
                        contentDescription = "Loop playback",
                        tint = if (isLooping) FilmCraftColors.VioletBright else FilmCraftColors.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onToggleSafeGuides, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Rounded.GridOn,
                        contentDescription = "Safe guides",
                        tint = if (showSafeGuides) FilmCraftColors.VioletBright else FilmCraftColors.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(36.dp)) {
                    Icon(
                        if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = "Fullscreen preview",
                        tint = FilmCraftColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
