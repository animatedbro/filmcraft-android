package ai.storyteller.filmcraft.feature.export

import ai.storyteller.filmcraft.core.model.ExportCodec
import ai.storyteller.filmcraft.core.model.SocialPreset
import ai.storyteller.filmcraft.core.model.Timecode
import ai.storyteller.filmcraft.core.ui.components.LabeledSlider
import ai.storyteller.filmcraft.core.ui.components.SelectableChip
import ai.storyteller.filmcraft.core.ui.theme.FilmCraftColors
import ai.storyteller.filmcraft.core.ui.theme.JetBrainsMonoFamily
import ai.storyteller.filmcraft.engine.export.ExportJobState
import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(
    onBack: () -> Unit,
    onShareVideo: (Uri) -> Unit,
    viewModel: ExportViewModel = hiltViewModel()
) {
    val project by viewModel.project.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val health by viewModel.health.collectAsStateWithLifecycle()
    val caps = viewModel.encoderCaps

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.startExport()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Export Video") },
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.resetExport()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (health.shouldWarnBeforeExport) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(FilmCraftColors.AmberMarker.copy(alpha = 0.16f))
                        .border(1.dp, FilmCraftColors.AmberMarker, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = FilmCraftColors.AmberMarker)
                    Text(
                        text = "Device is ${health.thermalStatusLabel} • Battery ${health.batteryPercent}%. Consider plugging in or lowering resolution.",
                        fontSize = 12.sp,
                        color = Color.White
                    )
                }
            }

            // Social Presets
            Text("SOCIAL PRESETS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FilmCraftColors.VioletBright)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SocialPreset.entries.forEach { preset ->
                    SelectableChip(preset.label, false, { viewModel.applySocialPreset(preset) })
                }
            }

            OutlinedTextField(
                value = config.fileName,
                onValueChange = { name -> viewModel.updateConfig { it.copy(fileName = name) } },
                label = { Text("File Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Resolution (clamped to MediaCodecList)
            Text("RESOLUTION", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FilmCraftColors.VioletBright)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                caps.supportedResolutions(config.codec).forEach { res ->
                    SelectableChip(res.label, config.resolution == res, {
                        viewModel.updateConfig { it.copy(resolution = res) }
                    })
                }
            }

            // Frame Rate
            Text("FRAME RATE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FilmCraftColors.VioletBright)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(24, 25, 30, 50, 60).filter { it <= caps.maxFps }.forEach { fps ->
                    SelectableChip("$fps fps", config.fps == fps, {
                        viewModel.updateConfig { it.copy(fps = fps) }
                    })
                }
            }

            // Codec
            Text("CODEC", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FilmCraftColors.VioletBright)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportCodec.entries.filter { it == ExportCodec.H264 || caps.supportsHevc }.forEach { codec ->
                    SelectableChip(codec.label, config.codec == codec, {
                        viewModel.updateConfig { it.copy(codec = codec) }
                    })
                }
            }

            LabeledSlider(
                label = "Bitrate (Mbps)",
                value = config.bitrateMbps,
                range = 2f..35f,
                onValueChange = { br -> viewModel.updateConfig { it.copy(bitrateMbps = br) } },
                valueFormat = "%.1f Mbps"
            )

            // Estimated Size & Duration
            val durationSec = (project?.sequence?.totalDurationTick()?.toSeconds() ?: 0.0).toFloat()
            val estMb = (durationSec * config.bitrateMbps) / 8f
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = FilmCraftColors.BgPanel,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Est. Size: ${"%.1f".format(estMb)} MB",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        color = FilmCraftColors.TextPrimary
                    )
                    Text(
                        text = "Duration: ${Timecode.formatCompact(project?.sequence?.totalDurationTick() ?: ai.storyteller.filmcraft.core.model.Tick.ZERO)}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        color = FilmCraftColors.TextSecondary
                    )
                }
            }

            when (val state = exportState) {
                ExportJobState.Idle -> {
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.startExport()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Text("Export to Gallery (Movies/FilmCraft)", fontWeight = FontWeight.SemiBold)
                    }
                }
                is ExportJobState.Running -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(FilmCraftColors.BgPanel)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("${state.label} • ETA ${state.etaSeconds}s", fontSize = 13.sp)
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                        )
                        OutlinedButton(onClick = viewModel::cancelExport, modifier = Modifier.align(Alignment.End)) {
                            Text("Cancel")
                        }
                    }
                }
                is ExportJobState.Completed -> {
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
                            Text("Saved ${state.fileName} to Gallery!", fontWeight = FontWeight.SemiBold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { onShareVideo(state.outputUri) }) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share")
                            }
                            OutlinedButton(onClick = viewModel::resetExport) { Text("Done") }
                        }
                    }
                }
                is ExportJobState.Failed -> {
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
                            Text("Export Error", fontWeight = FontWeight.SemiBold)
                        }
                        Text(state.message, fontSize = 13.sp)
                        OutlinedButton(onClick = viewModel::resetExport) { Text("Dismiss") }
                    }
                }
            }
        }
    }
}
