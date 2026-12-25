package com.example.engine

import com.example.physics.BodyType
import com.example.physics.CelestialBody
import com.example.physics.LevelDefinition
import com.example.physics.LevelDifficulty
import com.example.physics.PortalPair
import com.example.physics.TargetOrb
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import kotlin.math.roundToInt

enum class SizePreset(
    val code: Int,
    val radius: Float,
    val mass: Float,
    val label: String
) {
    S(code = 0, radius = 44f, mass = 190f, label = "S"),
    M(code = 1, radius = 58f, mass = 290f, label = "M"),
    L(code = 2, radius = 74f, mass = 410f, label = "L");

    companion object {
        fun fromCode(code: Int): SizePreset? = entries.firstOrNull { it.code == code }
        fun next(current: SizePreset): SizePreset = when (current) {
            S -> M
            M -> L
            L -> S
        }
    }
}

enum class CustomBodyKind(val code: Int) {
    ATTRACTOR(0),
    REPULSOR(1);

    companion object {
        fun fromCode(code: Int): CustomBodyKind? = entries.firstOrNull { it.code == code }
    }
}

data class CustomBodySpec(
    val kind: CustomBodyKind = CustomBodyKind.ATTRACTOR,
    val size: SizePreset = SizePreset.M,
    val position: Vec2
)

data class CustomPortalSpec(
    val centerA: Vec2,
    val centerB: Vec2,
    val radius: Float = DEFAULT_PORTAL_RADIUS
) {
    companion object {
        const val DEFAULT_PORTAL_RADIUS = 44f
    }
}

