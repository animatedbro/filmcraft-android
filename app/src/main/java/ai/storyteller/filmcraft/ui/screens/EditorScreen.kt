package ai.storyteller.filmcraft.ui.screens

import ai.storyteller.filmcraft.ui.EditorToolTab
import ai.storyteller.filmcraft.ui.EditorViewModel
import ai.storyteller.filmcraft.ui.components.MobileTimeline
import ai.storyteller.filmcraft.ui.components.ProgramMonitor
import ai.storyteller.filmcraft.ui.components.ToolInspectorSheet
import ai.storyteller.filmcraft.ui.theme.FilmCraftColors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onBack: () -> Unit,
    onOpenExport: () -> Unit,
    onImportMedia: () -> Unit,
    onShareSrt: (String) -> Unit
) {
    val project by viewModel.project.collectAsStateWithLifecycle()
    val playheadTick by viewModel.playheadTick.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val shuttleSpeed by viewModel.shuttleSpeed.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeToolTab.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val showSafeGuides by viewModel.showSafeGuides.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val selectedClip = remember(project, selectedClipId, playheadTick) {
        viewModel.selectedClip()
    }

    Scaffold(
        containerColor = FilmCraftColors.BgObsidian,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(52.dp)
                    .background(FilmCraftColors.BgPanel)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    viewModel.pause()
                    onBack()
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = FilmCraftColors.TextPrimary)
                }

                Text(
                    text = project.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FilmCraftColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(onClick = { viewModel.undo() }, enabled = canUndo) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) FilmCraftColors.TextPrimary else FilmCraftColors.TextMuted
                    )
                }
                IconButton(onClick = { viewModel.redo() }, enabled = canRedo) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) FilmCraftColors.TextPrimary else FilmCraftColors.TextMuted
                    )
                }

                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = onOpenExport,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FilmCraftColors.VioletPrimary),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Export", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        },
        bottomBar = {
            BottomToolDock(
                activeTab = activeTab,
                onSelectTab = { viewModel.setToolTab(it) }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                ProgramMonitor(
                    sequence = project.activeSequence,
                    mediaPool = project.mediaPool,
                    playheadTick = playheadTick,
                    isPlaying = isPlaying,
                    shuttleSpeed = shuttleSpeed,
                    showSafeGuides = showSafeGuides,
                    exoPlayer = viewModel.exoPlayer,
                    onTogglePlay = { viewModel.togglePlayPause() },
                    onStepFrames = { viewModel.stepFrames(it) },
                    onCycleSpeed = {
                        val next = when (shuttleSpeed) {
                            1f -> 2f
                            2f -> 0.5f
                            else -> 1f
                        }
                        if (isPlaying) viewModel.play(next) else viewModel.play(next)
                    },
                    onToggleSafeGuides = { viewModel.toggleSafeGuides() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                MobileTimeline(
                    sequence = project.activeSequence,
                    mediaPool = project.mediaPool,
                    prober = viewModel.prober,
                    playheadTick = playheadTick,
                    selectedClipId = selectedClipId,
                    onSeek = { viewModel.seekTo(it) },
                    onSelectClip = { viewModel.selectClip(it) },
                    onTrimClip = { id, start, dur -> viewModel.trimClip(id, start, dur) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(178.dp)
                )

                AnimatedVisibility(visible = activeTab != null) {
                    activeTab?.let { tab ->
                        ToolInspectorSheet(
                            tab = tab,
                            project = project,
                            selectedClip = selectedClip,
                            viewModel = viewModel,
                            onImportMedia = onImportMedia,
                            onShareSrt = onShareSrt,
                            onClose = { viewModel.setToolTab(null) }
                        )
                    }
                }
            }

            // Floating status toast
            AnimatedVisibility(
                visible = statusBanner != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
            ) {
                Surface(
                    color = FilmCraftColors.BgElevated.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 8.dp
                ) {
                    Text(
                        text = statusBanner.orEmpty(),
                        fontSize = 12.sp,
                        color = FilmCraftColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomToolDock(
    activeTab: EditorToolTab?,
    onSelectTab: (EditorToolTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(60.dp)
            .background(FilmCraftColors.BgPanel)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        val items: List<Pair<EditorToolTab, ImageVector>> = listOf(
            EditorToolTab.EDIT to Icons.Rounded.ContentCut,
            EditorToolTab.COLOR to Icons.Rounded.Palette,
            EditorToolTab.EFFECTS to Icons.Rounded.AutoFixHigh,
            EditorToolTab.AUDIO to Icons.Rounded.GraphicEq,
            EditorToolTab.TEXT to Icons.Rounded.Title,
            EditorToolTab.MEDIA to Icons.Rounded.VideoLibrary
        )

        items.forEach { (tab, icon) ->
            val selected = activeTab == tab
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) FilmCraftColors.VioletPrimary.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable { onSelectTab(tab) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tab.label,
                    tint = if (selected) FilmCraftColors.VioletBright else FilmCraftColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tab.label,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) FilmCraftColors.VioletBright else FilmCraftColors.TextSecondary
                )
            }
        }
    }
}
