package com.example.game

import com.example.engine.CustomLevelSpec
import com.example.engine.LevelDecodeError
import com.example.engine.MedalsHelper
import com.example.engine.ParticleSnapshot
import com.example.engine.SkillMedal
import com.example.engine.TrailStyle
import com.example.physics.FlightOutcome
import com.example.physics.ForceVectorSample
import com.example.physics.LevelDefinition
import com.example.physics.Projectile
import com.example.physics.ReplayFrame
import com.example.physics.TrailPoint
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.roundToInt

enum class GameScreen {
    HOME,
    CAMPAIGN_SELECT,
    PLAYING,
    SANDBOX,
    HANGAR
}

enum class GameMode {
    CAMPAIGN,
    INFINITE,
    SANDBOX_TEST
}

enum class PlayPhase {
    AIMING,
    FLYING,
    CELESTIAL_HIT,
    VICTORY_SCREEN,
    REPLAYING,
    DEFEAT
}

/**
 * Sampled trajectory of the last failed shot for the current sector.
 * Points are sampled every 14f–18f virtual world units and strictly capped at 120 points.
 * Jump breaks across wormhole warps are always preserved so renderers use Path.moveTo.
 */
data class GhostTrail(
    val points: List<TrailPoint>,
    val angleDeg: Float,
    val powerPct: Int,
    val launchDir: Vec2
) {
    constructor(
        points: List<Vec2>,
        angleDeg: Float,
        powerPct: Int,
        launchDir: Vec2,
        @Suppress("UNUSED_PARAMETER") legacy: Boolean = true
    ) : this(
        points = points.map { TrailPoint(it, isJumpBreak = false) },
        angleDeg = angleDeg,
        powerPct = powerPct,
        launchDir = launchDir
    )
}

/**
 * Live sniper telemetry displayed near the aiming finger (clamped inside screen bounds).
 */
data class AimTelemetry(
    val angleDeg: Float,
    val powerPct: Int,
    val isBelowThreshold: Boolean,
    val deltaAngleDeg: Float? = null,
    val deltaPowerPct: Int? = null,
    val dragWorldPos: Vec2 = Vec2.ZERO
)

object OrbitalTelemetryMath {
    const val LAUNCH_THRESHOLD_WORLD = 18f
    const val GHOST_SAMPLE_DIST_SQ = 16f * 16f
    const val GHOST_MAX_POINTS = 120

    /**
     * Computes signed shortest angular difference in degrees normalized to (-180f, 180f].
     */
    fun shortestAngleDelta(currentDeg: Float, previousDeg: Float): Float {
        if (!currentDeg.isFinite() || !previousDeg.isFinite()) return 0f
        var diff = (currentDeg - previousDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff <= -180f) diff += 360f
        return diff
    }

    /**
     * Converts slingshot drag vector into launch angle (degrees, 0° = right, 90° = straight up)
     * and power percentage (0..100), guarding against zero-length vectors and NaN.
     */
    fun computeTelemetry(
        dragFromAnchor: Vec2,
        launchPosition: Vec2,
        ghost: GhostTrail?
    ): AimTelemetry {
        val len = dragFromAnchor.length()
        if (!len.isFinite() || len < Vec2.EPSILON) {
            return AimTelemetry(
                angleDeg = 0f,
                powerPct = 0,
                isBelowThreshold = true,
                dragWorldPos = launchPosition
            )
        }
        val isBelow = len < LAUNCH_THRESHOLD_WORLD
        // Slingshot fires opposite to pullback direction; invert Y so upward shots read positive (+90°).
        val launchDir = -dragFromAnchor
        val rawAngleRad = atan2(-launchDir.y, launchDir.x)
        val angleDeg = if (rawAngleRad.isFinite()) (rawAngleRad * (180.0 / PI)).toFloat() else 0f
        val powerPct = ((len / WorldConfig.MAX_DRAG_DISTANCE) * 100f)
            .roundToInt()
            .coerceIn(0, 100)

        val dAngle = if (ghost != null && !isBelow) shortestAngleDelta(angleDeg, ghost.angleDeg) else null
        val dPower = if (ghost != null && !isBelow) powerPct - ghost.powerPct else null

        return AimTelemetry(
            angleDeg = angleDeg,
            powerPct = powerPct,
            isBelowThreshold = isBelow,
            deltaAngleDeg = dAngle,
            deltaPowerPct = dPower,
            dragWorldPos = launchPosition + dragFromAnchor
        )
    }

    fun appendGhostSample(buffer: MutableList<TrailPoint>, point: TrailPoint) {
        if (!point.position.isFinite() || buffer.size >= GHOST_MAX_POINTS) return
        if (buffer.isEmpty() || point.isJumpBreak || buffer.last().position.distanceSquaredTo(point.position) >= GHOST_SAMPLE_DIST_SQ) {
            buffer.add(point)
        }
    }

    @JvmName("appendGhostVec2Sample")
    fun appendGhostSample(buffer: MutableList<Vec2>, point: Vec2) {
        if (!point.isFinite() || buffer.size >= GHOST_MAX_POINTS) return
        if (buffer.isEmpty() || buffer.last().distanceSquaredTo(point) >= GHOST_SAMPLE_DIST_SQ) {
            buffer.add(point)
        }
    }

    fun appendReplayFrame(
        buffer: MutableList<ReplayFrame>,
        frame: ReplayFrame,
        maxFrames: Int = WorldConfig.MAX_REPLAY_FRAMES
    ) {
        if (!frame.position.isFinite() || !frame.velocity.isFinite()) return
        if (buffer.size >= maxFrames) return
        buffer.add(frame)
    }
}

