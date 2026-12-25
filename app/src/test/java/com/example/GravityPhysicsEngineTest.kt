package com.example

import com.example.game.CampaignLevels
import com.example.game.ProceduralLevelGenerator
import com.example.physics.BarrierWall
import com.example.physics.BodyType
import com.example.physics.CelestialBody
import com.example.physics.FlightOutcome
import com.example.physics.GravityPhysicsEngine
import com.example.physics.LevelDefinition
import com.example.physics.Projectile
import com.example.physics.TargetOrb
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GravityPhysicsEngineTest {

    @Test
    fun `gravity softening avoids NaN and clamps singularity acceleration`() {
        val body = CelestialBody(
            id = "bh",
            position = Vec2(500f, 900f),
            radius = 50f,
            mass = 999_999f,
            type = BodyType.BLACK_HOLE
        )
        val (exactCenterAccel, _) = GravityPhysicsEngine.computeGravity(Vec2(500f, 900f), listOf(body))
        assertTrue(exactCenterAccel.isFinite())

        val (nearAccel, samples) = GravityPhysicsEngine.computeGravity(Vec2(500.5f, 900f), listOf(body))
        assertTrue(nearAccel.isFinite())
        assertTrue(nearAccel.length() <= WorldConfig.MAX_ACCELERATION + 0.01f)
        assertEquals(1, samples.size)
    }

    @Test
    fun `repulsor pushes projectile away from center`() {
        val repulsor = CelestialBody(
            id = "rep",
            position = Vec2(500f, 900f),
            radius = 50f,
            mass = 180f,
            type = BodyType.REPULSOR
        )
        val (accel, _) = GravityPhysicsEngine.computeGravity(Vec2(600f, 900f), listOf(repulsor))
        assertTrue("Expected positive X repulsion force, got ${accel.x}", accel.x > 0f)
    }

    @Test
    fun `trajectory preview matches live physics integration exactly`() {
        val level = CampaignLevels.byId(3)
        val initialVelocity = Vec2(280f, -720f)
        val preview = GravityPhysicsEngine.predictTrajectory(
            initialVelocity = initialVelocity,
            level = level,
            worldTimeSeconds = 0f,
            totalSteps = 40,
            sampleEvery = 1
        )
        assertTrue(preview.size > 10)

        var simulated = Projectile(position = level.launchPosition, velocity = initialVelocity)
        for (idx in 1 until preview.size) {
            val res = GravityPhysicsEngine.step(simulated, level, WorldConfig.FIXED_DT, simulated.elapsedTime)
            simulated = res.projectile
            assertEquals(preview[idx].x, simulated.position.x, 0.001f)
            assertEquals(preview[idx].y, simulated.position.y, 0.001f)
        }
    }

    @Test
    fun `slingshot graze triggers once per body without double counting`() {
        val planet = CelestialBody(
            id = "p_graze",
            position = Vec2(500f, 900f),
            radius = 50f,
            mass = 80f,
            slingshotBonusRadius = 130f
        )
        val level = LevelDefinition(
            id = 99,
            code = "TST",
            titleEs = "Test",
            titleEn = "Test",
            launchPosition = Vec2(400f, 1100f),
            target = TargetOrb(basePosition = Vec2(500f, 200f)),
            bodies = listOf(planet)
        )
        val p1 = Projectile(position = Vec2(600f, 900f), velocity = Vec2(0f, -200f))
        val step1 = GravityPhysicsEngine.step(p1, level)
        assertEquals(1, step1.newGrazedBodies.size)

        val step2 = GravityPhysicsEngine.step(step1.projectile, level)
        assertEquals(0, step2.newGrazedBodies.size)
        assertTrue(step2.projectile.grazedBodyIds.contains("p_graze"))
    }

    @Test
    fun `reflective barrier bounces incoming projectile velocity`() {
        val wall = BarrierWall(
            id = "w1",
            start = Vec2(700f, 400f),
            end = Vec2(700f, 1200f),
            thickness = 16f,
            reflective = true,
            restitution = 0.9f
        )
        val level = LevelDefinition(
            id = 98,
            code = "BNC",
            titleEs = "Bounce",
            titleEn = "Bounce",
            launchPosition = Vec2(200f, 800f),
            target = TargetOrb(basePosition = Vec2(200f, 300f)),
            bodies = emptyList(),
            walls = listOf(wall)
        )
        val incoming = Projectile(position = Vec2(682f, 800f), velocity = Vec2(900f, 0f))
        val res = GravityPhysicsEngine.step(incoming, level, dt = 0.02f)
        assertNotNull(res.bouncedWall)
        assertTrue("Expected reflected negative X velocity, got ${res.projectile.velocity.x}", res.projectile.velocity.x < 0f)
        assertEquals(FlightOutcome.FLYING, res.outcome)
    }

    @Test
    fun `all campaign levels have valid non-overlapping geometry`() {
        assertTrue("Expected at least 8 campaign levels", CampaignLevels.all.size >= 8)
        for (level in CampaignLevels.all) {
            for (body in level.bodies) {
                assertFalse(
                    "Level ${level.code} body ${body.id} overlaps launcher",
                    body.position.distanceTo(level.launchPosition) <= body.radius + WorldConfig.PROJECTILE_RADIUS + 40f
                )
                assertFalse(
                    "Level ${level.code} body ${body.id} overlaps target base",
                    body.position.distanceTo(level.target.basePosition) <= body.radius + level.target.radius + 40f
                )
            }
        }
    }

    @Test
    fun `zero length vector normalize returns zero safely without NaN`() {
        val norm = Vec2.ZERO.normalized()
        assertEquals(0f, norm.x, 0.0001f)
        assertEquals(0f, norm.y, 0.0001f)
        assertTrue(norm.isFinite())
    }

    @Test
    fun `projectile detects target hit and planet crash accurately`() {
        val planet = CelestialBody(
            id = "p_crash",
            position = Vec2(500f, 900f),
            radius = 55f,
            mass = 120f
        )
        val level = LevelDefinition(
            id = 97,
            code = "COL",
            titleEs = "Col",
            titleEn = "Col",
            launchPosition = Vec2(500f, 1200f),
            target = TargetOrb(basePosition = Vec2(500f, 300f), radius = 40f),
            bodies = listOf(planet)
        )

        val hitTarget = GravityPhysicsEngine.step(
            Projectile(position = Vec2(500f, 330f), velocity = Vec2(0f, -400f)),
            level
        )
        assertEquals(FlightOutcome.HIT_TARGET, hitTarget.outcome)

        val hitBody = GravityPhysicsEngine.step(
            Projectile(position = Vec2(500f, 960f), velocity = Vec2(0f, -400f)),
            level
        )
        assertEquals(FlightOutcome.HIT_BODY, hitBody.outcome)
        assertEquals("p_crash", hitBody.hitBody?.id)
    }

    @Test
    fun `procedural generator produces valid playable sectors`() {
        for (sector in 1..10) {
            val level = ProceduralLevelGenerator.generate(sectorNumber = sector, seed = 100 + sector)
            assertTrue(
                "Procedural sector $sector failed geometry validation",
                ProceduralLevelGenerator.isGeometricallyValid(level)
            )
            assertTrue(level.bodies.isNotEmpty())
        }
    }
}
