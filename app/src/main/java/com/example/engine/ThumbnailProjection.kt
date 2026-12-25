package com.example.engine

import com.example.physics.TrailPoint
import com.example.physics.Vec2
import kotlin.math.min

data class MappedPoint(val x: Float, val y: Float) {
    fun isFinite(): Boolean = x.isFinite() && y.isFinite()
}

data class RectBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

/**
 * Pure Kotlin proportional mapper from fixed virtual world coordinates (1000x1800)
 * into any target rectangle (e.g. Share Card mini orbital snapshot) with zero distortion or NaN.
 */
class ThumbnailProjection(
    worldWidth: Float,
    worldHeight: Float,
    targetRect: RectBounds,
    padding: Float = 0f
) {
    private val safeWorldW = if (worldWidth.isFinite() && worldWidth > 0f) worldWidth else 1000f
    private val safeWorldH = if (worldHeight.isFinite() && worldHeight > 0f) worldHeight else 1800f
    private val safePad = if (padding.isFinite() && padding > 0f) {
        min(padding, min(targetRect.width, targetRect.height) * 0.45f)
    } else 0f

    private val innerLeft = targetRect.left + safePad
    private val innerTop = targetRect.top + safePad
    private val innerW = (targetRect.width - safePad * 2f).coerceAtLeast(0f)
    private val innerH = (targetRect.height - safePad * 2f).coerceAtLeast(0f)

    val scale: Float = if (innerW <= 0f || innerH <= 0f) {
        0f
    } else {
        min(innerW / safeWorldW, innerH / safeWorldH)
    }

    val viewportWidth: Float = safeWorldW * scale
    val viewportHeight: Float = safeWorldH * scale
    val offsetX: Float = innerLeft + (innerW - viewportWidth) * 0.5f
    val offsetY: Float = innerTop + (innerH - viewportHeight) * 0.5f

    fun map(world: Vec2): MappedPoint = mapXY(world.x, world.y)

    fun mapXY(wx: Float, wy: Float): MappedPoint {
        val sx = if (wx.isFinite()) wx else safeWorldW * 0.5f
        val sy = if (wy.isFinite()) wy else safeWorldH * 0.5f
        val x = offsetX + sx * scale
        val y = offsetY + sy * scale
        return MappedPoint(
            x = if (x.isFinite()) x else innerLeft,
            y = if (y.isFinite()) y else innerTop
        )
    }

    fun scaleLength(worldLength: Float): Float {
        if (!worldLength.isFinite() || worldLength <= 0f || scale <= 0f) return 0f
        return worldLength * scale
    }

    /**
     * Converts a trail into jump-break-aware polyline segments so wormhole warps
     * never render stray diagonal lines across the mini orbital map.
     */
    fun buildPathSegments(points: List<TrailPoint>): List<List<MappedPoint>> {
        val segments = ArrayList<List<MappedPoint>>()
        var current = ArrayList<MappedPoint>()
        for (sample in points) {
            if (!sample.position.isFinite()) continue
            val mapped = map(sample.position)
            if (sample.isJumpBreak) {
                if (current.isNotEmpty()) {
                    segments.add(current)
                    current = ArrayList()
                }
            }
            current.add(mapped)
        }
        if (current.isNotEmpty()) {
            segments.add(current)
        }
        return segments
    }
}
