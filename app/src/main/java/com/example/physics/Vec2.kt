package com.example.physics

import kotlin.math.sqrt

/**
 * Pure immutable 2D vector with zero Android framework dependencies.
 * All operations guard against division by zero and non-finite results.
 */
data class Vec2(val x: Float = 0f, val y: Float = 0f) {

    operator fun plus(other: Vec2): Vec2 = Vec2(x + other.x, y + other.y)

    operator fun minus(other: Vec2): Vec2 = Vec2(x - other.x, y - other.y)

    operator fun times(scalar: Float): Vec2 = Vec2(x * scalar, y * scalar)

    operator fun div(scalar: Float): Vec2 {
        if (!scalar.isFinite() || kotlin.math.abs(scalar) < EPSILON) return ZERO
        return Vec2(x / scalar, y / scalar)
    }

    operator fun unaryMinus(): Vec2 = Vec2(-x, -y)

    fun lengthSquared(): Float = x * x + y * y

    fun length(): Float {
        val lenSq = lengthSquared()
        return if (lenSq <= 0f || !lenSq.isFinite()) 0f else sqrt(lenSq)
    }

    fun normalized(): Vec2 {
        val len = length()
        return if (len < EPSILON) ZERO else Vec2(x / len, y / len)
    }

    fun distanceSquaredTo(other: Vec2): Float {
        val dx = x - other.x
        val dy = y - other.y
        return dx * dx + dy * dy
    }

    fun distanceTo(other: Vec2): Float {
        val dSq = distanceSquaredTo(other)
        return if (dSq <= 0f || !dSq.isFinite()) 0f else sqrt(dSq)
    }

    fun dot(other: Vec2): Float = x * other.x + y * other.y

    fun clampMagnitude(maxMagnitude: Float): Vec2 {
        if (maxMagnitude <= 0f) return ZERO
        val lenSq = lengthSquared()
        if (lenSq <= maxMagnitude * maxMagnitude) return this
        val len = sqrt(lenSq)
        if (len < EPSILON || !len.isFinite()) return ZERO
        val scale = maxMagnitude / len
        return Vec2(x * scale, y * scale)
    }

    fun isFinite(): Boolean = x.isFinite() && y.isFinite()

    fun sanitize(): Vec2 = if (isFinite()) this else ZERO

    companion object {
        const val EPSILON = 1e-6f
        val ZERO = Vec2(0f, 0f)
    }
}
