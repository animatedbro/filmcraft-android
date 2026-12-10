package ai.storyteller.filmcraft

import ai.storyteller.filmcraft.core.model.EditorSettings
import ai.storyteller.filmcraft.core.ui.theme.FilmCraftTheme
import ai.storyteller.filmcraft.data.repository.SettingsRepository
import ai.storyteller.filmcraft.feature.editor.EditorScreen
import ai.storyteller.filmcraft.feature.export.ExportScreen
import ai.storyteller.filmcraft.feature.home.HomeScreen
import ai.storyteller.filmcraft.feature.settings.SettingsScreen
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable object HomeRoute
@Serializable data class EditorRoute(val projectId: String)
@Serializable data class ExportRoute(val projectId: String)
@Serializable object SettingsRoute

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = EditorSettings())
            val windowSizeClass = calculateWindowSizeClass(this)

            FilmCraftTheme(themeMode = settings.themeMode, dynamicColor = true) {
                val navController = rememberNavController()

                NavHost(navController = navController, startDestination = HomeRoute) {
                    composable<HomeRoute> {
                        HomeScreen(
                            onOpenProject = { id -> navController.navigate(EditorRoute(id)) },
                            onOpenSettings = { navController.navigate(SettingsRoute) }
                        )
                    }

                    composable<EditorRoute> {
                        EditorScreen(
                            widthSizeClass = windowSizeClass.widthSizeClass,
                            onBack = { navController.popBackStack() },
                            onOpenExport = { id -> navController.navigate(ExportRoute(id)) },
                            onExportSrt = { srt ->
                                if (srt.isNotBlank()) {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, srt)
                                        putExtra(Intent.EXTRA_SUBJECT, "FilmCraft_Captions.srt")
                                    }
                                    startActivity(Intent.createChooser(send, "Export Captions (.SRT)"))
                                }
                            }
                        )
                    }

                    composable<ExportRoute> {
                        ExportScreen(
                            onBack = { navController.popBackStack() },
                            onShareVideo = { uri: Uri ->
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "video/mp4"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                startActivity(Intent.createChooser(share, "Share Exported Video"))
                            }
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}
