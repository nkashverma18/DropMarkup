package com.dropmarkup.app.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Small local-first repository; writes are atomic so an interrupted save does not corrupt a project. */
class ProjectRepository(context: Context) {
    private val root = File(context.filesDir, "dropmarkup/projects").apply { mkdirs() }
    private val exports = File(context.getExternalFilesDir(null) ?: context.filesDir, "DropMarkup/Exports").apply { mkdirs() }
    private val assets = File(context.filesDir, "dropmarkup/assets").apply { mkdirs() }

    fun all(): List<ProjectDocument> = root.listFiles { file -> file.extension == "json" }
        ?.mapNotNull { file -> runCatching { ProjectDocument.fromJson(JSONObject(file.readText())) }.getOrNull() }
        ?.sortedByDescending { it.updatedAt } ?: emptyList()

    fun save(project: ProjectDocument) {
        project.updatedAt = System.currentTimeMillis()
        val destination = File(root, "${project.id}.json")
        val temporary = File(root, "${project.id}.json.tmp")
        temporary.writeText(project.toJson().toString(2), Charsets.UTF_8)
        if (destination.exists() && !destination.delete()) throw IllegalStateException("Could not replace saved project.")
        if (!temporary.renameTo(destination)) {
            temporary.copyTo(destination, overwrite = true)
            temporary.delete()
        }
    }

    fun get(id: String): ProjectDocument? = File(root, "$id.json").takeIf { it.exists() }
        ?.let { file -> runCatching { ProjectDocument.fromJson(JSONObject(file.readText())) }.getOrNull() }

    fun delete(id: String) { File(root, "$id.json").delete() }
    fun exportDirectory(): File = exports
    fun projectDirectory(): File = root
    fun assetDirectory(): File = assets
}
