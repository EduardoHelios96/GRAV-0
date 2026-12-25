package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.sin
import kotlin.random.Random

data class BackgroundStar(
    val normX: Float,
    val normY: Float,
    val radius: Float,
    val baseAlpha: Float,
    val twinkleSpeed: Float,
    val twinklePhase: Float,
    val tintColor: Color,
    val depth: Float = 0.5f
)

object StarfieldGenerator {
    fun createStars(count: Int = 92, seed: Int = 4207): List<BackgroundStar> {
        val random = Random(seed)
        val palette = listOf(
            Color(0xFFF8FAFC),
            Color(0xFFBAE6FD),
            Color(0xFF22D3EE),
            Color(0xFFFDE68A)
        )
        return List(count) { idx ->
            val depth = random.nextFloat()
            BackgroundStar(
                normX = random.nextFloat(),
                normY = random.nextFloat(),
                radius = 1.0f + depth * 2.2f,
                baseAlpha = 0.20f + depth * 0.55f,
                twinkleSpeed = 0.6f + random.nextFloat() * 1.9f,
                twinklePhase = random.nextFloat() * 6.283f,
                tintColor = palette[idx % palette.size],
                depth = depth
            )
        }
    }
}

fun DrawScope.drawDeepSpaceBackdrop(
    stars: List<BackgroundStar>,
    timeSeconds: Float,
    showSubtleGrid: Boolean = true,
    transform: WorldTransform? = null,
    parallaxX: Float = 0f,
    parallaxY: Float = 0f
) {
    // Rich obsidian-navy radial atmospheric background
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF04070F),
                Color(0xFF070E1C),
                Color(0xFF0A1428),
                Color(0xFF050811)
            )
        )
    )

    // Subtle cyan & amber nebulae glows
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x1C22D3EE), Color.Transparent),
            center = Offset(size.width * 0.18f, size.height * 0.25f),
            radius = size.maxDimension * 0.52f
        ),
        center = Offset(size.width * 0.18f, size.height * 0.25f),
        radius = size.maxDimension * 0.52f
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x16F59E0B), Color.Transparent),
            center = Offset(size.width * 0.85f, size.height * 0.72f),
            radius = size.maxDimension * 0.45f
        ),
        center = Offset(size.width * 0.85f, size.height * 0.72f),
        radius = size.maxDimension * 0.45f
    )

    // Optional faint radar coordinate grid inside the playable world frame
    if (showSubtleGrid && transform != null) {
        val gridStep = 125f
        val lineColor = Color(0x1094A3B8)
        var x = 0f
        while (x <= 1000f) {
            val top = transform.worldToScreen(com.example.physics.Vec2(x, 0f))
            val bottom = transform.worldToScreen(com.example.physics.Vec2(x, 1800f))
            drawLine(color = lineColor, start = top, end = bottom, strokeWidth = 1f)
            x += gridStep
        }
        var y = 0f
        while (y <= 1800f) {
            val left = transform.worldToScreen(com.example.physics.Vec2(0f, y))
            val right = transform.worldToScreen(com.example.physics.Vec2(1000f, y))
            drawLine(color = lineColor, start = left, end = right, strokeWidth = 1f)
            y += gridStep
        }
        // World frame hairline border
        drawRect(
            color = Color(0x2822D3EE),
            topLeft = Offset(transform.offsetX, transform.offsetY),
            size = androidx.compose.ui.geometry.Size(transform.viewportWidth, transform.viewportHeight),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f)
        )
    }

    // Twinkling procedural stars across 3 subtle parallax depth layers (max ±18dp)
    if (size.width <= 0f || size.height <= 0f) return
    val maxShiftPx = 18f * density
    for (star in stars) {
        val pulse = 0.7f + 0.3f * sin(timeSeconds * star.twinkleSpeed + star.twinklePhase)
        val alpha = (star.baseAlpha * pulse).coerceIn(0.05f, 0.95f)
        val layerScale = when {
            star.depth < 0.34f -> 0.28f
            star.depth < 0.67f -> 0.60f
            else -> 1.0f
        }
        val px = star.normX * size.width - parallaxX * maxShiftPx * layerScale
        val py = star.normY * size.height + parallaxY * maxShiftPx * layerScale
        val wrappedX = ((px % size.width) + size.width) % size.width
        val wrappedY = ((py % size.height) + size.height) % size.height
        drawCircle(
            color = star.tintColor.copy(alpha = alpha),
            radius = star.radius,
            center = Offset(wrappedX, wrappedY)
        )
    }
}
