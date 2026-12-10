package ai.storyteller.filmcraft.data.repository

import ai.storyteller.filmcraft.core.model.AppThemeMode
import ai.storyteller.filmcraft.core.model.EditorSettings
import ai.storyteller.filmcraft.core.model.ExportResolution
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_RES = stringPreferencesKey("default_resolution")
        val DEFAULT_FPS = intPreferencesKey("default_fps")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val SAFE_GUIDES = booleanPreferencesKey("safe_guides")
        val AUTOSAVE_SEC = intPreferencesKey("autosave_sec")
        val HW_ACCEL = booleanPreferencesKey("hw_accel")
        val COACH_DISMISSED = booleanPreferencesKey("coach_dismissed")
        val MAX_CACHE_MB = intPreferencesKey("max_cache_mb")
    }

    val settings: Flow<EditorSettings> = dataStore.data.map { prefs ->
        EditorSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() } ?: AppThemeMode.DARK,
            defaultResolution = prefs[Keys.DEFAULT_RES]?.let { runCatching { ExportResolution.valueOf(it) }.getOrNull() } ?: ExportResolution.FHD_1080,
            defaultFps = prefs[Keys.DEFAULT_FPS] ?: 30,
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
            showSafeGuidesDefault = prefs[Keys.SAFE_GUIDES] ?: false,
            autoSaveIntervalSec = prefs[Keys.AUTOSAVE_SEC] ?: 5,
            hardwareAcceleration = prefs[Keys.HW_ACCEL] ?: true,
            coachMarksDismissed = prefs[Keys.COACH_DISMISSED] ?: false,
            maxProxyCacheMb = prefs[Keys.MAX_CACHE_MB] ?: 512
        )
    }

    suspend fun updateTheme(mode: AppThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateDefaultResolution(res: ExportResolution) {
        dataStore.edit { it[Keys.DEFAULT_RES] = res.name }
    }

    suspend fun updateDefaultFps(fps: Int) {
        dataStore.edit { it[Keys.DEFAULT_FPS] = fps }
    }

    suspend fun updateHaptics(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTICS] = enabled }
    }

    suspend fun updateSafeGuides(enabled: Boolean) {
        dataStore.edit { it[Keys.SAFE_GUIDES] = enabled }
    }

    suspend fun updateHardwareAccel(enabled: Boolean) {
        dataStore.edit { it[Keys.HW_ACCEL] = enabled }
    }

    suspend fun dismissCoachMarks() {
        dataStore.edit { it[Keys.COACH_DISMISSED] = true }
    }
}
