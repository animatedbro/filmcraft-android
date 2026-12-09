package ai.storyteller.filmcraft.ui.screens

import ai.storyteller.filmcraft.R
import ai.storyteller.filmcraft.engine.Timecode
import ai.storyteller.filmcraft.model.AspectRatioPreset
import ai.storyteller.filmcraft.model.FilmCraftProject
import ai.storyteller.filmcraft.ui.theme.FilmCraftColors
import ai.storyteller.filmcraft.ui.theme.JetBrainsMonoFamily
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ProjectHubScreen(
    projects: List<FilmCraftProject>,
    onOpenProject: (FilmCraftProject) -> Unit,
    onCreateProject: (String, AspectRatioPreset) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    var showNewDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = FilmCraftColors.BgObsidian,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showNewDialog = true },
                containerColor = FilmCraftColors.VioletPrimary,
                contentColor = Color.White,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New Cut", fontWeight = FontWeight.SemiBold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(
                    painter = painterResource(R.drawable.filmcraft_logo),
                    contentDescription = "FilmCraft",
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                )
                Column {
                    Text("FilmCraft", style = MaterialTheme.typography.titleLarge, color = FilmCraftColors.TextPrimary)
                    Text("Mobile Non-Linear Video Editor", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
                }
            }

            Spacer(Modifier.height(22.dp))
            Text("PROJECTS", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = FilmCraftColors.TextMuted)
            Spacer(Modifier.height(10.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 88.dp)
            ) {
                items(projects, key = { it.id }) { proj ->
                    ProjectCard(
                        project = proj,
                        onClick = { onOpenProject(proj) },
                        onDelete = { onDeleteProject(proj.id) }
                    )
                }
            }
        }
    }

    if (showNewDialog) {
        NewProjectDialog(
            onDismiss = { showNewDialog = false },
            onCreate = { name, aspect ->
                showNewDialog = false
                onCreateProject(name, aspect)
            }
        )
    }
}

@Composable
private fun ProjectCard(
    project: FilmCraftProject,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val seq = project.activeSequence
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FilmCraftColors.BgPanel)
            .border(1.dp, FilmCraftColors.BorderSubtle, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(FilmCraftColors.VioletDeep.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Movie, contentDescription = null, tint = FilmCraftColors.VioletBright)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = project.name,
                style = MaterialTheme.typography.titleMedium,
                color = FilmCraftColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${seq.aspectRatio.label} • ${seq.frameRate.label} fps • ${Timecode.formatCompact(seq.totalDurationTick())}",
                fontSize = 12.sp,
                fontFamily = JetBrainsMonoFamily,
                color = FilmCraftColors.TextSecondary
            )
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete project", tint = FilmCraftColors.TextMuted)
        }
    }
}

@Composable
private fun NewProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (String, AspectRatioPreset) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var aspect by remember { mutableStateOf(AspectRatioPreset.PORTRAIT_9_16) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FilmCraftColors.BgPanel,
        title = { Text("New FilmCraft Project", color = FilmCraftColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Project Name") },
                    placeholder = { Text("My Mobile Cut") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Aspect Ratio", fontSize = 12.sp, color = FilmCraftColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AspectRatioPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = aspect == preset,
                            onClick = { aspect = preset },
                            label = { Text(preset.label, fontSize = 12.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name, aspect) }) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
