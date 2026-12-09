package ai.storyteller.filmcraft.ui.components

import ai.storyteller.filmcraft.engine.Tick
import ai.storyteller.filmcraft.engine.Timecode
import ai.storyteller.filmcraft.media.ColorMatrixHelper
import ai.storyteller.filmcraft.model.*
import ai.storyteller.filmcraft.ui.theme.FilmCraftColors
import ai.storyteller.filmcraft.ui.theme.InterFontFamily
import ai.storyteller.filmcraft.ui.theme.JetBrainsMonoFamily
import ai.storyteller.filmcraft.ui.theme.NotoSerifFamily
import android.graphics.ColorMatrixColorFilter as AndroidColorMatrixColorFilter
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlin.math.cos
import kotlin.math.sin

@OptIn(UnstableApi::class)
@Composable
fun ProgramMonitor(
    sequence: Sequence,
    mediaPool: List<MediaAsset>,
    playheadTick: Tick,
    isPlaying: Boolean,
    shuttleSpeed: Float,
    showSafeGuides: Boolean,
    exoPlayer: ExoPlayer,
    onTogglePlay: () -> Unit,
    onStepFrames: (Int) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSafeGuides: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeClip = remember(sequence.videoClips, playheadTick) {
        sequence.videoClips.firstOrNull { playheadTick >= it.startTick && playheadTick < it.endTick }
    }
    val activeAsset = remember(activeClip, mediaPool) {
        activeClip?.let { c -> mediaPool.find { it.id == c.mediaAssetId } }
    }
    val activeTitles = remember(sequence.titles, playheadTick) {
        sequence.titles.filter { playheadTick >= it.startTick && playheadTick < it.endTick }
    }
    val activeCaption = remember(sequence.captions, playheadTick) {
        sequence.captions.firstOrNull { playheadTick >= it.startTick && playheadTick < it.endTick }
    }

    val colorMatrix = remember(activeClip?.colorGrade) {
        activeClip?.let { ColorMatrixHelper.buildColorMatrix(it.colorGrade) } ?: ColorMatrix()
    }
    val transform = activeClip?.transform ?: MotionTransform()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(FilmCraftColors.BgObsidian),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Video Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .aspectRatio(sequence.aspectRatio.ratio, matchHeightConstraintsFirst = true)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black)
                    .border(1.dp, FilmCraftColors.BorderSubtle, RoundedCornerShape(10.dp))
                    .clipToBounds()
            ) {
                val isRealVideo = activeAsset != null && !activeAsset.isDemoAsset && activeAsset.kind == MediaKind.VIDEO

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = transform.scale
                            scaleY = transform.scale
                            translationX = transform.posX * size.width * 0.5f
                            translationY = transform.posY * size.height * 0.5f
                            rotationZ = transform.rotationDeg
                            alpha = transform.opacity
                        }
                ) {
                    if (isRealVideo) {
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
                    } else {
                        // Synthesized GPU-smooth demo preview for Apollo 11 or empty state
                        DemoSpaceCanvas(
                            clip = activeClip,
                            playheadTick = playheadTick,
                            colorFilter = ColorFilter.colorMatrix(colorMatrix),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Vignette overlay
                val vignette = activeClip?.colorGrade?.vignette ?: 0f
                if (vignette > 0.01f && activeClip?.colorGrade?.enabled == true) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = (vignette * 0.85f).coerceIn(0f, 0.9f))),
                                center = center,
                                radius = size.maxDimension * 0.72f
                            )
                        )
                    }
                }

                // Title Overlays
                activeTitles.forEach { title ->
                    val fontFamily = when (title.fontStyle) {
                        TitleFontStyle.INTER -> InterFontFamily
                        TitleFontStyle.NOTO_SERIF -> NotoSerifFamily
                        TitleFontStyle.JETBRAINS_MONO -> JetBrainsMonoFamily
                    }
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title.text,
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = (title.fontSizeSp * 0.75f).sp,
                            color = Color(title.colorHex),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .graphicsLayer {
                                    translationX = (title.posX - 0.5f) * 200f
                                    translationY = (title.posY - 0.5f) * 260f
                                }
                                .background(Color(title.backgroundHex), RoundedCornerShape(6.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // Active Caption Subtitle
                if (activeCaption != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .background(Color(0xCC09090D), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = activeCaption.text,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontFamily = InterFontFamily,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Safe-area broadcast guides
                if (showSafeGuides) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val actionInsetX = size.width * 0.05f
                        val actionInsetY = size.height * 0.05f
                        val titleInsetX = size.width * 0.10f
                        val titleInsetY = size.height * 0.10f
                        drawRect(
                            color = Color.White.copy(alpha = 0.35f),
                            topLeft = Offset(actionInsetX, actionInsetY),
                            size = Size(size.width - actionInsetX * 2, size.height - actionInsetY * 2),
                            style = Stroke(width = 1.5f)
                        )
                        drawRect(
                            color = FilmCraftColors.VioletBright.copy(alpha = 0.45f),
                            topLeft = Offset(titleInsetX, titleInsetY),
                            size = Size(size.width - titleInsetX * 2, size.height - titleInsetY * 2),
                            style = Stroke(width = 1.5f)
                        )
                    }
                }
            }
        }

        // Ergonomic Transport Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Exact SMPTE Timecode
            Column {
                Text(
                    text = Timecode.format(playheadTick, sequence.frameRate),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 13.sp,
                    color = FilmCraftColors.VioletBright
                )
                Text(
                    text = "DUR ${Timecode.format(sequence.totalDurationTick(), sequence.frameRate)}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = FilmCraftColors.TextMuted
                )
            }

            // Center Playback Controls (48dp touch targets)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = { onStepFrames(-1) }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous frame", tint = FilmCraftColors.TextPrimary)
                }

                Surface(
                    shape = CircleShape,
                    color = FilmCraftColors.VioletPrimary,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePlay)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                IconButton(onClick = { onStepFrames(1) }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next frame", tint = FilmCraftColors.TextPrimary)
                }
            }

            // Right utility chips (Shuttle speed & Safe guides)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = FilmCraftColors.BgElevated,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onCycleSpeed)
                ) {
                    Text(
                        text = "${shuttleSpeed}x",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = FilmCraftColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                IconButton(onClick = onToggleSafeGuides, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.GridOn,
                        contentDescription = "Safe guides",
                        tint = if (showSafeGuides) FilmCraftColors.VioletBright else FilmCraftColors.TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DemoSpaceCanvas(
    clip: TimelineClip?,
    playheadTick: Tick,
    colorFilter: ColorFilter,
    modifier: Modifier = Modifier
) {
    val t = playheadTick.toSeconds().toFloat()
    val isOrbit = clip?.mediaAssetId == "demo-orbit"

    Canvas(modifier = modifier) {
        if (clip == null) {
            drawRect(Color(0xFF0A0A0F))
            return@Canvas
        }

        // Deep space sky gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = if (isOrbit) {
                    listOf(Color(0xFF030712), Color(0xFF0C1B33), Color(0xFF1E3A5F))
                } else {
                    listOf(Color(0xFF090D16), Color(0xFF1D263B), Color(0xFF3E2723))
                }
            ),
            colorFilter = colorFilter
        )

        // Stars
        for (i in 0 until 28) {
            val sx = ((i * 73 + 19) % 100) / 100f * size.width
            val sy = ((i * 41 + 7) % 65) / 100f * size.height
            drawCircle(
                color = Color.White.copy(alpha = 0.55f),
                radius = if (i % 4 == 0) 2.2f else 1.2f,
                center = Offset(sx, sy),
                colorFilter = colorFilter
            )
        }

        if (isOrbit) {
            // Curved Earth horizon
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF38BDF8), Color(0xFF0284C7), Color(0xFF0F172A)),
                    center = Offset(size.width * 0.5f, size.height * 1.45f),
                    radius = size.height * 1.15f
                ),
                radius = size.height * 1.08f,
                center = Offset(size.width * 0.5f + sin(t * 0.4f) * 18f, size.height * 1.45f),
                colorFilter = colorFilter
            )
        } else {
            // Saturn V Launch plume + rocket silhouette
            val lift = ((t % 5f) / 5f) * size.height * 0.38f
            val rx = size.width * 0.5f
            val ry = size.height * 0.68f - lift

            // Exhaust glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFDE047), Color(0xFFF97316), Color.Transparent),
                    center = Offset(rx, ry + 55f),
                    radius = 90f
                ),
                radius = 90f,
                center = Offset(rx, ry + 55f),
                colorFilter = colorFilter
            )
            // Rocket body
            drawRect(
                color = Color(0xFFE5E7EB),
                topLeft = Offset(rx - 8f, ry - 48f),
                size = Size(16f, 92f),
                colorFilter = colorFilter
            )
            // Launch pad tower
            drawRect(
                color = Color(0xFF4B5563),
                topLeft = Offset(rx - 52f, size.height * 0.48f),
                size = Size(18f, size.height * 0.52f),
                colorFilter = colorFilter
            )
        }
    }
}