data class CustomLevelSpec(
    val launcher: Vec2 = Vec2(500f, 1520f),
    val target: Vec2 = Vec2(500f, 304f),
    val targetRadius: Float = DEFAULT_TARGET_RADIUS,
    val bodies: List<CustomBodySpec> = listOf(
        CustomBodySpec(
            kind = CustomBodyKind.ATTRACTOR,
            size = SizePreset.M,
            position = Vec2(360f, 920f)
        )
    ),
    val portalPair: CustomPortalSpec? = null
) {
    /**
     * Converts this editable specification into an exact simulation [LevelDefinition].
     * Uses the identical world physics engine, graze radii, and portal exit clearance.
     */
    fun toLevelDefinition(codeTag: String = "CUSTOM"): LevelDefinition {
        val celestialBodies = bodies.mapIndexed { idx, b ->
            val bodyType = if (b.kind == CustomBodyKind.REPULSOR) BodyType.REPULSOR else BodyType.PLANET
            val accentHex = if (b.kind == CustomBodyKind.REPULSOR) 0xFFF43F5EL else 0xFFFBBF24L
            CelestialBody(
                id = "custom_body_$idx",
                position = b.position,
                radius = b.size.radius,
                mass = b.size.mass,
                type = bodyType,
                slingshotBonusRadius = b.size.radius * 2.15f,
                influenceRadius = b.size.radius * 4.8f,
                accentHex = accentHex
            )
        }
        val portals = if (portalPair != null) {
            listOf(
                PortalPair(
                    id = "custom_portal_0",
                    centerA = portalPair.centerA,
                    centerB = portalPair.centerB,
                    radius = portalPair.radius,
                    exitMargin = PORTAL_EXIT_MARGIN
                )
            )
        } else {
            emptyList()
        }
        return LevelDefinition(
            id = SANDBOX_LEVEL_ID,
            code = codeTag,
            titleEs = "Órbita Libre",
            titleEn = "Custom Orbit",
            launchPosition = launcher,
            target = TargetOrb(
                basePosition = target,
                radius = targetRadius
            ),
            bodies = celestialBodies,
            walls = emptyList(),
            portals = portals,
            parShots = 1,
            difficulty = LevelDifficulty.MEDIUM
        )
    }

    /**
     * Snaps coordinates onto the codec quantization grid so the edited and exported
     * revisions match 1:1 on clear-check proof of solvability.
     */
    fun quantized(): CustomLevelSpec = CustomLevelSpec(
        launcher = quantizePoint(launcher),
        target = quantizePoint(target),
        targetRadius = targetRadius.roundToInt().coerceIn(MIN_TARGET_RADIUS, MAX_TARGET_RADIUS).toFloat(),
        bodies = bodies.take(MAX_BODIES).map {
            it.copy(position = quantizePoint(it.position))
        },
        portalPair = portalPair?.let {
            it.copy(
                centerA = quantizePoint(it.centerA),
                centerB = quantizePoint(it.centerB),
                radius = CustomPortalSpec.DEFAULT_PORTAL_RADIUS
            )
        }
    )

    companion object {
        const val SANDBOX_LEVEL_ID = 900
        const val MAX_BODIES = 4
        const val MIN_TARGET_RADIUS = 28
        const val MAX_TARGET_RADIUS = 64
        const val DEFAULT_TARGET_RADIUS = 44f
        const val LAUNCHER_RADIUS = 28f
        const val SAFE_MARGIN_X = 72f
        const val SAFE_MARGIN_TOP = 152f
        const val SAFE_MARGIN_BOTTOM = 160f
        const val MIN_ELEMENT_GAP = 22f
        const val PORTAL_EXIT_MARGIN = 12f
        const val QUANT_STEP_X = 4f
        const val QUANT_STEP_Y = 8f

        fun quantizeX(x: Float): Float {
            val safe = if (x.isFinite()) x else 500f
            val q = (safe / QUANT_STEP_X).roundToInt().coerceIn(0, 250)
            return q * QUANT_STEP_X
        }

        fun quantizeY(y: Float): Float {
            val safe = if (y.isFinite()) y else 900f
            val q = (safe / QUANT_STEP_Y).roundToInt().coerceIn(0, 225)
            return q * QUANT_STEP_Y
        }

        fun quantizePoint(p: Vec2): Vec2 = Vec2(quantizeX(p.x), quantizeY(p.y))

        fun clampToSafeBounds(p: Vec2): Vec2 = Vec2(
            x = (if (p.x.isFinite()) p.x else 500f).coerceIn(SAFE_MARGIN_X, WorldConfig.WIDTH - SAFE_MARGIN_X),
            y = (if (p.y.isFinite()) p.y else 900f).coerceIn(SAFE_MARGIN_TOP, WorldConfig.HEIGHT - SAFE_MARGIN_BOTTOM)
        )

        fun defaultStarter(): CustomLevelSpec = CustomLevelSpec(
            launcher = Vec2(500f, 1504f),
            target = Vec2(500f, 304f),
            targetRadius = DEFAULT_TARGET_RADIUS,
            bodies = listOf(
                CustomBodySpec(
                    kind = CustomBodyKind.ATTRACTOR,
                    size = SizePreset.M,
                    position = Vec2(360f, 920f)
                )
            ),
            portalPair = null
        ).quantized()
    }
}

enum class CustomValidationError {
    TOO_MANY_BODIES,
    TARGET_RADIUS_OUT_OF_RANGE,
    OUT_OF_BOUNDS,
    LAUNCHER_TARGET_OVERLAP,
    BODY_OVERLAP_BODY,
    BODY_OVERLAP_LAUNCHER,
    BODY_OVERLAP_TARGET,
    PORTAL_OVERLAP_PORTAL,
    PORTAL_OVERLAP_BODY,
    PORTAL_OVERLAP_LAUNCHER,
    PORTAL_OVERLAP_TARGET
}

/**
 * Pure Kotlin geometric safety validation ensuring all Sandbox elements stay strictly
 * within safe world margins with non-overlapping radii and portal exit clearance.
 */
