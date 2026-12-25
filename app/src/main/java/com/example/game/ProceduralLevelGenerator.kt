package com.example.game

import com.example.physics.BarrierWall
import com.example.physics.BodyType
import com.example.physics.CelestialBody
import com.example.physics.FlightOutcome
import com.example.physics.GravityPhysicsEngine
import com.example.physics.LevelDefinition
import com.example.physics.LevelDifficulty
import com.example.physics.Projectile
import com.example.physics.TargetOrb
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Deterministic procedural level generator for Infinite/Challenge mode.
 * Always accepts an explicit integer seed via kotlin.random.Random(seed)
 * so the same GRAV-XXXXXX code yields identical geometry on any device.
 * Bounded retry budget guarantees termination with a valid fallback layout.
 */
object ProceduralLevelGenerator {

    private const val MAX_GENERATION_ATTEMPTS = 24
    private const val MAX_BODY_PLACEMENT_ATTEMPTS = 60

    private val planetAccents = longArrayOf(
        0xFF22D3EEL,
        0xFF38BDF8L,
        0xFFF59E0BL,
        0xFFFBBF24L,
        0xFF34D399L
    )

    fun generate(sectorNumber: Int, seed: Int = SeedCodec.randomSeed()): LevelDefinition {
        val safeSeed = SeedCodec.mask24Bit(seed)
        val safeSector = sectorNumber.coerceAtLeast(1)
        val random = Random(safeSeed xor (safeSector * 7919))

        for (attempt in 0 until MAX_GENERATION_ATTEMPTS) {
            val candidate = buildCandidate(safeSector, random)
            if (isGeometricallyValid(candidate) && hasViableShot(candidate)) {
                return candidate
            }
        }

        return buildGuaranteedFallback(safeSector, Random(safeSeed xor 0x5A5A))
    }

    private fun buildCandidate(sector: Int, random: Random): LevelDefinition {
        val bodyCount = when {
            sector <= 2 -> 1
            sector <= 5 -> 2
            sector <= 9 -> 3
            else -> 3 + random.nextInt(0, 2)
        }.coerceAtMost(4)

        val launchPos = Vec2(
            x = random.nextFloatIn(190f, 810f),
            y = random.nextFloatIn(1380f, 1520f)
        )

        val targetRadius = (42f - sector * 0.6f).coerceIn(32f, 42f)
        val targetMoves = sector >= 3 && random.nextFloat() < 0.55f
        val targetAmp = if (targetMoves) random.nextFloatIn(90f, 190f) else 0f
        val targetX = random.nextFloatIn(170f + targetAmp * 0.5f, 830f - targetAmp * 0.5f)
            .coerceIn(170f, 830f)
        val targetY = random.nextFloatIn(270f, 430f)

        val target = TargetOrb(
            basePosition = Vec2(targetX, targetY),
            radius = targetRadius,
            moveAxis = if (targetMoves) Vec2(1f, 0f) else Vec2.ZERO,
            moveAmplitude = targetAmp,
            moveFrequencyHz = if (targetMoves) random.nextFloatIn(0.18f, 0.29f) else 0f,
            phaseOffset = random.nextFloatIn(0f, (2f * PI).toFloat())
        )

        val bodies = mutableListOf<CelestialBody>()
        var attempts = 0
        while (bodies.size < bodyCount && attempts < MAX_BODY_PLACEMENT_ATTEMPTS) {
            attempts++
            val roll = random.nextFloat()
            val type = when {
                sector >= 5 && roll < 0.28f -> BodyType.BLACK_HOLE
                sector >= 4 && roll < 0.50f -> BodyType.REPULSOR
                else -> BodyType.PLANET
            }
            val radius = when (type) {
                BodyType.BLACK_HOLE -> random.nextFloatIn(44f, 56f)
                BodyType.REPULSOR -> random.nextFloatIn(44f, 58f)
                BodyType.PLANET -> random.nextFloatIn(46f, 70f)
            }
            val mass = when (type) {
                BodyType.BLACK_HOLE -> random.nextFloatIn(210f, 275f)
                BodyType.REPULSOR -> random.nextFloatIn(145f, 195f)
                BodyType.PLANET -> random.nextFloatIn(115f, 185f)
            }
            val accent = when (type) {
                BodyType.BLACK_HOLE -> 0xFFFB7185L
                BodyType.REPULSOR -> 0xFFA78BFAL
                BodyType.PLANET -> planetAccents[random.nextInt(planetAccents.size)]
            }
            val pos = Vec2(
                x = random.nextFloatIn(170f, 830f),
                y = random.nextFloatIn(580f, 1190f)
            )
            if (isBodyClear(pos, radius, launchPos, target, bodies)) {
                bodies.add(
                    CelestialBody(
                        id = "inf_${sector}_${bodies.size}",
                        position = pos,
                        radius = radius,
                        mass = mass,
                        type = type,
                        slingshotBonusRadius = radius * 2.25f,
                        influenceRadius = if (type == BodyType.BLACK_HOLE) radius * 6.4f else radius * 4.9f,
                        accentHex = accent
                    )
                )
            }
        }

        val walls = mutableListOf<BarrierWall>()
        if (sector >= 3 && random.nextFloat() < 0.55f) {
            val sideLeft = random.nextBoolean()
            val wx = if (sideLeft) random.nextFloatIn(105f, 165f) else random.nextFloatIn(835f, 895f)
            val wyStart = random.nextFloatIn(520f, 720f)
            val wyEnd = (wyStart + random.nextFloatIn(320f, 520f)).coerceAtMost(WorldConfig.HEIGHT - 220f)
            walls.add(
                BarrierWall(
                    id = "inf_w_$sector",
                    start = Vec2(wx, wyStart),
                    end = Vec2(wx, wyEnd),
                    thickness = 16f,
                    reflective = true,
                    restitution = 0.90f
                )
            )
        }

        val difficulty = when {
            sector <= 2 -> LevelDifficulty.EASY
            sector <= 5 -> LevelDifficulty.MEDIUM
            sector <= 8 -> LevelDifficulty.HARD
            else -> LevelDifficulty.EXTREME
        }

        return LevelDefinition(
            id = 1000 + sector,
            code = "INF-${sector.toString().padStart(2, '0')}",
            titleEs = "Sector Infinito $sector",
            titleEn = "Infinite Sector $sector",
            launchPosition = launchPos,
            target = target,
            bodies = bodies,
            walls = walls,
            parShots = 1,
            difficulty = difficulty
        )
    }

