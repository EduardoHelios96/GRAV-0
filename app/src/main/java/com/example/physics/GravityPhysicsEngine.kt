package com.example.physics

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure 2D orbital gravity physics engine.
 * Supports Velocity Verlet integration, softened attractors/repulsors, reflective walls,
 * paired wormhole portals with anti-ping-pong cooldown, and jump-break trajectory preview.
 */
object GravityPhysicsEngine {

    /**
     * Pure Kotlin orbital body position at simulation time [simTime] (seconds).
     * Returns [body.position] unchanged when [body.orbit] is null.
     */
    fun bodyPositionAt(body: CelestialBody, simTime: Float): Vec2 {
        val orbit = body.orbit ?: return body.position
        if (!simTime.isFinite() || !orbit.radius.isFinite() || !orbit.angularSpeedRad.isFinite()) {
            return body.position
        }
        val angle = orbit.phaseRad + orbit.angularSpeedRad * simTime
        val x = orbit.pivot.x + cos(angle) * orbit.radius
        val y = orbit.pivot.y + sin(angle) * orbit.radius
        return Vec2(x, y).sanitize()
    }

    /**
     * Fills and returns [out] with body positions at [simTime], reusing the caller buffer
     * to avoid per-frame allocations at 120 FPS.
     */
    fun resolveBodyPositions(
        bodies: List<CelestialBody>,
        simTime: Float,
        out: Array<Vec2>? = null
    ): Array<Vec2> {
        val buffer = if (out != null && out.size == bodies.size) {
            out
        } else {
            Array(bodies.size) { Vec2.ZERO }
        }
        for (i in bodies.indices) {
            buffer[i] = bodyPositionAt(bodies[i], simTime)
        }
        return buffer
    }

    fun computeGravity(
        position: Vec2,
        bodies: List<CelestialBody>,
        simTime: Float = 0f
    ): Pair<Vec2, List<ForceVectorSample>> {
        val bodyPositions = resolveBodyPositions(bodies, simTime)
        return computeGravityAt(position, bodies, bodyPositions)
    }

    fun computeGravityAt(
        position: Vec2,
        bodies: List<CelestialBody>,
        bodyPositions: Array<Vec2>
    ): Pair<Vec2, List<ForceVectorSample>> {
        var total = Vec2.ZERO
        val samples = ArrayList<ForceVectorSample>(bodies.size)

        for (i in bodies.indices) {
            val body = bodies[i]
            val bodyPos = bodyPositions[i]
            val delta = bodyPos - position
            val distSq = delta.lengthSquared()
            val softenedSq = distSq + WorldConfig.SOFTENING_RADIUS * WorldConfig.SOFTENING_RADIUS
            val dist = sqrt(distSq)
            if (dist < Vec2.EPSILON || !softenedSq.isFinite() || softenedSq < Vec2.EPSILON) {
                continue
            }

            // Antimatter REPULSOR applies outward force with identical softening & clamp.
            val directionSign = if (body.type == BodyType.REPULSOR) -1f else 1f
            val invDist = 1f / dist
            val unitDir = Vec2(delta.x * invDist, delta.y * invDist)

            val rawMagnitude = (WorldConfig.GRAVITATIONAL_CONSTANT * abs(body.mass)) / softenedSq
            val clampedMagnitude = min(rawMagnitude, WorldConfig.MAX_ACCELERATION)
            val accel = (unitDir * (clampedMagnitude * directionSign)).sanitize()

            samples.add(ForceVectorSample(body.id, bodyPos, accel))
            total += accel
        }

        val clampedTotal = total.clampMagnitude(WorldConfig.MAX_ACCELERATION).sanitize()
        return clampedTotal to samples
    }

    fun computeLaunchVelocity(dragFromAnchor: Vec2): Vec2? {
        val rawLength = dragFromAnchor.length()
        if (rawLength < 18f || !rawLength.isFinite()) return null
        val clampedDrag = dragFromAnchor.clampMagnitude(WorldConfig.MAX_DRAG_DISTANCE)
        val launchVec = (-clampedDrag) * WorldConfig.LAUNCH_SPEED_RATIO
        val speed = launchVec.length()
        if (speed < WorldConfig.MIN_LAUNCH_SPEED) {
            return launchVec.normalized() * WorldConfig.MIN_LAUNCH_SPEED
        }
        return launchVec.clampMagnitude(WorldConfig.MAX_LAUNCH_SPEED).sanitize()
    }

