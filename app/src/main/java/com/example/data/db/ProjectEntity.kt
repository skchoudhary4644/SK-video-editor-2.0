package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "video_projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val aspectRatioName: String,
    val targetFps: Int,
    val durationMs: Long,
    val clipCount: Int,
    val thumbnailPath: String?,
    val timelineJson: String,
    val createdAt: Long,
    val updatedAt: Long
)
