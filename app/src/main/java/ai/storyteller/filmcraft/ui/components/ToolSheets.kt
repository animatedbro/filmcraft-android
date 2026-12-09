package ai.storyteller.filmcraft.ui.components

import ai.storyteller.filmcraft.engine.FrameRate
import ai.storyteller.filmcraft.engine.HistorySnapshot
import ai.storyteller.filmcraft.engine.Timecode
import ai.storyteller.filmcraft.model.*
import ai.storyteller.filmcraft.ui.EditorToolTab
import ai.storyteller.filmcraft.ui.EditorViewModel
import ai.storyteller.filmcraft.ui.theme.FilmCraftColors
import ai.storyteller.filmcraft.ui.theme.JetBrainsMonoFamily
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun ToolInspectorSheet(
    tab: EditorToolTab,
    project: FilmCraftProject,
    selectedClip: TimelineClip?,
    viewModel: EditorViewModel,
    onImportMedia: () -> Unit,
    onShareSrt: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 210.dp, max = 300.dp),
        color = FilmCraftColors.BgPanel,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        tonalElevation = 6.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sheet Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tab.label.uppercase(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = FilmCraftColors.VioletBright
                )
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close panel", tint = FilmCraftColors.TextSecondary)
                }
            }
            HorizontalDivider(color = FilmCraftColors.BorderSubtle, thickness = 0.5.dp)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                when (tab) {
                    EditorToolTab.EDIT -> EditPanel(project, selectedClip, viewModel)
                    EditorToolTab.COLOR -> ColorPanel(selectedClip, viewModel)
                    EditorToolTab.EFFECTS -> EffectsPanel(selectedClip, viewModel)
                    EditorToolTab.AUDIO -> AudioPanel(selectedClip, viewModel)
                    EditorToolTab.TEXT -> TextCaptionsPanel(project.activeSequence, viewModel, onShareSrt)
                    EditorToolTab.MEDIA -> MediaBinsPanel(project.mediaPool, viewModel, onImportMedia)
                }
            }
        }
    }
}

@Composable
private fun EditPanel(
    project: FilmCraftProject,
    selectedClip: TimelineClip?,
    viewModel: EditorViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Primary Edit Actions Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ActionPill(Icons.Rounded.ContentCut, "Split", Modifier.weight(1f)) {
                viewModel.splitSelectedAtPlayhead()
            }
            ActionPill(Icons.Rounded.ContentCopy, "Duplicate", Modifier.weight(1f)) {
                viewModel.duplicateSelected()
            }
            ActionPill(Icons.Rounded.BookmarkAdd, "Marker", Modifier.weight(1f)) {
                viewModel.addMarkerAtPlayhead()
            }
            ActionPill(Icons.Rounded.DeleteSweep, "Delete", Modifier.weight(1f), tint = FilmCraftColors.RoseDanger) {
                viewModel.rippleDeleteSelected()
            }
        }

        // Clip Speed
        if (selectedClip != null) {
            Text("Clip Speed: ${selectedClip.speed}x", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.5f, 1.0f, 1.5f, 2.0f, 4.0f).forEach { spd ->
                    SelectableChip(
                        label = "${spd}x",
                        selected = abs(selectedClip.speed - spd) < 0.05f,
                        onClick = { viewModel.setSelectedSpeed(spd) }
                    )
                }
            }
        }

        // Sequence Aspect Ratio & Frame Rate
        Text("Canvas Aspect Ratio", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AspectRatioPreset.entries.forEach { preset ->
                SelectableChip(
                    label = preset.label,
                    selected = project.activeSequence.aspectRatio == preset,
                    onClick = { viewModel.setAspectRatio(preset) }
                )
            }
        }

        Text("Frame Rate", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FrameRate.PRESETS.forEach { fps ->
                SelectableChip(
                    label = "${fps.label} fps",
                    selected = project.activeSequence.frameRate == fps,
                    onClick = { viewModel.setFrameRate(fps) }
                )
            }
        }

        // History Preview
        val history: List<HistorySnapshot> = viewModel.historyList().take(5)
        if (history.isNotEmpty()) {
            Text("Recent History", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
            history.forEach { item ->
                Text(
                    text = "• ${item.actionLabel}",
                    fontSize = 12.sp,
                    color = FilmCraftColors.TextMuted
                )
            }
        }
    }
}

