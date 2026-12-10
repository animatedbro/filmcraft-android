package ai.storyteller.filmcraft.feature.home

import ai.storyteller.filmcraft.core.model.AspectRatioPreset
import ai.storyteller.filmcraft.core.model.Tick
import ai.storyteller.filmcraft.core.model.Timecode
import ai.storyteller.filmcraft.core.ui.components.SelectableChip
import ai.storyteller.filmcraft.core.ui.theme.FilmCraftColors
import ai.storyteller.filmcraft.core.ui.theme.JetBrainsMonoFamily
import ai.storyteller.filmcraft.data.repository.ProjectSummary
import android.graphics.Bitmap
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    onOpenProject: (String) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showNewSheet by remember { mutableStateOf(false) }
    var contextTarget by remember { mutableStateOf<ProjectSummary?>(null) }
    var renameTarget by remember { mutableStateOf<ProjectSummary?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("FilmCraft", fontWeight = FontWeight.Bold)
                        Text("Mobile Video Studio", fontSize = 11.sp, color = FilmCraftColors.TextSecondary)
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showNewSheet = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New project") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                placeholder = { Text("Search projects…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProjectSort.entries.forEach { sort ->
                    SelectableChip(
                        label = sort.label,
                        selected = state.sort == sort,
                        onClick = { viewModel.setSort(sort) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            if (state.projects.isEmpty()) {
                EmptyProjectsState(onNewProject = { showNewSheet = true })
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(state.projects, key = { it.id }) { proj ->
                        ProjectGridCard(
                            summary = proj,
                            viewModel = viewModel,
                            onClick = { onOpenProject(proj.id) },
                            onLongPress = { contextTarget = proj }
                        )
                    }
                }
            }
        }
    }

    if (showNewSheet) {
        NewProjectSheet(
            isBusy = state.isCreating,
            onDismiss = { showNewSheet = false },
            onCreate = { name, aspect, uris ->
                viewModel.createProjectWithUris(name, aspect, uris) { createdId ->
                    showNewSheet = false
                    onOpenProject(createdId)
                }
            }
        )
    }

    contextTarget?.let { target ->
        ModalBottomSheet(onDismissRequest = { contextTarget = null }) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = target.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                ListItem(
                    headlineContent = { Text("Rename") },
                    leadingContent = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    modifier = Modifier.combinedClickable(onClick = {
                        renameTarget = target
                        contextTarget = null
                    })
                )
                ListItem(
                    headlineContent = { Text("Duplicate") },
                    leadingContent = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                    modifier = Modifier.combinedClickable(onClick = {
                        viewModel.duplicateProject(target.id)
                        contextTarget = null
                    })
                )
                ListItem(
                    headlineContent = { Text("Delete", color = FilmCraftColors.RoseDanger) },
                    leadingContent = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = FilmCraftColors.RoseDanger) },
                    modifier = Modifier.combinedClickable(onClick = {
                        viewModel.deleteProject(target.id)
                        contextTarget = null
                    })
                )
            }
        }
    }

    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameProject(target.id, text)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectGridCard(
    summary: ProjectSummary,
    viewModel: HomeViewModel,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    var thumb by remember(summary.thumbnailUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(summary.thumbnailUri) {
        summary.thumbnailUri?.let { uri ->
            thumb = viewModel.prober.getThumbnail(uri, 0L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, FilmCraftColors.BorderSubtle, RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            .semantics { contentDescription = "Open project ${summary.name}" }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .background(FilmCraftColors.BgElevated),
            contentAlignment = Alignment.Center
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.MovieCreation, contentDescription = null, tint = FilmCraftColors.VioletBright, modifier = Modifier.size(34.dp))
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
            ) {
                Text(
                    text = Timecode.formatCompact(Tick.fromMillis(summary.durationMs)),
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFamily,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Column(modifier = Modifier.padding(10.dp)) {
            Text(summary.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            val relTime = DateUtils.getRelativeTimeSpanString(summary.updatedAtMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
            Text("${summary.aspectLabel} • $relTime", fontSize = 11.sp, color = FilmCraftColors.TextSecondary, maxLines = 1)
        }
    }
}

@Composable
private fun EmptyProjectsState(onNewProject: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = FilmCraftColors.VioletBright, modifier = Modifier.size(56.dp))
            Text("No cuts yet", style = MaterialTheme.typography.titleMedium)
            Text("Pick clips from your phone to start editing.", fontSize = 13.sp, color = FilmCraftColors.TextSecondary)
            Button(onClick = onNewProject) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("New project")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewProjectSheet(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, AspectRatioPreset, List<Uri>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var aspect by remember { mutableStateOf(AspectRatioPreset.PORTRAIT_9_16) }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
    ) { uris ->
        if (uris.isNotEmpty()) selectedUris = uris
    }

    val safFallback = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) selectedUris = uris
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("New Project", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Project Name") },
                placeholder = { Text("Untitled Cut") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Aspect Ratio", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AspectRatioPreset.entries.forEach { preset ->
                    SelectableChip(preset.label, aspect == preset, { aspect = preset })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (selectedUris.isEmpty()) "Photo Picker" else "${selectedUris.size} Selected")
                }
                OutlinedButton(
                    onClick = { safFallback.launch(arrayOf("video/*", "image/*", "audio/*")) }
                ) {
                    Text("Files")
                }
            }

            Button(
                onClick = { onCreate(name, aspect, selectedUris) },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (isBusy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text("Start Editing")
            }
        }
    }
}