    fun step(
        projectile: Projectile,
        level: LevelDefinition,
        dt: Float = WorldConfig.FIXED_DT,
        worldTimeSeconds: Float = projectile.elapsedTime,
        posBuffer0: Array<Vec2>? = null,
        posBuffer1: Array<Vec2>? = null
    ): PhysicsStepResult {
        val safeDt = dt.coerceIn(0f, 0.025f)
        val prevPos = projectile.position
        val prevVel = projectile.velocity

        val bodiesAt0 = resolveBodyPositions(level.bodies, worldTimeSeconds, posBuffer0)
        val (accel0, forceSamples) = computeGravityAt(prevPos, level.bodies, bodiesAt0)

        var nextPos = (prevPos + prevVel * safeDt + accel0 * (0.5f * safeDt * safeDt)).sanitize()
        val bodiesAt1 = resolveBodyPositions(level.bodies, worldTimeSeconds + safeDt, posBuffer1)
        val (accel1, nextSamples) = computeGravityAt(nextPos, level.bodies, bodiesAt1)
        var nextVel = (prevVel + (accel0 + accel1) * (0.5f * safeDt))
            .clampMagnitude(WorldConfig.MAX_SPEED)
            .sanitize()

        val nextTime = projectile.elapsedTime + safeDt
        val targetPos = level.target.positionAt(worldTimeSeconds + safeDt)
        var nextCooldown = (projectile.portalCooldownSteps - 1).coerceAtLeast(0)
        var warpedPortal: PortalPair? = null
        var isJumpBreak = false

        // Paired wormhole portal warp check with anti-ping-pong cooldown latch
        if (nextCooldown == 0 && level.portals.isNotEmpty()) {
            for (portal in level.portals) {
                val enterA = segmentPointDistance(prevPos, nextPos, portal.centerA) <= portal.radius + projectile.radius * 0.4f
                val enterB = !enterA && segmentPointDistance(prevPos, nextPos, portal.centerB) <= portal.radius + projectile.radius * 0.4f
                if (enterA || enterB) {
                    val exitCenter = if (enterA) portal.centerB else portal.centerA
                    val speed = nextVel.length()
                    val dir = if (speed >= 1e-4f) nextVel / speed else Vec2(0f, -1f)
                    val exitDist = portal.radius + projectile.radius + portal.exitMargin.coerceAtLeast(6f)
                    val rawExit = exitCenter + dir * exitDist
                    nextPos = Vec2(
                        x = rawExit.x.coerceIn(40f, WorldConfig.WIDTH - 40f),
                        y = rawExit.y.coerceIn(40f, WorldConfig.HEIGHT - 40f)
                    ).sanitize()
                    // Preserve exact velocity magnitude & direction
                    nextCooldown = WorldConfig.PORTAL_COOLDOWN_STEPS
                    warpedPortal = portal
                    isJumpBreak = true
                    break
                }
            }
        }

        // Skip barrier/graze swept segment checks across a teleport jump to prevent false hits in between A and B
        val sweepStart = if (isJumpBreak) nextPos else prevPos

        var bouncedWall: BarrierWall? = null
        var nextBounces = projectile.bounces
        for (wall in level.walls) {
            val hit = resolveBarrierCollision(sweepStart, nextPos, nextVel, projectile.radius, wall)
            if (hit != null) {
                if (!wall.reflective) {
                    val stoppedProjectile = projectile.copy(
                        position = hit.contactPoint,
                        velocity = Vec2.ZERO,
                        elapsedTime = nextTime,
                        portalCooldownSteps = nextCooldown
                    )
                    return PhysicsStepResult(
                        projectile = stoppedProjectile,
                        outcome = FlightOutcome.HIT_BARRIER,
                        hitPosition = hit.contactPoint,
                        warpedPortal = warpedPortal,
                        isJumpBreak = isJumpBreak,
                        targetPosition = targetPos,
                        resultantAcceleration = accel1,
                        forceSamples = nextSamples
                    )
                }
                nextPos = hit.resolvedPosition
                nextVel = hit.reflectedVelocity.clampMagnitude(WorldConfig.MAX_SPEED).sanitize()
                bouncedWall = wall
                nextBounces += 1
                break
            }
        }

        val targetDist = segmentPointDistance(sweepStart, nextPos, targetPos)
        val updatedMinTargetDist = min(projectile.minTargetDistance, targetDist)
        if (targetDist <= level.target.radius + projectile.radius) {
            val hitProjectile = projectile.copy(
                position = nextPos,
                velocity = nextVel,
                elapsedTime = nextTime,
                bounces = nextBounces,
                portalCooldownSteps = nextCooldown,
                minTargetDistance = updatedMinTargetDist
            )
            return PhysicsStepResult(
                projectile = hitProjectile,
                outcome = FlightOutcome.HIT_TARGET,
                hitPosition = nextPos,
                targetPosition = targetPos,
                bouncedWall = bouncedWall,
                warpedPortal = warpedPortal,
                isJumpBreak = isJumpBreak,
                resultantAcceleration = accel1,
                forceSamples = nextSamples
            )
        }

        val grazed = projectile.grazedBodyIds.toMutableSet()
        val activeGraze = mutableSetOf<String>()
        val newGrazes = mutableListOf<CelestialBody>()

        for (i in level.bodies.indices) {
            val body = level.bodies[i]
            val bodyPos = bodiesAt1[i]
            val dist = segmentPointDistance(sweepStart, nextPos, bodyPos)
            val collisionRadius = if (body.type == BodyType.BLACK_HOLE) {
                body.radius * 0.94f + projectile.radius * 0.7f
            } else {
                body.radius + projectile.radius
            }

            if (dist <= collisionRadius) {
                val impactProjectile = projectile.copy(
                    position = nextPos,
                    velocity = Vec2.ZERO,
                    elapsedTime = nextTime,
                    bounces = nextBounces,
                    portalCooldownSteps = nextCooldown,
                    grazedBodyIds = grazed,
                    activeGrazeBodyIds = activeGraze,
                    minTargetDistance = updatedMinTargetDist
                )
                return PhysicsStepResult(
                    projectile = impactProjectile,
                    outcome = FlightOutcome.HIT_BODY,
                    hitPosition = nextPos,
                    hitBody = body,
                    targetPosition = targetPos,
                    bouncedWall = bouncedWall,
                    warpedPortal = warpedPortal,
                    isJumpBreak = isJumpBreak,
                    resultantAcceleration = accel1,
                    forceSamples = nextSamples
                )
            }

            if (dist <= body.slingshotBonusRadius) {
                activeGraze.add(body.id)
                if (grazed.add(body.id)) {
                    newGrazes.add(body)
                }
            }
        }

        val updatedProjectile = projectile.copy(
            position = nextPos,
            velocity = nextVel,
            elapsedTime = nextTime,
            bounces = nextBounces,
            portalCooldownSteps = nextCooldown,
            grazedBodyIds = grazed,
            activeGrazeBodyIds = activeGraze,
            minTargetDistance = updatedMinTargetDist
        )

        val outOfBounds =
            nextPos.x < -WorldConfig.OUT_OF_BOUNDS_MARGIN ||
                nextPos.x > WorldConfig.WIDTH + WorldConfig.OUT_OF_BOUNDS_MARGIN ||
                nextPos.y < -WorldConfig.OUT_OF_BOUNDS_MARGIN ||
                nextPos.y > WorldConfig.HEIGHT + WorldConfig.OUT_OF_BOUNDS_MARGIN

        val outcome = when {
            outOfBounds -> FlightOutcome.OUT_OF_BOUNDS
            nextTime >= level.maxFlightTime -> FlightOutcome.TIMEOUT
            else -> FlightOutcome.FLYING
        }

        return PhysicsStepResult(
            projectile = updatedProjectile,
            outcome = outcome,
            hitPosition = if (outcome != FlightOutcome.FLYING) nextPos else null,
            newGrazedBodies = newGrazes,
            bouncedWall = bouncedWall,
            warpedPortal = warpedPortal,
            isJumpBreak = isJumpBreak,
            targetPosition = targetPos,
            resultantAcceleration = accel1,
            forceSamples = if (nextSamples.isNotEmpty()) nextSamples else forceSamples
        )
    }

