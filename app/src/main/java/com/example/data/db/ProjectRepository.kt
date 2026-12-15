package com.example.data.db

import android.content.Context
import com.example.data.model.AspectRatioPreset
import com.example.data.model.OverlayLayer
import com.example.data.model.OverlayType
import com.example.data.model.ProjectTemplate
import com.example.data.model.ProjectTimelineData
import com.example.data.model.TextAnimationPreset
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ProjectRepository(
    private val projectDao: ProjectDao,
    private val appContext: Context
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val timelineAdapter = moshi.adapter(ProjectTimelineData::class.java)

    val allProjects: Flow<List<ProjectEntity>> = projectDao.observeAllProjects()

    fun serializeTimeline(timeline: ProjectTimelineData): String {
        return timelineAdapter.toJson(timeline)
    }

    fun deserializeTimeline(json: String): ProjectTimelineData {
        return runCatching { timelineAdapter.fromJson(json) }.getOrNull() ?: ProjectTimelineData()
    }

    suspend fun createProject(
        name: String,
        aspectRatio: AspectRatioPreset,
        targetFps: Int = 30,
        template: ProjectTemplate? = null
    ): ProjectEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val initialOverlays = if (template != null) {
            listOf(
                OverlayLayer(
                    type = OverlayType.TEXT,
                    startMs = 0L,
                    endMs = 4000L,
                    text = template.starterHeadline,
                    fontId = if (template.id == "hindi_edu") "devanagari" else "bebas",
                    fontSizeSp = 30f,
                    posX = 0f,
                    posY = -0.05f,
                    textColorHex = 0xFFFFFFFF,
                    outlineColorHex = 0xFF000000,
                    backgroundColorHex = 0x00000000,
                    entranceAnimation = TextAnimationPreset.POP_SCALE,
                    exitAnimation = TextAnimationPreset.FADE
                ),
                OverlayLayer(
                    type = OverlayType.SUBTITLE,
                    startMs = 500L,
                    endMs = 4500L,
                    text = template.starterSubtitle,
                    fontId = "devanagari",
                    fontSizeSp = 17f,
                    posX = 0f,
                    posY = 0.28f,
                    textColorHex = 0xFF00E5FF,
                    outlineColorHex = 0xFF000000,
                    backgroundColorHex = 0x990B0E14,
                    entranceAnimation = TextAnimationPreset.SLIDE_UP,
                    exitAnimation = TextAnimationPreset.FADE
                )
            )
        } else {
            emptyList()
        }

        val timeline = ProjectTimelineData(
            overlayLayers = initialOverlays,
            aspectRatio = template?.aspectRatio ?: aspectRatio,
            targetFps = template?.fps ?: targetFps
        )

        val entity = ProjectEntity(
            id = id,
            name = name.ifBlank { "Untitled Edit" },
            aspectRatioName = timeline.aspectRatio.name,
            targetFps = timeline.targetFps,
            durationMs = timeline.totalDurationMs,
            clipCount = 0,
            thumbnailPath = null,
            timelineJson = serializeTimeline(timeline),
            createdAt = now,
            updatedAt = now
        )
        projectDao.upsertProject(entity)
        entity
    }

    suspend fun getProject(id: String): ProjectEntity? = withContext(Dispatchers.IO) {
        projectDao.getProjectById(id)
    }

    suspend fun saveProjectState(
        projectId: String,
        name: String,
        timeline: ProjectTimelineData,
        thumbnailPath: String?
    ) = withContext(Dispatchers.IO) {
        val existing = projectDao.getProjectById(projectId)
        val now = System.currentTimeMillis()
        val updated = ProjectEntity(
            id = projectId,
            name = name,
            aspectRatioName = timeline.aspectRatio.name,
            targetFps = timeline.targetFps,
            durationMs = timeline.totalDurationMs,
            clipCount = timeline.videoClips.size,
            thumbnailPath = thumbnailPath ?: existing?.thumbnailPath,
            timelineJson = serializeTimeline(timeline),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        projectDao.upsertProject(updated)
    }

    suspend fun renameProject(id: String, newName: String) = withContext(Dispatchers.IO) {
        if (newName.isNotBlank()) {
            projectDao.renameProject(id, newName.trim(), System.currentTimeMillis())
        }
    }

    suspend fun duplicateProject(id: String): ProjectEntity? = withContext(Dispatchers.IO) {
        val source = projectDao.getProjectById(id) ?: return@withContext null
        val now = System.currentTimeMillis()
        val copy = source.copy(
            id = UUID.randomUUID().toString(),
            name = "${source.name} (Copy)",
            createdAt = now,
            updatedAt = now
        )
        projectDao.upsertProject(copy)
        copy
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        val existing = projectDao.getProjectById(id)
        existing?.thumbnailPath?.let { path ->
            runCatching { File(path).delete() }
        }
        projectDao.deleteProjectById(id)
    }

    suspend fun clearTempCache(): Long = withContext(Dispatchers.IO) {
        var bytesFreed = 0L
        val dirs = listOf(
            File(appContext.cacheDir, "renders"),
            File(appContext.cacheDir, "reversed"),
            File(appContext.cacheDir, "proxies")
        )
        dirs.forEach { dir ->
            if (dir.exists()) {
                dir.walkBottomUp().forEach { file ->
                    if (file.isFile) {
                        bytesFreed += file.length()
                        file.delete()
                    }
                }
            }
        }
        bytesFreed
    }
}
