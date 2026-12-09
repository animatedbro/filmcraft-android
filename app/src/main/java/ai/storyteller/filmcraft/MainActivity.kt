package ai.storyteller.filmcraft

import ai.storyteller.filmcraft.ui.EditorViewModel
import ai.storyteller.filmcraft.ui.screens.EditorScreen
import ai.storyteller.filmcraft.ui.screens.ExportScreen
import ai.storyteller.filmcraft.ui.screens.ProjectHubScreen
import ai.storyteller.filmcraft.ui.theme.FilmCraftTheme
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            FilmCraftTheme {
                val navController = rememberNavController()
                val viewModel: EditorViewModel = viewModel()
                val projects by viewModel.projects.collectAsStateWithLifecycle()

                val mediaPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        viewModel.importMediaUris(uris)
                    }
                }

                NavHost(navController = navController, startDestination = "hub") {
                    composable("hub") {
                        ProjectHubScreen(
                            projects = projects,
                            onOpenProject = { proj ->
                                viewModel.openProject(proj)
                                navController.navigate("editor")
                            },
                            onCreateProject = { name, aspect ->
                                viewModel.createNewProject(name, aspect)
                                navController.navigate("editor")
                            },
                            onDeleteProject = { id ->
                                viewModel.deleteProject(id)
                            }
                        )
                    }

                    composable("editor") {
                        EditorScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenExport = { navController.navigate("export") },
                            onImportMedia = {
                                mediaPickerLauncher.launch(arrayOf("video/*", "audio/*", "image/*"))
                            },
                            onShareSrt = { srtText ->
                                if (srtText.isNotBlank()) {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, srtText)
                                        putExtra(Intent.EXTRA_SUBJECT, "FilmCraft Captions.srt")
                                    }
                                    startActivity(Intent.createChooser(sendIntent, "Export Captions (.SRT)"))
                                }
                            }
                        )
                    }

                    composable("export") {
                        ExportScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onShareVideo = { uri: Uri ->
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "video/mp4"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                startActivity(Intent.createChooser(shareIntent, "Share FilmCraft Video"))
                            }
                        )
                    }
                }
            }
        }
    }
}
