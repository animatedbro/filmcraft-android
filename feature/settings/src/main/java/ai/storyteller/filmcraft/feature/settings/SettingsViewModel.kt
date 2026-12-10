package ai.storyteller.filmcraft.feature.settings

import ai.storyteller.filmcraft.core.model.AppThemeMode
import ai.storyteller.filmcraft.core.model.EditorSettings
import ai.storyteller.filmcraft.core.model.ExportResolution
import ai.storyteller.filmcraft.data.repository.SettingsRepository
import ai.storyteller.filmcraft.engine.media.MediaProbeAndCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepo: SettingsRepository,
    private val cache: MediaProbeAndCache
) : ViewModel() {

    val settings: StateFlow<EditorSettings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditorSettings())

    private val _cacheMb = MutableStateFlow(0.0)
    val cacheMb: StateFlow<Double> = _cacheMb.asStateFlow()

    init {
        refreshCacheSize()
    }

    fun refreshCacheSize() {
        _cacheMb.value = cache.getCacheSizeBytes() / (1024.0 * 1024.0)
    }

    fun clearCache() {
        viewModelScope.launch {
            cache.clearCaches()
            refreshCacheSize()
        }
    }

    fun setTheme(mode: AppThemeMode) = viewModelScope.launch { settingsRepo.updateTheme(mode) }
    fun setDefaultResolution(res: ExportResolution) = viewModelScope.launch { settingsRepo.updateDefaultResolution(res) }
    fun setDefaultFps(fps: Int) = viewModelScope.launch { settingsRepo.updateDefaultFps(fps) }
    fun setHaptics(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateHaptics(enabled) }
    fun setSafeGuides(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateSafeGuides(enabled) }
    fun setHardwareAccel(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateHardwareAccel(enabled) }
}