@Composable
private fun ColorPanel(selectedClip: TimelineClip?, viewModel: EditorViewModel) {
    if (selectedClip == null) {
        Text("Select a video clip on V1 to color grade.", color = FilmCraftColors.TextMuted, fontSize = 13.sp)
        return
    }
    val grade = selectedClip.colorGrade

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Enable Color Grade", fontSize = 13.sp, color = FilmCraftColors.TextPrimary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { viewModel.updateSelectedColorGrade(ColorGrade()) }) {
                    Text("Reset", fontSize = 12.sp, color = FilmCraftColors.VioletBright)
                }
                Switch(
                    checked = grade.enabled,
                    onCheckedChange = { viewModel.updateSelectedColorGrade(grade.copy(enabled = it)) }
                )
            }
        }

        // Live Luma Waveform Scope
        LumaWaveformScope(grade = grade)

        Text("Creative Looks", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CreativeLook.entries.forEach { look ->
                SelectableChip(
                    label = look.label,
                    selected = grade.creativeLook == look,
                    onClick = { viewModel.updateSelectedColorGrade(grade.copy(creativeLook = look)) }
                )
            }
        }

        if (grade.creativeLook != CreativeLook.NONE) {
            LabeledSlider("Look Intensity", grade.lookIntensity, 0f..1f) {
                viewModel.updateSelectedColorGrade(grade.copy(lookIntensity = it))
            }
        }

        LabeledSlider("Exposure", grade.exposure, -2f..2f) {
            viewModel.updateSelectedColorGrade(grade.copy(exposure = it))
        }
        LabeledSlider("Contrast", grade.contrast, 0.5f..1.8f) {
            viewModel.updateSelectedColorGrade(grade.copy(contrast = it))
        }
        LabeledSlider("Saturation", grade.saturation, 0f..2f) {
            viewModel.updateSelectedColorGrade(grade.copy(saturation = it))
        }
        LabeledSlider("Temperature", grade.temperature, -1f..1f) {
            viewModel.updateSelectedColorGrade(grade.copy(temperature = it))
        }
        LabeledSlider("Tint", grade.tint, -1f..1f) {
            viewModel.updateSelectedColorGrade(grade.copy(tint = it))
        }
        LabeledSlider("Vignette", grade.vignette, 0f..1f) {
            viewModel.updateSelectedColorGrade(grade.copy(vignette = it))
        }
    }
}

@Composable
private fun LumaWaveformScope(grade: ColorGrade) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF07090D))
            .border(0.5.dp, FilmCraftColors.BorderSubtle, RoundedCornerShape(8.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val cols = 48
            val expShift = grade.exposure * 0.18f
            val contrast = grade.contrast
            for (i in 0 until cols) {
                val base = 0.5f + 0.25f * sin(i * 0.35f)
                val graded = ((base - 0.5f) * contrast + 0.5f + expShift).coerceIn(0.05f, 0.95f)
                val x = (i.toFloat() / cols) * size.width
                val y = size.height * (1f - graded)
                drawCircle(
                    color = FilmCraftColors.EmeraldOk.copy(alpha = 0.85f),
                    radius = 2.5f,
                    center = Offset(x, y)
                )
            }
        }
        Text(
            text = "LUMA SCOPE (32-BIT LINEAR)",
            fontSize = 9.sp,
            fontFamily = JetBrainsMonoFamily,
            color = FilmCraftColors.TextMuted,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
        )
    }
}

