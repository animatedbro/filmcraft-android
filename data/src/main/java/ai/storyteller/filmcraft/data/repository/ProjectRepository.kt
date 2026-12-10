package ai.storyteller.filmcraft.data.repository

import ai.storyteller.filmcraft.core.common.IoDispatcher
import ai.storyteller.filmcraft.core.model.AspectRatioPreset
import ai.storyteller.filmcraft.core.model.FrameRate
import ai.storyteller.filmcraft.core.model.Project
import ai.storyteller.filmcraft.core.model.Sequence
import ai.storyteller.filmcraft.data.db.ProjectDao
import ai.storyteller.filmcraft.data.db.ProjectEntity
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ProjectSummary(
    val id: String,
    val name: String,
    val updatedAtMs: Long,
    val durationMs: Long,
    val aspectLabel: String,
    val thumbnailUri: String?
)

@Singleton
class ProjectRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: ProjectDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val recoveryFile = File(context.filesDir, "crash_recovery.fcproj")

    fun observeProjectSummaries(): Flow<List<ProjectSummary>> =
        dao.observeAll().map { rows ->
            rows.map {
                ProjectSummary(
                    id = it.id,
                    name = it.name,
                    updatedAtMs = it.updatedAtMs,
                    durationMs = it.durationMs,
                    aspectLabel = it.aspectLabel,
                    thumbnailUri = it.thumbnailUri
                )
            }
        }

    suspend fun loadProject(id: String): Project? = withContext(ioDispatcher) {
        val entity = dao.getById(id) ?: return@withContext null
        runCatching { json.decodeFromString<Project>(entity.payloadJson) }.getOrNull()
    }

    suspend fun saveProject(project: Project) = withContext(ioDispatcher) {
        val now = System.currentTimeMillis()
        val stamped = project.copy(updatedAtMs = now)
        val encoded = json.encodeToString(stamped)

        // Atomic crash-recovery journal write (temp + rename)
        val tmp = File(context.filesDir, "crash_recovery.fcproj.tmp")
        tmp.writeText(encoded)
        if (!tmp.renameTo(recoveryFile)) {
            tmp.copyTo(recoveryFile, overwrite = true)
            tmp.delete()
        }

        val thumbUri = stamped.sources.firstOrNull()?.uriString
        dao.upsert(
            ProjectEntity(
                id = stamped.id,
                name = stamped.name,
                updatedAtMs = now,
                durationMs = stamped.sequence.totalDurationTick().toMillis(),
                aspectLabel = stamped.sequence.aspectRatio.label,
                thumbnailUri = thumbUri,
                payloadJson = encoded
            )
        )
    }

    suspend fun createProject(name: String, aspectRatio: AspectRatioPreset): Project = withContext(ioDispatcher) {
        val now = System.currentTimeMillis()
        val project = Project(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "Untitled Cut" },
            createdAtMs = now,
            updatedAtMs = now,
            sources = emptyList(),
            sequence = Sequence(
                id = UUID.randomUUID().toString(),
                name = "Main Sequence",
                frameRate = FrameRate.FPS_30,
                aspectRatio = aspectRatio
            )
        )
        saveProject(project)
        project
    }

    suspend fun renameProject(id: String, newName: String) = withContext(ioDispatcher) {
        val proj = loadProject(id) ?: return@withContext
        saveProject(proj.copy(name = newName.trim().ifBlank { proj.name }))
    }

    suspend fun duplicateProject(id: String) = withContext(ioDispatcher) {
        val proj = loadProject(id) ?: return@withContext
        val now = System.currentTimeMillis()
        saveProject(
            proj.copy(
                id = UUID.randomUUID().toString(),
                name = "${proj.name} (Copy)",
                createdAtMs = now,
                updatedAtMs = now
            )
        )
    }

    suspend fun deleteProject(id: String) = withContext(ioDispatcher) {
        dao.deleteById(id)
    }

    suspend fun recoverLatestIfAvailable(): Project? = withContext(ioDispatcher) {
        if (recoveryFile.exists()) {
            val recovered = runCatching { json.decodeFromString<Project>(recoveryFile.readText()) }.getOrNull()
            if (recovered != null) return@withContext recovered
        }
        val latest = dao.getMostRecent() ?: return@withContext null
        runCatching { json.decodeFromString<Project>(latest.payloadJson) }.getOrNull()
    }
}
