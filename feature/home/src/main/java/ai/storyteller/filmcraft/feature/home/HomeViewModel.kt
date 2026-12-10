package ai.storyteller.filmcraft.feature.home

import ai.storyteller.filmcraft.core.model.AspectRatioPreset
import ai.storyteller.filmcraft.core.model.MediaClip
import ai.storyteller.filmcraft.core.model.MediaKind
import ai.storyteller.filmcraft.core.model.Tick
import ai.storyteller.filmcraft.core.model.TrackType
import ai.storyteller.filmcraft.data.repository.ProjectRepository
import ai.storyteller.filmcraft.data.repository.ProjectSummary
import ai.storyteller.filmcraft.engine.media.MediaProbeAndCache
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class ProjectSort(val label: String) {
    RECENT("Recent"),
    NAME("Name"),
    DURATION("Duration")
}

data class HomeUiState(
    val projects: List<ProjectSummary> = emptyList(),
    val searchQuery: String = "",
    val sort: ProjectSort = ProjectSort.RECENT,
    val isCreating: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: ProjectRepository,
    val prober: MediaProbeAndCache
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val sortOrder = MutableStateFlow(ProjectSort.RECENT)
    private val isCreating = MutableStateFlow(false)

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeProjectSummaries(),
        searchQuery,
        sortOrder,
        isCreating
    ) { list, q, sort, creating ->
        val filtered = if (q.isBlank()) list else list.filter { it.name.contains(q, ignoreCase = true) }
        val sorted = when (sort) {
            ProjectSort.RECENT -> filtered.sortedByDescending { it.updatedAtMs }
            ProjectSort.NAME -> filtered.sortedBy { it.name.lowercase() }
            ProjectSort.DURATION -> filtered.sortedByDescending { it.durationMs }
        }
        HomeUiState(sorted, q, sort, creating)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun setSearchQuery(q: String) {
        searchQuery.value = q
    }

    fun setSort(sort: ProjectSort) {
        sortOrder.value = sort
    }

    fun createProjectWithUris(
        name: String,
        aspectRatio: AspectRatioPreset,
        uris: List<Uri>,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            isCreating.value = true
            val base = repository.createProject(name, aspectRatio)
            if (uris.isNotEmpty()) {
                val sources = uris.map { prober.probeUri(it) }
                var vCursor = Tick.ZERO
                var aCursor = Tick.ZERO
                val videoClips = mutableListOf<MediaClip>()
                val audioClips = mutableListOf<MediaClip>()

                for (src in sources) {
                    val dur = src.durationTick.coerceAtLeast(Tick.fromSeconds(1.0))
                    if (src.kind == MediaKind.AUDIO) {
                        audioClips += MediaClip(
                            id = UUID.randomUUID().toString(),
                            sourceId = src.id,
                            label = src.displayName,
                            trackType = TrackType.AUDIO,
                            startTick = aCursor,
                            durationTick = dur,
                            accentHex = src.accentHex
                        )
                        aCursor += dur
                    } else {
                        videoClips += MediaClip(
                            id = UUID.randomUUID().toString(),
                            sourceId = src.id,
                            label = src.displayName,
                            trackType = TrackType.VIDEO,
                            startTick = vCursor,
                            durationTick = dur,
                            accentHex = src.accentHex
                        )
                        vCursor += dur
                    }
                }
                val populated = base.copy(
                    sources = sources,
                    sequence = base.sequence.copy(videoClips = videoClips, audioClips = audioClips)
                )
                repository.saveProject(populated)
            }
            isCreating.value = false
            onCreated(base.id)
        }
    }

    fun renameProject(id: String, newName: String) {
        viewModelScope.launch { repository.renameProject(id, newName) }
    }

    fun duplicateProject(id: String) {
        viewModelScope.launch { repository.duplicateProject(id) }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch { repository.deleteProject(id) }
    }
}