data class RoundScoreBreakdown(
    val basePoints: Int = 0,
    val grazeCount: Int = 0,
    val grazePoints: Int = 0,
    val bounceCount: Int = 0,
    val bouncePoints: Int = 0,
    val firstTryBonus: Int = 0,
    val multiplier: Float = 1f,
    val totalPoints: Int = 0,
    val stars: Int = 1,
    val isNewRecord: Boolean = false
)

data class GameState(
    val screen: GameScreen = GameScreen.HOME,
    val mode: GameMode = GameMode.CAMPAIGN,
    val phase: PlayPhase = PlayPhase.AIMING,
    val level: LevelDefinition = CampaignLevels.all.first(),
    val worldTimeSeconds: Float = 0f,
    val shotsThisLevel: Int = 0,
    val currentMultiplier: Float = 1f,
    val infiniteStreak: Int = 0,
    val infiniteRunScore: Int = 0,
    val lastOutcome: FlightOutcome = FlightOutcome.FLYING,
    val hitBodyTypeIsBlackHole: Boolean = false,
    val projectile: Projectile = Projectile(
        position = CampaignLevels.all.first().launchPosition,
        velocity = Vec2.ZERO
    ),
    val trail: List<TrailPoint> = emptyList(),
    val ghostTrail: GhostTrail? = null,
    val aimDragVector: Vec2? = null,
    val aimTelemetry: AimTelemetry? = null,
    val previewPoints: List<TrailPoint> = emptyList(),
    val lastTargetPosition: Vec2 = CampaignLevels.all.first().target.basePosition,
    val lastAcceleration: Vec2 = Vec2.ZERO,
    val lastForceSamples: List<ForceVectorSample> = emptyList(),
    val fx: ParticleSnapshot = ParticleSnapshot(),
    val roundScore: RoundScoreBreakdown? = null,
    val screenShakeMagnitude: Float = 0f,
    val progress: SavedProgress = SavedProgress(),
    val isCampaignComplete: Boolean = false,
    val nextSectorSubtitle: String = "",
    val currentSeed: Int? = null,
    val currentSeedCode: String? = null,
    val currentSeedBestScore: Int = 0,
    val showSeedDialog: Boolean = false,
    val seedInputError: Boolean = false,
    val replayFrames: List<ReplayFrame> = emptyList(),
    val replayProgress: Float = 0f,
    val replayPosition: Vec2? = null,
    val replayVelocity: Vec2 = Vec2.ZERO,
    val replayTrail: List<TrailPoint> = emptyList(),
    val replaySimTime: Float = 0f,
    val isDailyChallenge: Boolean = false,
    val dailyDateKey: Int? = null,
    val dailySeedCode: String = "",
    val dailyCompletedToday: Boolean = false,
    val dailyCurrentStreak: Int = 0,
    val isSharingCard: Boolean = false,
    val activeOnboardingCueFlag: Int = OnboardingFlags.FLAG_NONE,
    val editingSpec: CustomLevelSpec = CustomLevelSpec.defaultStarter(),
    val activeDraftId: Int? = null,
    val editingRevision: Int = 1,
    val verifiedRevision: Int? = null,
    val verifiedCustomCode: String? = null,
    val showImportCodeDialog: Boolean = false,
    val importCodeError: LevelDecodeError? = null,
    val newlyUnlockedMedals: List<SkillMedal> = emptyList(),
    val newlyUnlockedTrails: List<TrailStyle> = emptyList()
) {
    val zoneInfo: SectorZoneInfo
        get() = SectorZoneProgress.from(
            sectorNumber = if (mode == GameMode.INFINITE) infiniteStreak + 1 else level.id
        )
    val sectorBlockSize: Int get() = zoneInfo.zoneSize
    val sectorBlockIndex: Int get() = zoneInfo.stepInZone
    val totalStarsEarned: Int get() = SectorMasteryHelper.totalStars(progress.levelBestStars)
    val isSandboxVerified: Boolean get() = verifiedRevision != null && verifiedRevision == editingRevision
    val unlockedMedalsCount: Int get() = MedalsHelper.unlockedCount(progress.medalsMask)
    val activeTrailStyle: TrailStyle
        get() = TrailStyle.effectiveTrail(
            selected = TrailStyle.fromId(progress.selectedTrailId),
            totalStars = totalStarsEarned,
            dailyStreak = dailyCurrentStreak,
            verifiedCustomCount = progress.verifiedCustomCount
        )
}

data class SectorZoneInfo(
    val zoneNumber: Int,
    val stepInZone: Int,
    val zoneSize: Int = SectorZoneProgress.SECTORS_PER_ZONE
) {
    val zoneCode: String get() = "Z$zoneNumber"
    val label: String get() = "$zoneCode · $stepInZone/$zoneSize"
}

object SectorZoneProgress {
    const val SECTORS_PER_ZONE = 5

    /**
     * Maps any 1-based sector number into a 5-sector zone:
     * 1..5 -> Z1 · 1/5..5/5, 6..10 -> Z2 · 1/5..5/5, 11..15 -> Z3 · 1/5..5/5, etc.
     */
    fun from(sectorNumber: Int): SectorZoneInfo {
        val safeNumber = sectorNumber.coerceAtLeast(1)
        val zeroBased = safeNumber - 1
        return SectorZoneInfo(
            zoneNumber = (zeroBased / SECTORS_PER_ZONE) + 1,
            stepInZone = (zeroBased % SECTORS_PER_ZONE) + 1,
            zoneSize = SECTORS_PER_ZONE
        )
    }
}
