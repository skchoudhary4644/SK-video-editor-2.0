package com.example

import com.example.data.model.AnimationCurve
import com.example.data.model.ExportResolution
import com.example.data.model.Keyframe
import com.example.data.model.ProjectTimelineData
import com.example.data.model.VideoClip
import com.example.engine.KeyframeInterpolator
import com.example.engine.MediaMetadataHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioCoreUnitTest {

    @Test
    fun keyframeInterpolation_linearMidpointIsExact() {
        val kfs = listOf(
            Keyframe(timeOffsetMs = 0L, posX = 0f, scale = 1f, rotation = 0f, opacity = 0f, curve = AnimationCurve.LINEAR),
            Keyframe(timeOffsetMs = 1000L, posX = 0.4f, scale = 2f, rotation = 90f, opacity = 1f, curve = AnimationCurve.LINEAR)
        )
        val mid = KeyframeInterpolator.evaluate(kfs, 500L)
        assertEquals(0.2f, mid.posX, 0.001f)
        assertEquals(1.5f, mid.scale, 0.001f)
        assertEquals(45f, mid.rotation, 0.001f)
        assertEquals(0.5f, mid.opacity, 0.001f)
    }

    @Test
    fun videoClip_speedChangesEffectiveDuration() {
        val clip = VideoClip(
            uri = "content://media/video/1",
            displayName = "Clip 1",
            trimStartMs = 1000L,
            trimEndMs = 5000L,
            sourceDurationMs = 10000L,
            speed = 2.0f
        )
        assertEquals(2000L, clip.effectiveDurationMs)
    }

    @Test
    fun timelineTotalDuration_respectsLongestTrack() {
        val tl = ProjectTimelineData(
            videoClips = listOf(
                VideoClip(uri = "u1", displayName = "c1", timelineStartMs = 0L, trimStartMs = 0L, trimEndMs = 4000L, sourceDurationMs = 4000L)
            )
        )
        assertEquals(4000L, tl.totalDurationMs)
    }

    @Test
    fun exportDimensions_preserveEvenEncoderBounds() {
        val (w, h) = MediaMetadataHelper.resolveOutputDimensions(ExportResolution.P1080, 9, 16)
        assertEquals(1080, w)
        assertEquals(1920, h)
        assertTrue(w % 2 == 0 && h % 2 == 0)
    }
}