    fun isGeometricallyValid(level: LevelDefinition): Boolean {
        if (level.bodies.isEmpty()) return false
        if (!inBounds(level.launchPosition) || !inBounds(level.target.basePosition)) return false
        if (level.launchPosition.distanceTo(level.target.basePosition) < 620f) return false

        for (i in level.bodies.indices) {
            val a = level.bodies[i]
            if (!inBounds(a.position) || !a.mass.isFinite() || a.mass <= 0f || !a.radius.isFinite() || a.radius <= 0f) {
                return false
            }
            if (a.position.distanceTo(level.launchPosition) < a.radius + 170f) return false
            if (a.position.distanceTo(level.target.basePosition) < a.radius + level.target.radius + level.target.moveAmplitude * 0.4f + 135f) {
                return false
            }
            for (j in i + 1 until level.bodies.size) {
                val b = level.bodies[j]
                if (a.position.distanceTo(b.position) < a.radius + b.radius + 125f) return false
            }
            for (wall in level.walls) {
                if (!inBounds(wall.start) || !inBounds(wall.end)) return false
                val d = GravityPhysicsEngine.segmentPointDistance(wall.start, wall.end, a.position)
                if (d < a.radius + 70f) return false
            }
        }
        return true
    }

    private fun inBounds(p: Vec2): Boolean =
        p.isFinite() && p.x in 0f..WorldConfig.WIDTH && p.y in 0f..WorldConfig.HEIGHT

    private fun hasViableShot(level: LevelDefinition): Boolean {
        val speeds = floatArrayOf(580f, 760f, 920f)
        val angleSteps = 14
        val startAngle = -152.0 * PI / 180.0
        val endAngle = -28.0 * PI / 180.0

        for (speed in speeds) {
            for (i in 0..angleSteps) {
                val t = i.toDouble() / angleSteps
                val angle = startAngle + (endAngle - startAngle) * t
                val velocity = Vec2(
                    x = (cos(angle) * speed).toFloat(),
                    y = (sin(angle) * speed).toFloat()
                )
                var proj = Projectile(position = level.launchPosition, velocity = velocity)
                for (stepIdx in 0 until 260) {
                    val res = GravityPhysicsEngine.step(
                        projectile = proj,
                        level = level,
                        dt = WorldConfig.FIXED_DT * 2f,
                        worldTimeSeconds = proj.elapsedTime
                    )
                    proj = res.projectile
                    if (res.outcome == FlightOutcome.HIT_TARGET) return true
                    if (proj.minTargetDistance < level.target.radius + 90f) return true
                    if (res.outcome != FlightOutcome.FLYING) break
                }
            }
        }
        return false
    }

    private fun isBodyClear(
        pos: Vec2,
        radius: Float,
        launch: Vec2,
        target: TargetOrb,
        existing: List<CelestialBody>
    ): Boolean {
        if (pos.distanceTo(launch) < radius + 190f) return false
        if (pos.distanceTo(target.basePosition) < radius + target.radius + 175f) return false
        for (other in existing) {
            if (pos.distanceTo(other.position) < radius + other.radius + 145f) return false
        }
        return true
    }

    private fun buildGuaranteedFallback(sector: Int, random: Random): LevelDefinition {
        val leftSide = random.nextBoolean()
        val planetX = if (leftSide) 360f else 640f
        return LevelDefinition(
            id = 1000 + sector,
            code = "INF-${sector.toString().padStart(2, '0')}",
            titleEs = "Sector Infinito $sector",
            titleEn = "Infinite Sector $sector",
            launchPosition = Vec2(if (leftSide) 240f else 760f, 1480f),
            target = TargetOrb(
                basePosition = Vec2(if (leftSide) 760f else 240f, 360f),
                radius = 40f
            ),
            bodies = listOf(
                CelestialBody(
                    id = "inf_fb_$sector",
                    position = Vec2(planetX, 920f),
                    radius = 66f,
                    mass = 155f,
                    type = BodyType.PLANET,
                    accentHex = planetAccents[sector % planetAccents.size]
                )
            ),
            difficulty = LevelDifficulty.MEDIUM
        )
    }

    private fun Random.nextFloatIn(min: Float, max: Float): Float =
        min + nextFloat() * (max - min)
}
