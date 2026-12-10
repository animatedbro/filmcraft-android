package ai.storyteller.filmcraft.feature.editor.components

import ai.storyteller.filmcraft.core.model.*
import ai.storyteller.filmcraft.core.ui.components.ActionToolButton
import ai.storyteller.filmcraft.core.ui.components.LabeledSlider
import ai.storyteller.filmcraft.core.ui.components.SelectableChip
import ai.storyteller.filmcraft.core.ui.theme.FilmCraftColors
import ai.storyteller.filmcraft.core.ui.theme.JetBrainsMonoFamily
import ai.storyteller.filmcraft.feature.editor.state.EditorIntent
import ai.storyteller.filmcraft.feature.editor.state.EditorSheetType
import ai.storyteller.filmcraft.feature.editor.state.EditorState
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

/**
 * Context-aware horizontally scrollable bottom toolbar:
 * - Root tools when no clip is selected
 * - Clip tools when a clip is selected
 * - Bulk tools when multi-select mode is active
 */
@Composable
fun ContextBottomToolbar(
    state: EditorState,
    onIntent: (EditorIntent) -> Unit,
    onAddMedia: () -> Unit,
    onRequestMicAndRecord: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(64.dp)
            .background(FilmCraftColors.BgPanel)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (state.multiSelectMode) {
            ActionToolButton(Icons.Rounded.DeleteSweep, "Delete (${state.multiSelectedIds.size})", {
                onIntent(EditorIntent.BulkDeleteSelected)
            }, tint = FilmCraftColors.RoseDanger)
            ActionToolButton(Icons.Rounded.Close, "Done", { onIntent(EditorIntent.ToggleMultiSelectMode) })
            return@Row
        }

        val clip = state.selectedClip
        if (clip == null) {
            // Root tools
            ActionToolButton(Icons.Rounded.AddPhotoAlternate, "Add", onAddMedia)
            ActionToolButton(Icons.Rounded.ContentCut, "Split", { onIntent(EditorIntent.SplitAtPlayhead) })
            ActionToolButton(
                if (state.isRecordingVoiceover) Icons.Rounded.StopCircle else Icons.Rounded.Mic,
                if (state.isRecordingVoiceover) "Stop VO" else "Voiceover",
                onRequestMicAndRecord,
                tint = if (state.isRecordingVoiceover) FilmCraftColors.RoseDanger else FilmCraftColors.TextPrimary
            )
            ActionToolButton(Icons.Rounded.Title, "Text", { onIntent(EditorIntent.OpenSheet(EditorSheetType.TEXT_OVERLAY)) })
            ActionToolButton(Icons.Rounded.ClosedCaption, "Captions", { onIntent(EditorIntent.OpenSheet(EditorSheetType.CAPTIONS)) })
            ActionToolButton(Icons.Rounded.FilterVintage, "Filters", { onIntent(EditorIntent.OpenSheet(EditorSheetType.FILTERS)) })
            ActionToolButton(Icons.Rounded.Tune, "Adjust", { onIntent(EditorIntent.OpenSheet(EditorSheetType.COLOR_ADJUST)) })
            ActionToolButton(Icons.Rounded.AspectRatio, "Canvas", { onIntent(EditorIntent.OpenSheet(EditorSheetType.CANVAS_ASPECT)) })
            ActionToolButton(Icons.Rounded.BookmarkAdd, "Marker", { onIntent(EditorIntent.AddMarker("Marker")) })
            ActionToolButton(Icons.Rounded.Checklist, "Select", { onIntent(EditorIntent.ToggleMultiSelectMode) })
        } else {
            // Clip-selected tools
            ActionToolButton(Icons.Rounded.ContentCut, "Split", { onIntent(EditorIntent.SplitAtPlayhead) })
            ActionToolButton(Icons.Rounded.Speed, "Speed", { onIntent(EditorIntent.OpenSheet(EditorSheetType.SPEED)) })
            ActionToolButton(Icons.Rounded.VolumeUp, "Volume", { onIntent(EditorIntent.OpenSheet(EditorSheetType.AUDIO_MIX)) })
            ActionToolButton(Icons.Rounded.Tune, "Adjust", { onIntent(EditorIntent.OpenSheet(EditorSheetType.COLOR_ADJUST)) })
            ActionToolButton(Icons.Rounded.FilterVintage, "Filters", { onIntent(EditorIntent.OpenSheet(EditorSheetType.FILTERS)) })
            ActionToolButton(Icons.Rounded.AutoAwesomeMotion, "Transition", { onIntent(EditorIntent.OpenSheet(EditorSheetType.TRANSITION)) })
            ActionToolButton(Icons.Rounded.Animation, "Animate", { onIntent(EditorIntent.OpenSheet(EditorSheetType.ANIMATION)) })
            ActionToolButton(Icons.Rounded.CropRotate, "Transform", { onIntent(EditorIntent.OpenSheet(EditorSheetType.TRANSFORM_CROP)) })
            ActionToolButton(Icons.Rounded.Flip, "Flip", { onIntent(EditorIntent.FlipHorizontal) })
            ActionToolButton(Icons.Rounded.Rotate90DegreesCw, "Rotate", { onIntent(EditorIntent.Rotate90) })
            ActionToolButton(Icons.Rounded.PausePresentation, "Freeze", { onIntent(EditorIntent.FreezeFrame) })
            ActionToolButton(Icons.Rounded.Audiotrack, "Extract", { onIntent(EditorIntent.DetachAudio) })
            ActionToolButton(Icons.Rounded.ContentCopy, "Duplicate", { onIntent(EditorIntent.DuplicateSelected) })
            ActionToolButton(Icons.Rounded.DeleteOutline, "Delete", { onIntent(EditorIntent.DeleteSelected) }, tint = FilmCraftColors.RoseDanger)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContextualToolSheet(
    sheetType: EditorSheetType,
    state: EditorState,
    onIntent: (EditorIntent) -> Unit,
    onExportSrt: (String) -> Unit
) {
    val clip = state.selectedClip
    val seq = state.project?.sequence

    ModalBottomSheet(
        onDismissRequest = { onIntent(EditorIntent.OpenSheet(null)) },
        containerColor = FilmCraftColors.BgPanel
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (sheetType) {
                EditorSheetType.COLOR_ADJUST -> {
                    Text("Color & Basic Correction", style = MaterialTheme.typography.titleMedium)
                    if (clip == null) {
                        Text("Select a clip on the timeline to adjust.", color = FilmCraftColors.TextMuted)
                    } else {
                        val g = clip.colorGrade
                        // Compact Luma Waveform Scope
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF07090D))
                                .border(0.5.dp, FilmCraftColors.BorderSubtle, RoundedCornerShape(8.dp))
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                for (i in 0 until 40) {
                                    val base = 0.5f + 0.25f * sin(i * 0.35f)
                                    val graded = ((base - 0.5f) * g.contrast + 0.5f + g.exposure * 0.18f).coerceIn(0.05f, 0.95f)
                                    drawCircle(
                                        color = FilmCraftColors.EmeraldOk.copy(alpha = 0.85f),
                                        radius = 2.5f,
                                        center = Offset((i / 40f) * size.width, size.height * (1f - graded))
                                    )
                                }
                            }
                            Text("LUMA SCOPE", fontSize = 9.sp, fontFamily = JetBrainsMonoFamily, color = FilmCraftColors.TextMuted, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
                        }
                        LabeledSlider("Exposure", g.exposure, -2f..2f, { onIntent(EditorIntent.UpdateColorGrade(g.copy(exposure = it))) })
                        LabeledSlider("Contrast", g.contrast, 0.5f..1.8f, { onIntent(EditorIntent.UpdateColorGrade(g.copy(contrast = it))) })
                        LabeledSlider("Highlights", g.highlights, -1f..1f, { onIntent(EditorIntent.UpdateColorGrade(g.copy(highlights = it))) })
                        LabeledSlider("Shadows", g.shadows, -1f..1f, { onIntent(EditorIntent.UpdateColorGrade(g.copy(shadows = it))) })
                        LabeledSlider("Saturation", g.saturation, 0f..2f, { onIntent(EditorIntent.UpdateColorGrade(g.copy(saturation = it))) })
                        LabeledSlider("Temperature", g.temperature, -1f..1f, { onIntent(EditorIntent.UpdateColorGrade(g.copy(temperature = it))) })
                        LabeledSlider("Tint", g.tint, -1f..1f, { onIntent(EditorIntent.UpdateColorGrade(g.copy(tint = it))) })
                        LabeledSlider("Vignette", g.vignette, 0f..1f, { onIntent(EditorIntent.UpdateColorGrade(g.copy(vignette = it))) })
                    }
                }

                EditorSheetType.FILTERS -> {
                    Text("Creative Looks (GLSL)", style = MaterialTheme.typography.titleMedium)
                    if (clip == null) {
                        Text("Select a clip to apply a look.", color = FilmCraftColors.TextMuted)
                    } else {
                        val g = clip.colorGrade
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CreativeLook.entries.forEach { look ->
                                SelectableChip(look.label, g.creativeLook == look, {
                                    onIntent(EditorIntent.UpdateColorGrade(g.copy(creativeLook = look)))
                                })
                            }
                        }
                        if (g.creativeLook != CreativeLook.NONE) {
                            LabeledSlider("Look Intensity", g.lookIntensity, 0f..1f, {
                                onIntent(EditorIntent.UpdateColorGrade(g.copy(lookIntensity = it)))
                            })
                        }
                    }
                }

                EditorSheetType.SPEED -> {
                    Text("Clip Speed", style = MaterialTheme.typography.titleMedium)
                    if (clip != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 4.0f).forEach { s ->
                                SelectableChip("${s}x", abs(clip.speed - s) < 0.05f, { onIntent(EditorIntent.SetSpeed(s)) })
                            }
                        }
                    }
                }

                EditorSheetType.AUDIO_MIX -> {
                    Text("Audio & Volume", style = MaterialTheme.typography.titleMedium)
                    if (clip != null) {
                        val a = clip.audio
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectableChip(if (a.muted) "Unmute" else "Mute", a.muted, {
                                onIntent(EditorIntent.UpdateAudio(a.copy(muted = !a.muted)))
                            })
                            SelectableChip("Solo", a.solo, {
                                onIntent(EditorIntent.UpdateAudio(a.copy(solo = !a.solo)))
                            })
                        }
                        LabeledSlider("Gain (dB)", a.volumeDb, -36f..12f, {
                            onIntent(EditorIntent.UpdateAudio(a.copy(volumeDb = it)))
                        })
                        LabeledSlider("Fade In (ms)", a.fadeInMs.toFloat(), 0f..2000f, {
                            onIntent(EditorIntent.UpdateAudio(a.copy(fadeInMs = it.toLong())))
                        }, valueFormat = "%.0f ms")
                        LabeledSlider("Fade Out (ms)", a.fadeOutMs.toFloat(), 0f..2000f, {
                            onIntent(EditorIntent.UpdateAudio(a.copy(fadeOutMs = it.toLong())))
                        }, valueFormat = "%.0f ms")
                    }
                }

                EditorSheetType.TRANSITION -> {
                    Text("In-Transition", style = MaterialTheme.typography.titleMedium)
                    if (clip != null) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TransitionType.entries.forEach { t ->
                                SelectableChip(t.label, clip.transitionIn.type == t, {
                                    onIntent(EditorIntent.SetTransitionIn(TransitionSpec(t, 500L)))
                                })
                            }
                        }
                    }
                }

                EditorSheetType.ANIMATION -> {
                    Text("Clip Animation", style = MaterialTheme.typography.titleMedium)
                    if (clip != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ClipAnimationType.entries.forEach { anim ->
                                SelectableChip(anim.label, clip.animationIn == anim, {
                                    onIntent(EditorIntent.SetAnimationIn(anim))
                                })
                            }
                        }
                    }
                }

                EditorSheetType.TRANSFORM_CROP -> {
                    Text("Transform & Opacity", style = MaterialTheme.typography.titleMedium)
                    if (clip != null) {
                        val tr = clip.transform
                        LabeledSlider("Scale", tr.scale, 0.25f..3f, { onIntent(EditorIntent.UpdateTransform(tr.copy(scale = it))) })
                        LabeledSlider("Rotation", tr.rotationDeg, -180f..180f, { onIntent(EditorIntent.UpdateTransform(tr.copy(rotationDeg = it))) })
                        LabeledSlider("Opacity", tr.opacity, 0f..1f, { onIntent(EditorIntent.UpdateTransform(tr.copy(opacity = it))) })
                    }
                }

                EditorSheetType.TEXT_OVERLAY -> {
                    Text("Add Text Overlay", style = MaterialTheme.typography.titleMedium)
                    var txt by remember { mutableStateOf("") }
                    var font by remember { mutableStateOf(TitleFontStyle.INTER) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TitleFontStyle.entries.forEach { f ->
                            SelectableChip(f.label, font == f, { font = f })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = txt, onValueChange = { txt = it }, placeholder = { Text("Enter text…") }, modifier = Modifier.weight(1f), singleLine = true)
                        Button(onClick = { onIntent(EditorIntent.AddTextOverlay(txt, font)); txt = "" }) { Text("Add") }
                    }
                    seq?.textOverlays?.forEach { overlay ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(overlay.text, fontSize = 13.sp)
                            IconButton(onClick = { onIntent(EditorIntent.DeleteTextOverlay(overlay.id)) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Delete text")
                            }
                        }
                    }
                }

                EditorSheetType.CAPTIONS -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Timed Captions", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { onExportSrt(EdlOperations.exportSrt(seq?.captions.orEmpty())) }) {
                            Text("Export .SRT")
                        }
                    }
                    var capText by remember { mutableStateOf("") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = capText, onValueChange = { capText = it }, placeholder = { Text("Caption at playhead…") }, modifier = Modifier.weight(1f), singleLine = true)
                        Button(onClick = { onIntent(EditorIntent.AddCaption(capText)); capText = "" }) { Text("Add") }
                    }
                    seq?.captions?.forEach { cap ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(cap.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onIntent(EditorIntent.DeleteCaption(cap.id)) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Delete caption")
                            }
                        }
                    }
                }

                EditorSheetType.CANVAS_ASPECT -> {
                    Text("Canvas Aspect Ratio", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AspectRatioPreset.entries.forEach { preset ->
                            SelectableChip(preset.label, seq?.aspectRatio == preset, {
                                onIntent(EditorIntent.SetAspectRatio(preset))
                            })
                        }
                    }
                }

                EditorSheetType.RELINK_MEDIA -> {
                    Text("Missing Media Detected", style = MaterialTheme.typography.titleMedium, color = FilmCraftColors.AmberMarker)
                    Text("Some source files were moved or had URI permissions revoked. Relink them below:", fontSize = 13.sp, color = FilmCraftColors.TextSecondary)
                    var relinkTargetId by remember { mutableStateOf<String?>(null) }
                    val relinkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                        val target = relinkTargetId
                        if (uri != null && target != null) {
                            onIntent(EditorIntent.RelinkSource(target, uri))
                        }
                    }
                    state.missingSourceIds.forEach { srcId ->
                        val src = state.project?.sources?.find { it.id == srcId }
                        if (src != null) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(src.displayName, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Button(onClick = {
                                    relinkTargetId = src.id
                                    relinkPicker.launch(arrayOf("video/*", "audio/*", "image/*"))
                                }) { Text("Relink") }
                            }
                        }
                    }
                }
            }
        }
    }
}
