package ai.storyteller.filmcraft.feature.export

import ai.storyteller.filmcraft.core.common.DeviceHealthMonitor
import ai.storyteller.filmcraft.core.common.DeviceHealthSnapshot
import ai.storyteller.filmcraft.core.model.*
import ai.storyteller.filmcraft.data.repository.ProjectRepository
import ai.storyteller.filmcraft.engine.export.ExportController
import ai.storyteller.filmcraft.engine.export.ExportJobState
import ai.storyteller.filmcraft.engine.media.DeviceCapabilities
import ai.storyteller.filmcraft.engine.media.EncoderCapabilities
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ExportViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val projectRepo: ProjectRepository,
    private val exportController: ExportController,
    private val capabilities: DeviceCapabilities,
    private val healthMonitor: DeviceHealthMonitor
) : ViewModel() {

    private val projectId: String = savedStateHandle["projectId"] ?: ""

    private val _project = MutableStateFlow<Project?>(null)
    val project: StateFlow<Project?> = _project.asStateFlow()

    private val _config = MutableStateFlow(ExportConfig(fileName = "FilmCraft_Cut.mp4"))
    val config: StateFlow<ExportConfig> = _config.asStateFlow()

    val exportState: StateFlow<ExportJobState> = exportController.state
    val health: StateFlow<DeviceHealthSnapshot> = healthMonitor.health
    val encoderCaps: EncoderCapabilities = capabilities.capabilities

    init {
        viewModelScope.launch {
            val loaded = projectRepo.loadProject(projectId) ?: projectRepo.recoverLatestIfAvailable()
            _project.value = loaded
            if (loaded != null) {
                val safeName = loaded.name.replace(Regex("[^A-Za-z0-9_\\-]"), "_") + ".mp4"
                _config.value = capabilities.clampConfig(_config.value.copy(fileName = safeName))
            }
            healthMonitor.refreshBattery()
        }
    }

    fun updateConfig(transform: (ExportConfig) -> ExportConfig) {
        _config.value = capabilities.clampConfig(transform(_config.value))
    }

    fun applySocialPreset(preset: SocialPreset) {
        _config.value = capabilities.clampConfig(
            _config.value.copy(
                resolution = preset.resolution,
                fps = preset.fps,
                bitrateMbps = preset.bitrateMbps
            )
        )
    }

    fun startExport() {
        val proj = _project.value ?: return
        exportController.startExport(proj, _config.value)
    }

    fun cancelExport() = exportController.cancelExport()
    fun resetExport() = exportController.reset()
}
