package com.example.engine

import com.example.data.model.AnimationCurve
import com.example.data.model.Keyframe
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

data class EvaluatedTransform(
    val posX: Float = 0f,
    val posY: Float = 0f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val opacity: Float = 1f
)

object KeyframeInterpolator {

    fun evaluate(
        keyframes: List<Keyframe>,
        timeOffsetMs: Long,
        defaultPosX: Float = 0f,
        defaultPosY: Float = 0f,
        defaultScale: Float = 1f,
        defaultRotation: Float = 0f,
        defaultOpacity: Float = 1f
    ): EvaluatedTransform {
        if (keyframes.isEmpty()) {
            return EvaluatedTransform(defaultPosX, defaultPosY, defaultScale, defaultRotation, defaultOpacity)
        }
        val sorted = keyframes.sortedBy { it.timeOffsetMs }
        if (timeOffsetMs <= sorted.first().timeOffsetMs) {
            val k = sorted.first()
            return EvaluatedTransform(k.posX, k.posY, k.scale, k.rotation, k.opacity)
        }
        if (timeOffsetMs >= sorted.last().timeOffsetMs) {
            val k = sorted.last()
            return EvaluatedTransform(k.posX, k.posY, k.scale, k.rotation, k.opacity)
        }

        var prev = sorted.first()
        var next = sorted.last()
        for (i in 0 until sorted.lastIndex) {
            if (timeOffsetMs in sorted[i].timeOffsetMs..sorted[i + 1].timeOffsetMs) {
                prev = sorted[i]
                next = sorted[i + 1]
                break
            }
        }

        val span = (next.timeOffsetMs - prev.timeOffsetMs).coerceAtLeast(1L)
        val rawT = ((timeOffsetMs - prev.timeOffsetMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        val easedT = applyCurve(rawT, next.curve)

        return EvaluatedTransform(
            posX = lerp(prev.posX, next.posX, easedT),
            posY = lerp(prev.posY, next.posY, easedT),
            scale = lerp(prev.scale, next.scale, easedT),
            rotation = lerp(prev.rotation, next.rotation, easedT),
            opacity = lerp(prev.opacity, next.opacity, easedT).coerceIn(0f, 1f)
        )
    }

    private fun applyCurve(t: Float, curve: AnimationCurve): Float {
        return when (curve) {
            AnimationCurve.LINEAR -> t
            AnimationCurve.EASE_IN_OUT -> (-(cos(PI * t) - 1.0) / 2.0).toFloat()
            AnimationCurve.SPRING -> {
                val damping = 6.0
                val freq = 10.0
                (1.0 - exp(-damping * t) * cos(freq * t)).toFloat().coerceIn(0f, 1.15f)
            }
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
