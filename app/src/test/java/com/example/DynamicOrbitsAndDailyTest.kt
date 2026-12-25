package com.example

import com.example.game.CampaignLevels
import com.example.game.DailyChallengeHelper
import com.example.game.SeedCodec
import com.example.physics.BodyType
import com.example.physics.CelestialBody
import com.example.physics.GravityPhysicsEngine
import com.example.physics.Projectile
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * Pure JVM unit tests for v2.4 dynamic orbiting/binary celestial bodies, time-synced
 * preview/live parity, full-cycle clearance on Sectors 13–15, and DailyChallengeHelper.
 */
class DynamicOrbitsAndDailyTest {

    @Test
    fun `static body returns constant position for any simTime`() {
        val body = CelestialBody(
            id = "static_1",
            position = Vec2(420f, 880f),
            radius = 55f,
            mass = 120f,
            type = BodyType.PLANET,
            orbit = null
        )
        for (t in listOf(-10f, 0f, 1.25f, 37.8f, 999f)) {
            val pos = GravityPhysicsEngine.bodyPositionAt(body, t)
            assertEquals(420f, pos.x, 0.0001f)
            assertEquals(880f, pos.y, 0.0001f)
        }
    }

    @Test
    fun `binary pair stays on constant radius and PI radians apart across full cycle`() {
        val level = CampaignLevels.byId(14)
        val bA = level.bodies[0]
        val bB = level.bodies[1]
        val orbitA = bA.orbit!!
        val orbitB = bB.orbit!!
        val period = (2.0 * PI / orbitA.angularSpeedRad).toFloat()

        assertEquals(orbitA.pivot.x, orbitB.pivot.x, 0.001f)
        assertEquals(orbitA.pivot.y, orbitB.pivot.y, 0.001f)
        assertEquals(orbitA.radius, orbitB.radius, 0.001f)

        val samples = 48
        for (i in 0 until samples) {
            val t = period * i / samples
            val pA = GravityPhysicsEngine.bodyPositionAt(bA, t)
            val pB = GravityPhysicsEngine.bodyPositionAt(bB, t)
            assertTrue(pA.isFinite() && pB.isFinite())
            assertEquals(orbitA.radius, pA.distanceTo(orbitA.pivot), 0.02f)
            assertEquals(orbitB.radius, pB.distanceTo(orbitB.pivot), 0.02f)
            assertEquals(orbitA.radius * 2f, pA.distanceTo(pB), 0.05f)
        }
    }

    @Test
    fun `time dependent preview matches live step parity from nonzero start time`() {
        for (levelId in listOf(14, 15)) {
            val level = CampaignLevels.byId(levelId)
            val t0 = 3.7f
            val launchVel = Vec2(240f, -680f)
            val preview = GravityPhysicsEngine.predictTrajectoryPoints(
                initialVelocity = launchVel,
                level = level,
                worldTimeSeconds = t0,
                totalSteps = 72,
                sampleEvery = 1
            )
            assertTrue("Expected preview samples for ${level.code}", preview.size > 15)

            var simulated = Projectile(position = level.launchPosition, velocity = launchVel)
            var simTime = t0
            for (idx in 1 until preview.size) {
                val res = GravityPhysicsEngine.step(
                    projectile = simulated,
                    level = level,
                    dt = WorldConfig.FIXED_DT,
                    worldTimeSeconds = simTime
                )
                simTime += WorldConfig.FIXED_DT
                simulated = res.projectile
                assertEquals("${level.code} step $idx X mismatch", preview[idx].position.x, simulated.position.x, 0.001f)
                assertEquals("${level.code} step $idx Y mismatch", preview[idx].position.y, simulated.position.y, 0.001f)
                assertEquals("${level.code} step $idx break mismatch", preview[idx].isJumpBreak, res.isJumpBreak)
            }
        }
    }

