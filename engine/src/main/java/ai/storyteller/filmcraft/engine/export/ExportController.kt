package ai.storyteller.filmcraft.engine.export

import ai.storyteller.filmcraft.core.model.ExportConfig
import ai.storyteller.filmcraft.core.model.Project
import ai.storyteller.filmcraft.engine.media.DeviceCapabilities
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ExportJobState {
    data object Idle : ExportJobState
    data class Running(val progress: Float, val etaSeconds: Int, val label: String) : ExportJobState
    data class Completed(val outputUri: Uri, val fileName: String) : ExportJobState
    data class Failed(val message: String) : ExportJobState
}

@Singleton
class ExportController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val capabilities: DeviceCapabilities
) {
    private val _state = MutableStateFlow<ExportJobState>(ExportJobState.Idle)
    val state: StateFlow<ExportJobState> = _state.asStateFlow()

    internal var pendingProject: Project? = null
    internal var pendingConfig: ExportConfig? = null

    fun startExport(project: Project, rawConfig: ExportConfig) {
        val safeConfig = capabilities.clampConfig(rawConfig)
        pendingProject = project
        pendingConfig = safeConfig
        _state.value = ExportJobState.Running(0.01f, 0, "Starting background render…")

        val intent = Intent(context, ExportForegroundService::class.java).apply {
            action = ExportForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun cancelExport() {
        val intent = Intent(context, ExportForegroundService::class.java).apply {
            action = ExportForegroundService.ACTION_CANCEL
        }
        context.startService(intent)
        _state.value = ExportJobState.Idle
    }

    fun reset() {
        _state.value = ExportJobState.Idle
    }

    internal fun updateState(newState: ExportJobState) {
        _state.value = newState
    }
}
