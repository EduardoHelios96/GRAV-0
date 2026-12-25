package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import kotlin.math.min

/**
 * Bidirectional coordinate mapper converting between physical screen pixels
 * and the fixed virtual world (1000f x 1800f) using uniform aspect-preserving
 * scale and centered letterboxing.
 */
data class WorldTransform(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val viewportWidth: Float,
    val viewportHeight: Float
) {
    fun worldToScreen(world: Vec2): Offset =
        Offset(x = world.x * scale + offsetX, y = world.y * scale + offsetY)

    fun screenToWorld(screen: Offset): Vec2 {
        val safeScale = if (scale > 1e-5f) scale else 1f
        return Vec2(
            x = (screen.x - offsetX) / safeScale,
            y = (screen.y - offsetY) / safeScale
        )
    }

    fun worldLengthToPx(worldLength: Float): Float = worldLength * scale

    companion object {
        fun fit(widthPx: Float, heightPx: Float): WorldTransform {
            if (widthPx <= 0f || heightPx <= 0f) {
                return WorldTransform(1f, 0f, 0f, WorldConfig.WIDTH, WorldConfig.HEIGHT)
            }
            val scale = min(widthPx / WorldConfig.WIDTH, heightPx / WorldConfig.HEIGHT)
            val drawnWidth = WorldConfig.WIDTH * scale
            val drawnHeight = WorldConfig.HEIGHT * scale
            return WorldTransform(
                scale = scale,
                offsetX = (widthPx - drawnWidth) * 0.5f,
                offsetY = (heightPx - drawnHeight) * 0.5f,
                viewportWidth = drawnWidth,
                viewportHeight = drawnHeight
            )
        }
    }
}