    @Test
    fun `sectors 13 to 15 maintain full cycle orbit clearance across 48 phases`() {
        assertEquals(15, CampaignLevels.all.size)
        for (id in 1..12) {
            assertEquals("SEC-${id.toString().padStart(2, '0')}", CampaignLevels.byId(id).code)
        }

        val samples = 48
        for (id in 13..15) {
            val level = CampaignLevels.byId(id)
            assertTrue("${level.code} should contain orbiting bodies", level.bodies.any { it.orbit != null })
            val refSpeed = level.bodies.firstNotNullOf { it.orbit?.angularSpeedRad }
            val period = (2.0 * PI / refSpeed).toFloat()

            for (step in 0 until samples) {
                val t = period * step / samples
                val positions = GravityPhysicsEngine.resolveBodyPositions(level.bodies, t)
                for (i in level.bodies.indices) {
                    val body = level.bodies[i]
                    val pos = positions[i]
                    assertTrue("${level.code} body ${body.id} out of bounds at t=$t", inBounds(pos, body.radius))
                    assertTrue(
                        "${level.code} body ${body.id} overlaps launcher at t=$t",
                        pos.distanceTo(level.launchPosition) > body.radius + WorldConfig.PROJECTILE_RADIUS + 40f
                    )
                    assertTrue(
                        "${level.code} body ${body.id} overlaps target at t=$t",
                        pos.distanceTo(level.target.basePosition) > body.radius + level.target.radius + 40f
                    )
                    for (j in i + 1 until level.bodies.size) {
                        val other = level.bodies[j]
                        assertTrue(
                            "${level.code} bodies ${body.id}/${other.id} overlap at t=$t",
                            pos.distanceTo(positions[j]) > body.radius + other.radius + 20f
                        )
                    }
                    for (portal in level.portals) {
                        val minPortalClear = portal.radius + WorldConfig.PROJECTILE_RADIUS + portal.exitMargin + body.radius
                        assertTrue(
                            "${level.code} portalA clearance violated by ${body.id} at t=$t",
                            pos.distanceTo(portal.centerA) > minPortalClear
                        )
                        assertTrue(
                            "${level.code} portalB clearance violated by ${body.id} at t=$t",
                            pos.distanceTo(portal.centerB) > minPortalClear
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `daily challenge produces deterministic seeds and handles streak transitions`() {
        val seedA1 = DailyChallengeHelper.seedForDate(2026, 12, 24)
        val seedA2 = DailyChallengeHelper.seedForDate(2026, 12, 24)
        val seedNext = DailyChallengeHelper.seedForDate(2026, 12, 25)
        assertEquals(seedA1, seedA2)
        assertTrue(seedA1 in SeedCodec.MIN_SEED..SeedCodec.MAX_SEED)
        assertNotEquals(seedA1, seedNext)
        assertTrue(SeedCodec.encode(seedA1).startsWith("GRAV-"))

        // Month/year/leap-year consecutive day checks
        assertTrue(DailyChallengeHelper.isConsecutiveDay(20261231, 20270101))
        assertTrue(DailyChallengeHelper.isConsecutiveDay(20240228, 20240229))
        assertTrue(DailyChallengeHelper.isConsecutiveDay(20240229, 20240301))
        assertFalse(DailyChallengeHelper.isConsecutiveDay(20261230, 20270101))
        assertFalse(DailyChallengeHelper.isConsecutiveDay(20261224, 20261224))

        // First completion
        val day1 = DailyChallengeHelper.recordCompletion(0, 0, 0, 20261230, 800)
        assertEquals(1, day1.streak)
        assertEquals(800, day1.bestScore)

        // Same-day replay keeps streak and tracks max score
        val day1Replay = DailyChallengeHelper.recordCompletion(day1.dateKey, day1.streak, day1.bestScore, 20261230, 950)
        assertEquals(1, day1Replay.streak)
        assertEquals(950, day1Replay.bestScore)
        val day1Lower = DailyChallengeHelper.recordCompletion(day1Replay.dateKey, day1Replay.streak, day1Replay.bestScore, 20261230, 600)
        assertEquals(1, day1Lower.streak)
        assertEquals(950, day1Lower.bestScore)

        // Consecutive day across year boundary increments streak
        val day2 = DailyChallengeHelper.recordCompletion(day1Lower.dateKey, day1Lower.streak, day1Lower.bestScore, 20261231, 700)
        assertEquals(2, day2.streak)
        assertEquals(700, day2.bestScore)
        val day3 = DailyChallengeHelper.recordCompletion(day2.dateKey, day2.streak, day2.bestScore, 20270101, 1100)
        assertEquals(3, day3.streak)
        assertEquals(1100, day3.bestScore)

        // Multi-day gap resets streak to 1
        val afterGap = DailyChallengeHelper.recordCompletion(day3.dateKey, day3.streak, day3.bestScore, 20270104, 500)
        assertEquals(1, afterGap.streak)
        assertEquals(500, afterGap.bestScore)

        // Display streak shows stored streak only when today or yesterday was completed
        assertEquals(3, DailyChallengeHelper.displayStreak(20270101, 3, 20270102))
        assertEquals(0, DailyChallengeHelper.displayStreak(20270101, 3, 20270104))
    }

    private fun inBounds(p: Vec2, margin: Float): Boolean =
        p.x >= margin && p.x <= WorldConfig.WIDTH - margin &&
            p.y >= margin && p.y <= WorldConfig.HEIGHT - margin
}