    /**
     * Generates break-aware trajectory preview points using the exact same [step] integrator
     * used for live flight (including repulsors, portal cooldown, and wormhole jumps).
     */
    fun predictTrajectoryPoints(
        initialVelocity: Vec2,
        level: LevelDefinition,
        worldTimeSeconds: Float,
        totalSteps: Int = WorldConfig.PREVIEW_STEPS,
        sampleEvery: Int = WorldConfig.PREVIEW_SAMPLE_INTERVAL
    ): List<TrailPoint> {
        var simulated = Projectile(
            position = level.launchPosition,
            velocity = initialVelocity
        )
        val points = ArrayList<TrailPoint>(totalSteps / sampleEvery + 2)
        points.add(TrailPoint(simulated.position, isJumpBreak = false))
        var pendingBreak = false
        var stepTime = worldTimeSeconds
        val buf0 = Array(level.bodies.size) { Vec2.ZERO }
        val buf1 = Array(level.bodies.size) { Vec2.ZERO }

        for (i in 1..totalSteps) {
            val result = step(
                projectile = simulated,
                level = level,
                dt = WorldConfig.FIXED_DT,
                worldTimeSeconds = stepTime,
                posBuffer0 = buf0,
                posBuffer1 = buf1
            )
            stepTime += WorldConfig.FIXED_DT
            simulated = result.projectile
            if (result.isJumpBreak) pendingBreak = true

            if (pendingBreak || i % sampleEvery == 0 || result.outcome != FlightOutcome.FLYING) {
                points.add(TrailPoint(simulated.position, isJumpBreak = pendingBreak))
                pendingBreak = false
            }
            if (result.outcome != FlightOutcome.FLYING) break
        }
        return points
    }

