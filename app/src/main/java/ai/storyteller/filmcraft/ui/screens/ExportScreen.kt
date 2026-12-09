package ai.storyteller.filmcraft.ui.screens

import ai.storyteller.filmcraft.engine.Timecode
import ai.storyteller.filmcraft.media.ExportState
import ai.storyteller.filmcraft.ui.EditorViewModel
import ai.storyteller.filmcraft.ui.theme.FilmCraftColors
import ai.storyteller.filmcraft.ui.theme.JetBrainsMonoFamily
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ExportScreen(
    viewModel: EditorViewModel,
    onBack: () -> Unit,
    onShareVideo: (Uri) -> Unit
) {
    val project by viewModel.project.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()

    var fileName by remember(project.name) {
        mutableStateOf(project.name.replace(Regex("[^A-Za-z0-9_\\-]"), "_") + ".mp4")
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
                    viewModel.resetExport()
                    onBack()
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = FilmCraftColors.TextPrimary)
                }
                Text("Export Media", style = MaterialTheme.typography.titleMedium, color = FilmCraftColors.TextPrimary)
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Sequence Summary Card
            val seq = project.activeSequence
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(FilmCraftColors.BgPanel)
                    .border(1.dp, FilmCraftColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("SEQUENCE SPECS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FilmCraftColors.VioletBright)
                Text("${seq.aspectRatio.width}×${seq.aspectRatio.height} (${seq.aspectRatio.label})", fontSize = 15.sp, color = FilmCraftColors.TextPrimary)
                Text(
                    text = "H.264 MP4 + AAC • ${seq.frameRate.label} fps • ${Timecode.format(seq.totalDurationTick(), seq.frameRate)}",
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFamily,
                    color = FilmCraftColors.TextSecondary
                )
                Text("Saves to Movies/FilmCraft", fontSize = 12.sp, color = FilmCraftColors.TextMuted)
            }

            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                label = { Text("Output File Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            when (val state = exportState) {
                ExportState.Idle -> {
                    Button(
                        onClick = { viewModel.startExport(fileName) },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FilmCraftColors.VioletPrimary)
                    ) {
                        Text("Render & Save MP4", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                is ExportState.Running -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(FilmCraftColors.BgPanel)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(state.statusLabel, fontSize = 13.sp, color = FilmCraftColors.TextPrimary)
                        LinearProgressIndicator(
                            progress = { state.progress },
                            color = FilmCraftColors.VioletPrimary,
                            trackColor = FilmCraftColors.BgElevated,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                        )
                        OutlinedButton(
                            onClick = { viewModel.cancelExport() },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Cancel")
                        }
                    }
                }

                is ExportState.Completed -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(FilmCraftColors.EmeraldOk.copy(alpha = 0.14f))
                            .border(1.dp, FilmCraftColors.EmeraldOk, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = FilmCraftColors.EmeraldOk)
                            Text("Saved ${state.fileName} to Gallery!", fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { onShareVideo(state.outputUri) }) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share")
                            }
                            OutlinedButton(onClick = { viewModel.resetExport() }) {
                                Text("Export Another")
                            }
                        }
                    }
                }

                is ExportState.Failed -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(FilmCraftColors.RoseDanger.copy(alpha = 0.14f))
                            .border(1.dp, FilmCraftColors.RoseDanger, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = FilmCraftColors.RoseDanger)
                            Text("Export Notice", fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                        Text(state.message, fontSize = 13.sp, color = FilmCraftColors.TextPrimary)
                        OutlinedButton(onClick = { viewModel.resetExport() }) {
                            Text("Dismiss")
                        }
                    }
                }
            }
        }
    }
}
