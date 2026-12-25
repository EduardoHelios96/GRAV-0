package com.example.physics

import kotlin.math.PI
import kotlin.math.sin

/**
 * Fixed virtual world dimensions. Rendered proportionally with letterboxing/centering
 * so gameplay physics remain identical across all screen sizes and aspect ratios.
 */
object WorldConfig {
    const val WIDTH = 1000f
    const val HEIGHT = 1800f
    const val GRAVITATIONAL_CONSTANT = 125_000f
    const val SOFTENING_RADIUS = 38f
    const val MAX_ACCELERATION = 2_400f
    const val MAX_SPEED = 1_550f
    const val MIN_LAUNCH_SPEED = 190f
    const val MAX_LAUNCH_SPEED = 980f
    const val MAX_DRAG_DISTANCE = 250f
    const val LAUNCH_SPEED_RATIO = MAX_LAUNCH_SPEED / MAX_DRAG_DISTANCE
    const val PROJECTILE_RADIUS = 13f
    const val FIXED_DT = 1f / 120f
    const val MAX_FRAME_DT = 0.05f
    const val MAX_FLIGHT_TIME = 11.5f
    const val OUT_OF_BOUNDS_MARGIN = 150f
    const val PREVIEW_STEPS = 72
    const val PREVIEW_SAMPLE_INTERVAL = 2
    const val PORTAL_COOLDOWN_STEPS = 14
    const val MAX_REPLAY_FRAMES = 600
}

enum class BodyType {
    PLANET,
    BLACK_HOLE,
    REPULSOR
}

/**
 * Circular orbital motion around [pivot] at constant [angularSpeedRad] (rad/s).
 * Set [phaseRad] offset by PI for equal-mass binary pairs sharing a barycenter.
 */
data class OrbitParams(
    val pivot: Vec2,
    val radius: Float,
    val angularSpeedRad: Float,
    val phaseRad: Float = 0f
)

/**
 * Gravitational celestial body affecting the projectile.
 */
data class CelestialBody(
    val id: String,
    val position: Vec2,
    val radius: Float,
    val mass: Float,
    val type: BodyType = BodyType.PLANET,
    val slingshotBonusRadius: Float = radius * 2.15f,
    val influenceRadius: Float = radius * 4.8f,
    val accentHex: Long = 0xFF38BDF8L,
    val orbit: OrbitParams? = null
)

/**
 * Paired wormhole portal (A <-> B) preserving speed magnitude and direction
 * with anti-ping-pong cooldown protection.
 */
data class PortalPair(
    val id: String,
    val centerA: Vec2,
    val centerB: Vec2,
    val radius: Float = 44f,
    val exitMargin: Float = 10f,
    val colorHex: Long = 0xFF2DD4BFL,
    val secondaryHex: Long = 0xFF38BDF8L,
    val glyphCount: Int = 1
)

/**
 * Energy shield / barrier line segment.
 */
data class BarrierWall(
    val id: String,
    val start: Vec2,
    val end: Vec2,
    val thickness: Float = 14f,
    val reflective: Boolean = true,
    val restitution: Float = 0.88f
)

/**
 * Target portal. Supports stationary and sinusoidal oscillating paths.
 */
data class TargetOrb(
    val basePosition: Vec2,
    val radius: Float = 38f,
    val moveAxis: Vec2 = Vec2.ZERO,
    val moveAmplitude: Float = 0f,
    val moveFrequencyHz: Float = 0f,
    val phaseOffset: Float = 0f
) {
    fun positionAt(timeSeconds: Float): Vec2 {
        if (moveAmplitude <= 0f || moveFrequencyHz <= 0f) return basePosition
        val angle = (2.0 * PI * moveFrequencyHz * timeSeconds + phaseOffset).toFloat()
        val offset = moveAxis.normalized() * (sin(angle) * moveAmplitude)
        return basePosition + offset
    }
}

/**
 * Sampled trajectory point carrying [isJumpBreak] so renderers call Path.moveTo
 * across wormhole warps instead of drawing a stray diagonal line.
 */
data class TrailPoint(
    val position: Vec2,
    val isJumpBreak: Boolean = false
)

enum class ReplayEventTag {
    NONE,
    GRAZE,
    WARP,
    HIT
}

data class ReplayFrame(
    val position: Vec2,
    val velocity: Vec2,
    val isJumpBreak: Boolean = false,
    val eventTag: ReplayEventTag = ReplayEventTag.NONE,
    val simTime: Float = 0f
)

data class Projectile(
    val position: Vec2,
    val velocity: Vec2,
    val radius: Float = WorldConfig.PROJECTILE_RADIUS,
    val elapsedTime: Float = 0f,
    val bounces: Int = 0,
    val portalCooldownSteps: Int = 0,
    val grazedBodyIds: Set<String> = emptySet(),
    val activeGrazeBodyIds: Set<String> = emptySet(),
    val minTargetDistance: Float = Float.MAX_VALUE
)

enum class LevelDifficulty {
    EASY,
    MEDIUM,
    HARD,
    EXTREME
}

data class LevelDefinition(
    val id: Int,
    val code: String,
    val titleEs: String,
    val titleEn: String,
    val launchPosition: Vec2,
    val target: TargetOrb,
    val bodies: List<CelestialBody>,
    val walls: List<BarrierWall> = emptyList(),
    val portals: List<PortalPair> = emptyList(),
    val parShots: Int = 1,
    val difficulty: LevelDifficulty = LevelDifficulty.EASY,
    val maxFlightTime: Float = WorldConfig.MAX_FLIGHT_TIME
)

data class ForceVectorSample(
    val bodyId: String,
    val origin: Vec2,
    val acceleration: Vec2
)

enum class FlightOutcome {
    FLYING,
    HIT_TARGET,
    HIT_BODY,
    HIT_BARRIER,
    OUT_OF_BOUNDS,
    TIMEOUT
}

data class PhysicsStepResult(
    val projectile: Projectile,
    val outcome: FlightOutcome,
    val hitPosition: Vec2? = null,
    val hitBody: CelestialBody? = null,
    val newGrazedBodies: List<CelestialBody> = emptyList(),
    val bouncedWall: BarrierWall? = null,
    val warpedPortal: PortalPair? = null,
    val isJumpBreak: Boolean = false,
    val targetPosition: Vec2,
    val resultantAcceleration: Vec2,
    val forceSamples: List<ForceVectorSample>
)
