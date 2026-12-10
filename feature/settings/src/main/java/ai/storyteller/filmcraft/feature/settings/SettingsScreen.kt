package ai.storyteller.filmcraft.feature.settings

import ai.storyteller.filmcraft.core.model.AppThemeMode
import ai.storyteller.filmcraft.core.model.ExportResolution
import ai.storyteller.filmcraft.core.ui.components.SelectableChip
import ai.storyteller.filmcraft.core.ui.theme.FilmCraftColors
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val cacheMb by viewModel.cacheMb.collectAsStateWithLifecycle()
    var showPrivacy by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
            Text("APPEARANCE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FilmCraftColors.VioletBright)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    SelectableChip(mode.label, settings.themeMode == mode, { viewModel.setTheme(mode) })
                }
            }

            HorizontalDivider()
            Text("EXPORT DEFAULTS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FilmCraftColors.VioletBright)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ExportResolution.HD_720, ExportResolution.FHD_1080, ExportResolution.UHD_4K).forEach { res ->
                    SelectableChip(res.label, settings.defaultResolution == res, { viewModel.setDefaultResolution(res) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(24, 30, 60).forEach { fps ->
                    SelectableChip("$fps fps", settings.defaultFps == fps, { viewModel.setDefaultFps(fps) })
                }
            }

            HorizontalDivider()
            Text("EDITOR & PERFORMANCE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FilmCraftColors.VioletBright)
            SwitchRow("Haptic Feedback", "Vibrate on snap, split, and trim limits", settings.hapticsEnabled, viewModel::setHaptics)
            SwitchRow("Safe-Area Guides", "Show 5%/10% broadcast guides by default", settings.showSafeGuidesDefault, viewModel::setSafeGuides)
            SwitchRow("Hardware Acceleration", "Use MediaCodec & OpenGL ES 3.0", settings.hardwareAcceleration, viewModel::setHardwareAccel)

            HorizontalDivider()
            Text("STORAGE & PRIVACY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FilmCraftColors.VioletBright)
            ListItem(
                headlineContent = { Text("Thumbnail & Proxy Cache") },
                supportingContent = { Text("${"%.2f".format(cacheMb)} MB used") },
                trailingContent = {
                    FilledTonalButton(onClick = viewModel::clearCache) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear")
                    }
                }
            )
            ListItem(
                headlineContent = { Text("Privacy & Open Source Licenses") },
                supportingContent = { Text("100% on-device. Zero telemetry, zero ads.") },
                leadingContent = { Icon(Icons.Rounded.PrivacyTip, contentDescription = null) },
                trailingContent = {
                    TextButton(onClick = { showPrivacy = true }) { Text("View") }
                }
            )
        }
    }

    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text("Privacy & Licenses") },
            text = {
                Text(
                    "FilmCraft Android processes all video, audio, and projects 100% locally on your device. " +
                        "No analytics, tracking SDKs, ads, or cloud uploads are included.\n\n" +
                        "Open Source: MIT / Apache-2.0 (FilmCraft), AndroidX Media3 (Apache-2.0), " +
                        "Inter / Noto Serif / JetBrains Mono (SIL OFL)."
                )
            },
            confirmButton = {
                Button(onClick = { showPrivacy = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle, fontSize = 12.sp) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) }
    )
}
