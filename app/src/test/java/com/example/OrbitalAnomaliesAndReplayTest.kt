package com.example

import com.example.game.CampaignLevels
import com.example.game.OrbitalTelemetryMath
import com.example.physics.BodyType
import com.example.physics.CelestialBody
import com.example.physics.FlightOutcome
import com.example.physics.GravityPhysicsEngine
import com.example.physics.LevelDefinition
import com.example.physics.PortalPair
import com.example.physics.Projectile
import com.example.physics.ReplayEventTag
import com.example.physics.ReplayFrame
import com.example.physics.TargetOrb
import com.example.physics.TrailPoint
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for v2.3 orbital anomalies (antimatter repulsors, paired wormhole portals),
 * break-aware preview/live parity, Campaign Sectors 09–12 invariants, and replay frame caps.
 */
class OrbitalAnomaliesAndReplayTest {

    @Test
    fun `repulsor pushes outward clamps acceleration avoids NaN and grazes once`() {
        val repulsor = CelestialBody(
            id = "rep_test",
            position = Vec2(500f, 900f),
            radius = 56f,
            mass = 999_999f,
            type = BodyType.REPULSOR,
            slingshotBonusRadius = 150f
        )

        val (atCenter, _) = GravityPhysicsEngine.computeGravity(Vec2(500f, 900f), listOf(repulsor))
        assertTrue(atCenter.isFinite())

        val probe = Vec2(580f, 840f)
        val (accel, _) = GravityPhysicsEngine.computeGravity(probe, listOf(repulsor))
        assertTrue(accel.isFinite())
        assertTrue(accel.length() <= WorldConfig.MAX_ACCELERATION + 0.01f)
        val outwardDot = accel.dot(probe - repulsor.position)
        assertTrue("Expected outward repulsion dot > 0, got $outwardDot", outwardDot > 0f)

        val level = LevelDefinition(
            id = 201,
            code = "REP",
            titleEs = "Rep",
            titleEn = "Rep",
            launchPosition = Vec2(200f, 1200f),
            target = TargetOrb(basePosition = Vec2(850f, 300f)),
            bodies = listOf(repulsor)
        )
        val graze1 = GravityPhysicsEngine.step(
            Projectile(position = Vec2(620f, 900f), velocity = Vec2(0f, -240f)),
            level
        )
        assertEquals(1, graze1.newGrazedBodies.size)
        val graze2 = GravityPhysicsEngine.step(graze1.projectile, level)
        assertEquals(0, graze2.newGrazedBodies.size)
        assertTrue(graze2.projectile.grazedBodyIds.contains("rep_test"))

        val crash = GravityPhysicsEngine.step(
            Projectile(position = Vec2(540f, 900f), velocity = Vec2(-300f, 0f)),
            level
        )
        assertEquals(FlightOutcome.HIT_BODY, crash.outcome)
    }

    @Test
    fun `portal preserves speed exits with clearance avoids ping pong and guards zero velocity`() {
        val portal = PortalPair(
            id = "wh_t",
            centerA = Vec2(300f, 1000f),
            centerB = Vec2(700f, 600f),
            radius = 44f,
            exitMargin = 10f
        )
        val level = LevelDefinition(
            id = 202,
            code = "WMP",
            titleEs = "Portal",
            titleEn = "Portal",
            launchPosition = Vec2(300f, 1200f),
            target = TargetOrb(basePosition = Vec2(900f, 200f)),
            bodies = emptyList(),
            portals = listOf(portal)
        )

        val incomingVel = Vec2(0f, -540f)
        val enterRes = GravityPhysicsEngine.step(
            Projectile(position = Vec2(300f, 1020f), velocity = incomingVel),
            level
        )
        assertNotNull(enterRes.warpedPortal)
        assertTrue(enterRes.isJumpBreak)
        assertEquals(incomingVel.length(), enterRes.projectile.velocity.length(), 0.01f)
        assertEquals(incomingVel.normalized().x, enterRes.projectile.velocity.normalized().x, 0.001f)
        assertEquals(incomingVel.normalized().y, enterRes.projectile.velocity.normalized().y, 0.001f)

        val minClearance = portal.radius + WorldConfig.PROJECTILE_RADIUS + portal.exitMargin
        val exitDist = enterRes.projectile.position.distanceTo(portal.centerB)
        assertTrue("Expected exit distance >= $minClearance, got $exitDist", exitDist >= minClearance - 0.01f)

        // Cooldown prevents immediate ping-pong even if stepping directly through portalB
        var cooled = enterRes.projectile.copy(position = portal.centerB)
        repeat(WorldConfig.PORTAL_COOLDOWN_STEPS - 2) {
            val next = GravityPhysicsEngine.step(cooled, level)
            assertNull("Unexpected ping-pong warp during cooldown", next.warpedPortal)
            assertFalse(next.isJumpBreak)
            cooled = next.projectile.copy(position = portal.centerB)
        }

        // Near-zero velocity guard exits cleanly upward without NaN
        val zeroVelRes = GravityPhysicsEngine.step(
            Projectile(position = portal.centerA, velocity = Vec2.ZERO),
            level
        )
        assertTrue(zeroVelRes.isJumpBreak)
        assertTrue(zeroVelRes.projectile.position.isFinite())
        assertTrue(zeroVelRes.projectile.velocity.isFinite())
    }