    fun predictTrajectory(
        initialVelocity: Vec2,
        level: LevelDefinition,
        worldTimeSeconds: Float,
        totalSteps: Int = WorldConfig.PREVIEW_STEPS,
        sampleEvery: Int = WorldConfig.PREVIEW_SAMPLE_INTERVAL
    ): List<Vec2> = predictTrajectoryPoints(
        initialVelocity = initialVelocity,
        level = level,
        worldTimeSeconds = worldTimeSeconds,
        totalSteps = totalSteps,
        sampleEvery = sampleEvery
    ).map { it.position }

    fun segmentPointDistance(a: Vec2, b: Vec2, p: Vec2): Float {
        val ab = b - a
        val abLenSq = ab.lengthSquared()
        if (abLenSq < Vec2.EPSILON) return a.distanceTo(p)
        val t = ((p - a).dot(ab) / abLenSq).coerceIn(0f, 1f)
        val closest = a + ab * t
        return closest.distanceTo(p)
    }

    private data class BarrierHit(
        val contactPoint: Vec2,
        val resolvedPosition: Vec2,
        val reflectedVelocity: Vec2
    )

    private fun resolveBarrierCollision(
        prevPos: Vec2,
        nextPos: Vec2,
        velocity: Vec2,
        radius: Float,
        wall: BarrierWall
    ): BarrierHit? {
        val ab = wall.end - wall.start
        val abLenSq = ab.lengthSquared()
        if (abLenSq < Vec2.EPSILON) return null

        val hitThreshold = radius + wall.thickness * 0.5f
        val t = ((nextPos - wall.start).dot(ab) / abLenSq).coerceIn(0f, 1f)
        val closest = wall.start + ab * t
        val toPoint = nextPos - closest
        val dist = toPoint.length()

        if (dist > hitThreshold) return null

        val normal = if (dist > Vec2.EPSILON) {
            toPoint / dist
        } else {
            val rawNormal = Vec2(-ab.y, ab.x).normalized()
            if ((prevPos - closest).dot(rawNormal) >= 0f) rawNormal else -rawNormal
        }

        val vn = velocity.dot(normal)
        if (vn >= 0f) return null

        val reflected = (velocity - normal * (2f * vn)) * wall.restitution
        val resolved = closest + normal * (hitThreshold + 1.5f)
        return BarrierHit(
            contactPoint = closest,
            resolvedPosition = resolved,
            reflectedVelocity = reflected
        )
    }
}
