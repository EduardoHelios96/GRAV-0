package com.example

import com.example.game.GhostTrail
import com.example.game.OrbitalTelemetryMath
import com.example.physics.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitalTelemetryAndGhostTest {

    @Test
    fun `shortestAngleDelta wraps cleanly across 180 and -180 boundary`() {
        assertEquals(2f, OrbitalTelemetryMath.shortestAngleDelta(-179f, 179f), 0.001f)
        assertEquals(-2f, OrbitalTelemetryMath.shortestAngleDelta(179f, -179f), 0.001f)
        assertEquals(10f, OrbitalTelemetryMath.shortestAngleDelta(5f, 355f), 0.001f)
        assertEquals(-10f, OrbitalTelemetryMath.shortestAngleDelta(355f, 5f), 0.001f)
        assertEquals(0f, OrbitalTelemetryMath.shortestAngleDelta(Float.NaN, 45f), 0.001f)
    }

    @Test
    fun `zero length drag guards NaN and marks shot below threshold`() {
        val tel = OrbitalTelemetryMath.computeTelemetry(
            dragFromAnchor = Vec2.ZERO,
            launchPosition = Vec2(500f, 1400f),
            ghost = null
        )
        assertTrue(tel.isBelowThreshold)
        assertEquals(0, tel.powerPct)
        assertTrue(tel.angleDeg.isFinite())
    }

    @Test
    fun `aim telemetry computes upward 90 deg angle and signed delta against ghost`() {
        val ghost = GhostTrail(
            points = listOf(Vec2(500f, 1400f), Vec2(500f, 1200f)),
            angleDeg = 85f,
            powerPct = 50,
            launchDir = Vec2(0f, -1f)
        )
        // Pulling straight down (+Y) shoots straight up (-Y => 90 deg)
        val tel = OrbitalTelemetryMath.computeTelemetry(
            dragFromAnchor = Vec2(0f, 125f),
            launchPosition = Vec2(500f, 1400f),
            ghost = ghost
        )
        assertFalse(tel.isBelowThreshold)
        assertEquals(90f, tel.angleDeg, 0.1f)
        assertEquals(50, tel.powerPct)
        assertEquals(5f, tel.deltaAngleDeg ?: 0f, 0.1f)
        assertEquals(0, tel.deltaPowerPct ?: -99)
    }

    @Test
    fun `ghost trail samples every 16 units and caps strictly at 120 points`() {
        val buffer = mutableListOf<Vec2>()
        for (i in 0 until 400) {
            OrbitalTelemetryMath.appendGhostSample(buffer, Vec2(i * 10f, 500f))
        }
        assertEquals(OrbitalTelemetryMath.GHOST_MAX_POINTS, buffer.size)
        // Adjacent points must be separated by at least 16 units
        for (i in 1 until buffer.size) {
            assertTrue(buffer[i].distanceTo(buffer[i - 1]) >= 15.9f)
        }
    }
}
