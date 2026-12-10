package ai.storyteller.filmcraft.feature.editor

import ai.storyteller.filmcraft.core.model.AspectRatioPreset
import ai.storyteller.filmcraft.core.ui.components.CoachMarkCard
import ai.storyteller.filmcraft.core.ui.theme.FilmCraftColors
import ai.storyteller.filmcraft.feature.editor.components.ContextBottomToolbar
import ai.storyteller.filmcraft.feature.editor.components.ContextualToolSheet
import ai.storyteller.filmcraft.feature.editor.components.PreviewCanvas
import ai.storyteller.filmcraft.feature.editor.components.TimelineCanvas
import ai.storyteller.filmcraft.feature.editor.state.EditorIntent
import ai.storyteller.filmcraft.feature.editor.state.EditorSheetType
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.*
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun EditorScreen(
    widthSizeClass: WindowWidthSizeClass,
    onBack: () -> Unit,
    onOpenExport: (String) -> Unit,
    onExportSrt: (String) -> Unit,
    viewModel: EditorViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Pause and auto-save when app goes to background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.pause()
                viewModel.saveNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Predictive back: auto-save and return cleanly
    BackHandler {
        viewModel.pause()
        viewModel.saveNow()
        onBack()
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.onIntent(EditorIntent.ImportUris(uris))
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.onIntent(EditorIntent.ToggleVoiceoverRecording)
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        val res = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (state.snackbarHasUndo) "Undo" else null,
            duration = SnackbarDuration.Short
        )
        if (res == SnackbarResult.ActionPerformed && state.snackbarHasUndo) {
            viewModel.onIntent(EditorIntent.Undo)
        }
        viewModel.onIntent(EditorIntent.ClearSnackbar)
    }

    val project = state.project
    if (project == null) {
        Box(Modifier.fillMaxSize().background(FilmCraftColors.BgObsidian), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val isExpandedWidth = widthSizeClass != WindowWidthSizeClass.Compact

    Scaffold(
        containerColor = FilmCraftColors.BgObsidian,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (!state.isFullscreen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(50.dp)
                        .background(FilmCraftColors.BgPanel)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        viewModel.pause()
                        viewModel.saveNow()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to projects")
                    }
                    Text(
                        text = project.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = FilmCraftColors.BgElevated,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { viewModel.onIntent(EditorIntent.OpenSheet(EditorSheetType.CANVAS_ASPECT)) }
                    ) {
                        Text(
                            text = project.sequence.aspectRatio.label,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(onClick = { viewModel.onIntent(EditorIntent.Undo) }, enabled = state.canUndo) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = { viewModel.onIntent(EditorIntent.Redo) }, enabled = state.canRedo) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                    }
                    Button(
                        onClick = {
                            viewModel.pause()
                            viewModel.saveNow()
                            onOpenExport(project.id)
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Export", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        bottomBar = {
            if (!state.isFullscreen) {
                ContextBottomToolbar(
                    state = state,
                    onIntent = viewModel::onIntent,
                    onAddMedia = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    onRequestMicAndRecord = {
                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.isFullscreen) {
                PreviewCanvas(
                    sequence = project.sequence,
                    sources = project.sources,
                    playheadTick = state.playheadTick,
                    isPlaying = state.isPlaying,
                    isLooping = state.isLooping,
                    isFullscreen = true,
                    showSafeGuides = state.showSafeGuides,
                    selectedClip = state.selectedClip,
                    exoPlayer = viewModel.exoPlayer,
                    onTogglePlay = { viewModel.onIntent(EditorIntent.TogglePlay) },
                    onStepFrames = { viewModel.onIntent(EditorIntent.StepFrames(it)) },
                    onToggleLoop = { viewModel.onIntent(EditorIntent.ToggleLoop) },
                    onToggleFullscreen = { viewModel.onIntent(EditorIntent.ToggleFullscreen) },
                    onToggleSafeGuides = { viewModel.onIntent(EditorIntent.ToggleSafeGuides) },
                    onUpdateTransform = { viewModel.onIntent(EditorIntent.UpdateTransform(it)) },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (isExpandedWidth) {
                // Tablet / Foldable / Landscape adaptive layout: Preview top-left, Timeline bottom
                Column(Modifier.fillMaxSize()) {
                    PreviewCanvas(
                        sequence = project.sequence,
                        sources = project.sources,
                        playheadTick = state.playheadTick,
                        isPlaying = state.isPlaying,
                        isLooping = state.isLooping,
                        isFullscreen = false,
                        showSafeGuides = state.showSafeGuides,
                        selectedClip = state.selectedClip,
                        exoPlayer = viewModel.exoPlayer,
                        onTogglePlay = { viewModel.onIntent(EditorIntent.TogglePlay) },
                        onStepFrames = { viewModel.onIntent(EditorIntent.StepFrames(it)) },
                        onToggleLoop = { viewModel.onIntent(EditorIntent.ToggleLoop) },
                        onToggleFullscreen = { viewModel.onIntent(EditorIntent.ToggleFullscreen) },
                        onToggleSafeGuides = { viewModel.onIntent(EditorIntent.ToggleSafeGuides) },
                        onUpdateTransform = { viewModel.onIntent(EditorIntent.UpdateTransform(it)) },
                        modifier = Modifier.fillMaxWidth().weight(0.55f)
                    )
                    TimelineCanvas(
                        sequence = project.sequence,
                        sources = project.sources,
                        prober = viewModel.prober,
                        playheadTick = state.playheadTick,
                        isPlaying = state.isPlaying,
                        selectedClipId = state.selectedClipId,
                        multiSelectMode = state.multiSelectMode,
                        multiSelectedIds = state.multiSelectedIds,
                        hapticsEnabled = state.hapticsEnabled,
                        snapPulseCounter = state.snapPulseCounter,
                        onSeek = { t, exact -> viewModel.onIntent(EditorIntent.Seek(t, exact)) },
                        onSelectClip = { viewModel.onIntent(EditorIntent.SelectClip(it)) },
                        onToggleMultiSelectClip = { viewModel.onIntent(EditorIntent.ToggleMultiSelectItem(it)) },
                        onTrimClip = { id, s, d -> viewModel.onIntent(EditorIntent.TrimClip(id, s, d)) },
                        onAddMediaClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        modifier = Modifier.fillMaxWidth().weight(0.45f)
                    )
                }
            } else {
                // Standard Phone Portrait layout: Preview ~55% / Timeline ~45% of remaining body
                Column(Modifier.fillMaxSize()) {
                    PreviewCanvas(
                        sequence = project.sequence,
                        sources = project.sources,
                        playheadTick = state.playheadTick,
                        isPlaying = state.isPlaying,
                        isLooping = state.isLooping,
                        isFullscreen = false,
                        showSafeGuides = state.showSafeGuides,
                        selectedClip = state.selectedClip,
                        exoPlayer = viewModel.exoPlayer,
                        onTogglePlay = { viewModel.onIntent(EditorIntent.TogglePlay) },
                        onStepFrames = { viewModel.onIntent(EditorIntent.StepFrames(it)) },
                        onToggleLoop = { viewModel.onIntent(EditorIntent.ToggleLoop) },
                        onToggleFullscreen = { viewModel.onIntent(EditorIntent.ToggleFullscreen) },
                        onToggleSafeGuides = { viewModel.onIntent(EditorIntent.ToggleSafeGuides) },
                        onUpdateTransform = { viewModel.onIntent(EditorIntent.UpdateTransform(it)) },
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                    TimelineCanvas(
                        sequence = project.sequence,
                        sources = project.sources,
                        prober = viewModel.prober,
                        playheadTick = state.playheadTick,
                        isPlaying = state.isPlaying,
                        selectedClipId = state.selectedClipId,
                        multiSelectMode = state.multiSelectMode,
                        multiSelectedIds = state.multiSelectedIds,
                        hapticsEnabled = state.hapticsEnabled,
                        snapPulseCounter = state.snapPulseCounter,
                        onSeek = { t, exact -> viewModel.onIntent(EditorIntent.Seek(t, exact)) },
                        onSelectClip = { viewModel.onIntent(EditorIntent.SelectClip(it)) },
                        onToggleMultiSelectClip = { viewModel.onIntent(EditorIntent.ToggleMultiSelectItem(it)) },
                        onTrimClip = { id, s, d -> viewModel.onIntent(EditorIntent.TrimClip(id, s, d)) },
                        onAddMediaClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        modifier = Modifier.fillMaxWidth().height(186.dp)
                    )
                }
            }

            if (state.showCoachMarks) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    CoachMarkCard(onDismiss = { viewModel.onIntent(EditorIntent.DismissCoachMarks) })
                }
            }
        }
    }

    state.activeSheet?.let { sheet ->
        ContextualToolSheet(
            sheetType = sheet,
            state = state,
            onIntent = viewModel::onIntent,
            onExportSrt = onExportSrt
        )
    }
}