fun validateCustomLevel(spec: CustomLevelSpec): CustomValidationError? {
    if (spec.bodies.size > CustomLevelSpec.MAX_BODIES) {
        return CustomValidationError.TOO_MANY_BODIES
    }
    if (!spec.targetRadius.isFinite() ||
        spec.targetRadius < CustomLevelSpec.MIN_TARGET_RADIUS ||
        spec.targetRadius > CustomLevelSpec.MAX_TARGET_RADIUS
    ) {
        return CustomValidationError.TARGET_RADIUS_OUT_OF_RANGE
    }

    val minX = CustomLevelSpec.SAFE_MARGIN_X
    val maxX = WorldConfig.WIDTH - CustomLevelSpec.SAFE_MARGIN_X
    val minY = CustomLevelSpec.SAFE_MARGIN_TOP
    val maxY = WorldConfig.HEIGHT - CustomLevelSpec.SAFE_MARGIN_BOTTOM

    fun inBounds(p: Vec2): Boolean =
        p.isFinite() && p.x in minX..maxX && p.y in minY..maxY

    if (!inBounds(spec.launcher) || !inBounds(spec.target)) {
        return CustomValidationError.OUT_OF_BOUNDS
    }
    for (body in spec.bodies) {
        if (!inBounds(body.position)) return CustomValidationError.OUT_OF_BOUNDS
    }
    spec.portalPair?.let { pair ->
        if (!inBounds(pair.centerA) || !inBounds(pair.centerB)) {
            return CustomValidationError.OUT_OF_BOUNDS
        }
    }

    val gap = CustomLevelSpec.MIN_ELEMENT_GAP
    if (spec.launcher.distanceTo(spec.target) <
        CustomLevelSpec.LAUNCHER_RADIUS + spec.targetRadius + gap * 4f
    ) {
        return CustomValidationError.LAUNCHER_TARGET_OVERLAP
    }

    for (i in spec.bodies.indices) {
        val bi = spec.bodies[i]
        if (bi.position.distanceTo(spec.launcher) <
            bi.size.radius + CustomLevelSpec.LAUNCHER_RADIUS + gap
        ) {
            return CustomValidationError.BODY_OVERLAP_LAUNCHER
        }
        if (bi.position.distanceTo(spec.target) <
            bi.size.radius + spec.targetRadius + gap
        ) {
            return CustomValidationError.BODY_OVERLAP_TARGET
        }
        for (j in i + 1 until spec.bodies.size) {
            val bj = spec.bodies[j]
            if (bi.position.distanceTo(bj.position) < bi.size.radius + bj.size.radius + gap) {
                return CustomValidationError.BODY_OVERLAP_BODY
            }
        }
    }

    spec.portalPair?.let { pair ->
        val pr = pair.radius.coerceAtLeast(CustomPortalSpec.DEFAULT_PORTAL_RADIUS)
        val exitPad = CustomLevelSpec.PORTAL_EXIT_MARGIN + WorldConfig.PROJECTILE_RADIUS
        // Ensure portal A & B stay far enough apart to avoid immediate re-trigger ping-pong
        if (pair.centerA.distanceTo(pair.centerB) < pr * 2f + exitPad * 2f + gap) {
            return CustomValidationError.PORTAL_OVERLAP_PORTAL
        }
        for (portalPos in listOf(pair.centerA, pair.centerB)) {
            if (portalPos.distanceTo(spec.launcher) < pr + CustomLevelSpec.LAUNCHER_RADIUS + exitPad) {
                return CustomValidationError.PORTAL_OVERLAP_LAUNCHER
            }
            if (portalPos.distanceTo(spec.target) < pr + spec.targetRadius + gap) {
                return CustomValidationError.PORTAL_OVERLAP_TARGET
            }
            for (body in spec.bodies) {
                if (portalPos.distanceTo(body.position) < pr + body.size.radius + exitPad) {
                    return CustomValidationError.PORTAL_OVERLAP_BODY
                }
            }
        }
    }

    return null
}
