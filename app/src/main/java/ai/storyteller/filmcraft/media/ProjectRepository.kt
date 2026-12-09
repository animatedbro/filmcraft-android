package ai.storyteller.filmcraft.media

import ai.storyteller.filmcraft.engine.EditEngine
import ai.storyteller.filmcraft.model.FilmCraftProject
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class ProjectRepository(context: Context) {
    private val projectsDir = File(context.filesDir, "projects").apply { mkdirs() }
    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun listProjects(): List<FilmCraftProject> = withContext(Dispatchers.IO) {
        val files = projectsDir.listFiles { f -> f.extension == "fcproj" }?.toList().orEmpty()
        val loaded = files.mapNotNull { file ->
            runCatching { json.decodeFromString<FilmCraftProject>(file.readText()) }.getOrNull()
        }.sortedByDescending { it.updatedAtMs }

        if (loaded.isEmpty()) {
            val demo = EditEngine.createDemoProject()
            saveProject(demo)
            listOf(demo)
        } else {
            loaded
        }
    }

    suspend fun saveProject(project: FilmCraftProject) = withContext(Dispatchers.IO) {
        val target = File(projectsDir, "${project.id}.fcproj")
        val tmp = File(projectsDir, "${project.id}.fcproj.tmp")
        tmp.writeText(json.encodeToString(project))
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        File(projectsDir, "$projectId.fcproj").delete()
    }
}