    @Test
    fun `jump break fires only on warp step and preview matches live through repulsor and portal`() {
        val repulsor = CelestialBody(
            id = "r_combo",
            position = Vec2(420f, 1140f),
            radius = 48f,
            mass = 90f,
            type = BodyType.REPULSOR
        )
        val portal = PortalPair(
            id = "wh_combo",
            centerA = Vec2(280f, 1040f),
            centerB = Vec2(720f, 580f),
            radius = 52f,
            exitMargin = 12f
        )
        val level = LevelDefinition(
            id = 203,
            code = "PRV",
            titleEs = "Preview",
            titleEn = "Preview",
            launchPosition = Vec2(280f, 1240f),
            target = TargetOrb(basePosition = Vec2(900f, 200f)),
            bodies = listOf(repulsor),
            portals = listOf(portal)
        )

        val launchVel = Vec2(0f, -700f)
        val preview = GravityPhysicsEngine.predictTrajectoryPoints(
            initialVelocity = launchVel,
            level = level,
            worldTimeSeconds = 0f,
            totalSteps = 80,
            sampleEvery = 1
        )
        val jumpBreaks = preview.count { it.isJumpBreak }
        assertEquals("Expected exactly one jump break through portal", 1, jumpBreaks)

        var simulated = Projectile(position = level.launchPosition, velocity = launchVel)
        for (i in 1 until preview.size) {
            val res = GravityPhysicsEngine.step(simulated, level, WorldConfig.FIXED_DT, simulated.elapsedTime)
            simulated = res.projectile
            assertEquals("Step $i isJumpBreak mismatch", preview[i].isJumpBreak, res.isJumpBreak)
            assertEquals("Step $i X mismatch", preview[i].position.x, simulated.position.x, 0.001f)
            assertEquals("Step $i Y mismatch", preview[i].position.y, simulated.position.y, 0.001f)
        }
    }

    @Test
    fun `campaign has 15 sectors with intact 01 to 08 and valid 09 to 12 geometry`() {
        assertEquals(15, CampaignLevels.all.size)
        for (id in 1..8) {
            assertEquals("SEC-0$id", CampaignLevels.byId(id).code)
        }
        assertEquals("SEC-09", CampaignLevels.byId(9).code)
        assertEquals("SEC-10", CampaignLevels.byId(10).code)
        assertEquals("SEC-11", CampaignLevels.byId(11).code)
        assertEquals("SEC-12", CampaignLevels.byId(12).code)

        for (id in 9..12) {
            val level = CampaignLevels.byId(id)
            assertTrue("Launcher out of bounds in ${level.code}", inBounds(level.launchPosition, 40f))
            assertTrue("Target out of bounds in ${level.code}", inBounds(level.target.basePosition, 40f))

            for (i in level.bodies.indices) {
                val b = level.bodies[i]
                assertTrue("${level.code} body ${b.id} out of bounds", inBounds(b.position, b.radius))
                for (j in i + 1 until level.bodies.size) {
                    val other = level.bodies[j]
                    assertTrue(
                        "${level.code} bodies ${b.id} & ${other.id} overlap",
                        b.position.distanceTo(other.position) > b.radius + other.radius + 40f
                    )
                }
            }

            for (p in level.portals) {
                assertTrue("${level.code} portalA out of bounds", inBounds(p.centerA, p.radius))
                assertTrue("${level.code} portalB out of bounds", inBounds(p.centerB, p.radius))
                assertTrue(
                    "${level.code} portal too close to launcher",
                    p.centerA.distanceTo(level.launchPosition) > p.radius + WorldConfig.PROJECTILE_RADIUS + 40f &&
                        p.centerB.distanceTo(level.launchPosition) > p.radius + WorldConfig.PROJECTILE_RADIUS + 40f
                )
                assertTrue(
                    "${level.code} portal too close to target",
                    p.centerA.distanceTo(level.target.basePosition) > p.radius + level.target.radius + 40f &&
                        p.centerB.distanceTo(level.target.basePosition) > p.radius + level.target.radius + 40f
                )
                for (b in level.bodies) {
                    assertTrue(
                        "${level.code} portal ${p.id} overlaps body ${b.id}",
                        p.centerA.distanceTo(b.position) > p.radius + b.radius + 16f &&
                            p.centerB.distanceTo(b.position) > p.radius + b.radius + 16f
                    )
                }
            }
        }
    }

    @Test
    fun `replay buffer caps at MAX_REPLAY_FRAMES and ghost preserves jump break`() {
        val replayBuffer = mutableListOf<ReplayFrame>()
        for (i in 0 until 950) {
            OrbitalTelemetryMath.appendReplayFrame(
                replayBuffer,
                ReplayFrame(
                    position = Vec2(100f + i, 500f),
                    velocity = Vec2(10f, -200f),
                    isJumpBreak = i == 200,
                    eventTag = if (i == 200) ReplayEventTag.WARP else ReplayEventTag.NONE
                )
            )
        }
        assertEquals(WorldConfig.MAX_REPLAY_FRAMES, replayBuffer.size)
        replayBuffer.clear()
        assertTrue(replayBuffer.isEmpty())

        val ghostBuffer = mutableListOf<TrailPoint>()
        OrbitalTelemetryMath.appendGhostSample(ghostBuffer, TrailPoint(Vec2(100f, 100f), false))
        // Even with < 16f distance, isJumpBreak = true must always be retained
        OrbitalTelemetryMath.appendGhostSample(ghostBuffer, TrailPoint(Vec2(104f, 102f), true))
        assertEquals(2, ghostBuffer.size)
        assertTrue(ghostBuffer[1].isJumpBreak)
    }

    private fun inBounds(p: Vec2, margin: Float): Boolean =
        p.x >= margin && p.x <= WorldConfig.WIDTH - margin &&
            p.y >= margin && p.y <= WorldConfig.HEIGHT - margin
}