@Composable
private fun EffectsPanel(selectedClip: TimelineClip?, viewModel: EditorViewModel) {
    if (selectedClip == null) {
        Text("Select a clip to adjust Motion & Transitions.", color = FilmCraftColors.TextMuted, fontSize = 13.sp)
        return
    }
    val tr = selectedClip.transform

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("In-Transition", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TransitionType.entries.forEach { tType ->
                SelectableChip(
                    label = tType.label,
                    selected = selectedClip.transitionIn.type == tType,
                    onClick = { viewModel.setSelectedTransitionIn(TransitionSpec(tType, 500L)) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Motion & Opacity", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
            TextButton(onClick = { viewModel.updateSelectedTransform(MotionTransform()) }) {
                Text("Reset", fontSize = 12.sp, color = FilmCraftColors.VioletBright)
            }
        }

        LabeledSlider("Scale", tr.scale, 0.25f..3.0f) {
            viewModel.updateSelectedTransform(tr.copy(scale = it))
        }
        LabeledSlider("Position X", tr.posX, -1f..1f) {
            viewModel.updateSelectedTransform(tr.copy(posX = it))
        }
        LabeledSlider("Position Y", tr.posY, -1f..1f) {
            viewModel.updateSelectedTransform(tr.copy(posY = it))
        }
        LabeledSlider("Rotation", tr.rotationDeg, -180f..180f) {
            viewModel.updateSelectedTransform(tr.copy(rotationDeg = it))
        }
        LabeledSlider("Opacity", tr.opacity, 0f..1f) {
            viewModel.updateSelectedTransform(tr.copy(opacity = it))
        }
    }
}

@Composable
private fun AudioPanel(selectedClip: TimelineClip?, viewModel: EditorViewModel) {
    if (selectedClip == null) {
        Text("Select a clip to mix audio.", color = FilmCraftColors.TextMuted, fontSize = 13.sp)
        return
    }
    val audio = selectedClip.audio

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // BS.1770 / EBU R128 Style Loudness Meter
        val normLevel = ((audio.volumeDb + 36f) / 48f).coerceIn(0f, 1f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(FilmCraftColors.BgObsidian)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("BS.1770 LOUDNESS", fontSize = 10.sp, fontFamily = JetBrainsMonoFamily, color = FilmCraftColors.TextMuted)
                Text(
                    text = if (audio.muted) "MUTED" else "${"%.1f".format(-14.0f + audio.volumeDb)} LUFS",
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFamily,
                    color = FilmCraftColors.TealAudio
                )
            }
            LinearProgressIndicator(
                progress = { if (audio.muted) 0f else normLevel },
                color = if (audio.volumeDb > 3f) FilmCraftColors.RoseDanger else FilmCraftColors.TealAudio,
                trackColor = FilmCraftColors.BgElevated,
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectableChip(label = if (audio.muted) "Unmute" else "Mute", selected = audio.muted) {
                viewModel.updateSelectedAudio(audio.copy(muted = !audio.muted))
            }
            SelectableChip(label = "Solo", selected = audio.solo) {
                viewModel.updateSelectedAudio(audio.copy(solo = !audio.solo))
            }
        }

        LabeledSlider("Gain (dB)", audio.volumeDb, -36f..12f) {
            viewModel.updateSelectedAudio(audio.copy(volumeDb = it))
        }
        LabeledSlider("Fade In (ms)", audio.fadeInMs.toFloat(), 0f..2000f) {
            viewModel.updateSelectedAudio(audio.copy(fadeInMs = it.toLong()))
        }
        LabeledSlider("Fade Out (ms)", audio.fadeOutMs.toFloat(), 0f..2000f) {
            viewModel.updateSelectedAudio(audio.copy(fadeOutMs = it.toLong()))
        }
    }
}

@Composable
private fun TextCaptionsPanel(
    sequence: Sequence,
    viewModel: EditorViewModel,
    onShareSrt: (String) -> Unit
) {
    var titleInput by remember { mutableStateOf("") }
    var captionInput by remember { mutableStateOf("") }
    var selectedFont by remember { mutableStateOf(TitleFontStyle.INTER) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Add Title Overlay", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TitleFontStyle.entries.forEach { font ->
                SelectableChip(font.label, selectedFont == font) { selectedFont = font }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                placeholder = { Text("Enter title text…", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    viewModel.addTitle(titleInput, selectedFont)
                    titleInput = ""
                }
            ) { Text("Add") }
        }

        HorizontalDivider(color = FilmCraftColors.BorderSubtle, thickness = 0.5.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Captions (${sequence.captions.size})", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
            TextButton(onClick = { onShareSrt(viewModel.exportSrtText()) }) {
                Text("Export .SRT", fontSize = 12.sp, color = FilmCraftColors.VioletBright)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = captionInput,
                onValueChange = { captionInput = it },
                placeholder = { Text("Caption at playhead…", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    viewModel.addCaption(captionInput)
                    captionInput = ""
                }
            ) { Text("Add") }
        }

        sequence.captions.forEach { cap ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(FilmCraftColors.BgElevated)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(Timecode.formatCompact(cap.startTick), fontSize = 10.sp, fontFamily = JetBrainsMonoFamily, color = FilmCraftColors.VioletBright)
                    Text(cap.text, fontSize = 12.sp, color = FilmCraftColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { viewModel.deleteCaption(cap.id) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Delete caption", tint = FilmCraftColors.TextMuted, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun MediaBinsPanel(
    mediaPool: List<MediaAsset>,
    viewModel: EditorViewModel,
    onImportMedia: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onImportMedia,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = FilmCraftColors.VioletPrimary)
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Import Video, Photo, or Audio from Phone")
        }

        mediaPool.forEach { asset ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(FilmCraftColors.BgElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(asset.displayName, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = FilmCraftColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${asset.kind.name} • ${Timecode.formatCompact(asset.durationTick)}",
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFamily,
                        color = FilmCraftColors.TextMuted
                    )
                }
                val targetTrack = if (asset.kind == MediaKind.AUDIO) TrackType.AUDIO else TrackType.VIDEO
                FilledTonalButton(onClick = { viewModel.placeAssetOnTimeline(asset, targetTrack) }) {
                    Text("+ ${targetTrack.label}", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = FilmCraftColors.TextPrimary,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        color = FilmCraftColors.BgElevated,
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(2.dp))
            Text(label, fontSize = 11.sp, color = tint)
        }
    }
}

@Composable
private fun SelectableChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) FilmCraftColors.VioletPrimary else FilmCraftColors.BgElevated,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else FilmCraftColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
            Text("%.2f".format(value), fontSize = 12.sp, fontFamily = JetBrainsMonoFamily, color = FilmCraftColors.TextPrimary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = FilmCraftColors.VioletBright,
                activeTrackColor = FilmCraftColors.VioletPrimary
            )
        )
    }
}
