package com.example.ui.screens

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import com.example.engine.SpacetimeGrid
import com.example.game.AimTelemetry
import com.example.game.GameCopy
import com.example.game.GameState
import com.example.game.GhostTrail
import com.example.game.LocalGameStrings
import com.example.game.OnboardingFlags
import com.example.game.PlayPhase
import com.example.physics.BarrierWall
import com.example.physics.BodyType
import com.example.physics.CelestialBody
import com.example.physics.GravityPhysicsEngine
import com.example.physics.PortalPair
import com.example.physics.TrailPoint
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import com.example.ui.components.StarfieldGenerator
import com.example.ui.components.WorldTransform
import com.example.ui.components.drawDeepSpaceBackdrop
import com.example.ui.theme.OrbitalCyan
import com.example.ui.theme.PortalTeal
import com.example.ui.theme.RepulsorCrimson
import com.example.ui.theme.RepulsorMagenta
import com.example.ui.theme.SingularityCoral
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.StarWhite
import com.example.ui.theme.TargetEmerald
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun GameCanvas(
    state: GameState,
    onFrame: (Float) -> Unit,
    onAimUpdate: (Vec2) -> Unit,
    onAimCancel: () -> Unit,
    onReleaseShot: () -> Unit,
    parallaxOffset: Vec2 = Vec2.ZERO,
    modifier: Modifier = Modifier
) {
    val copy = LocalGameStrings.current
    val stars = remember { StarfieldGenerator.createStars(count = 104, seed = 1337) }
    var transform by remember { mutableStateOf(WorldTransform.fit(1080f, 1920f)) }

    // Precompute spacetime curvature grid strictly once per level layout (zero per-frame math)
    val spacetimeGrid = remember(state.level.id, state.level.bodies) {
        SpacetimeGrid.build(state.level.bodies)
    }
    val activeTrailStyle = state.activeTrailStyle
    val trailPrimaryColor = remember(activeTrailStyle) { Color(activeTrailStyle.primaryHex) }
    val trailGlowColor = remember(activeTrailStyle) { Color(activeTrailStyle.glowHex) }
    val trailCoreColor = remember(activeTrailStyle) { Color(activeTrailStyle.coreHex) }
    val trailPreviewColor = remember(activeTrailStyle) { Color(activeTrailStyle.previewTintHex) }

    val latestState by rememberUpdatedState(state)
    val latestTransform by rememberUpdatedState(transform)
    val latestOnFrame by rememberUpdatedState(onFrame)
    val latestOnAimUpdate by rememberUpdatedState(onAimUpdate)
    val latestOnAimCancel by rememberUpdatedState(onAimCancel)
    val latestOnRelease by rememberUpdatedState(onReleaseShot)

    // Reusable drawing objects cached across frames for zero-allocation 120 FPS rendering
    val popupPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 36f
        }
    }
    val debugTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 26f
            color = android.graphics.Color.argb(230, 186, 230, 253)
        }
    }
    val telemetryBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = android.graphics.Color.argb(228, 7, 14, 28)
        }
    }
    val telemetryBorderPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            color = android.graphics.Color.argb(215, 34, 211, 238)
        }
    }
    val telemetryPrimaryPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            color = android.graphics.Color.argb(245, 241, 245, 249)
        }
    }
    val telemetryDeltaPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            color = android.graphics.Color.argb(235, 251, 191, 36)
        }
    }
    val telemetryRect = remember { RectF() }
    val cueBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = android.graphics.Color.argb(215, 6, 14, 28)
        }
    }
    val cueBorderPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
    }
    val cueTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val cueRect = remember { RectF() }

    val gridPath = remember { Path() }
    val ghostPath = remember { Path() }
    val arrowHeadPath = remember { Path() }
    val debugDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 10f)) }
    val targetDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(14f, 14f)) }
    val grazeDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 14f)) }
    val accretionDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(38f, 24f)) }
    val ghostDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(14f, 12f)) }
    val portalDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(22f, 14f)) }
    val portalTetherDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 16f)) }
    val orbitDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 16f)) }
    val bodyPositionsBuffer = remember(state.level.id, state.level.bodies.size) {
        Array(state.level.bodies.size) { Vec2.ZERO }
    }

    // Real-time game loop synchronized directly to display vsync (60–120 Hz)
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, WorldConfig.MAX_FRAME_DT)
                    latestOnFrame(dt)
                }
                lastNanos = nanos
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("game_canvas")
            .onSizeChanged { intSize ->
                transform = WorldTransform.fit(intSize.width.toFloat(), intSize.height.toFloat())
            }
            .pointerInput(Unit) {
                var validDrag = false
                var dragOriginDelta = Vec2.ZERO
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val cur = latestState
                        val tr = latestTransform
                        if (cur.phase == PlayPhase.AIMING) {
                            val worldStart = tr.screenToWorld(startOffset)
                            val distToLauncher = worldStart.distanceTo(cur.level.launchPosition)
                            val inLowerHalf = worldStart.y >= WorldConfig.HEIGHT * 0.42f
                            validDrag = distToLauncher <= 340f || inLowerHalf
                            if (validDrag) {
                                dragOriginDelta = if (distToLauncher <= 70f) {
                                    Vec2.ZERO
                                } else {
                                    worldStart - cur.level.launchPosition
                                }
                                latestOnAimUpdate(worldStart - dragOriginDelta)
                            }
                        } else {
                            validDrag = false
                        }
                    },
                    onDrag = { change, _ ->
                        if (validDrag && latestState.phase == PlayPhase.AIMING) {
                            change.consume()
                            val worldPos = latestTransform.screenToWorld(change.position)
                            latestOnAimUpdate(worldPos - dragOriginDelta)
                        }
                    },
                    onDragEnd = {
                        if (validDrag) latestOnRelease()
                        validDrag = false
                    },
                    onDragCancel = {
                        if (validDrag) latestOnAimCancel()
                        validDrag = false
                    }
                )
            }
    ) {
        val current = state
        val shake = current.screenShakeMagnitude
        val shakeX = if (shake > 0.2f) sin(current.worldTimeSeconds * 102f) * shake * transform.scale else 0f
        val shakeY = if (shake > 0.2f) cos(current.worldTimeSeconds * 87f) * shake * transform.scale else 0f
        val shakenTransform = transform.copy(
            offsetX = transform.offsetX + shakeX,
            offsetY = transform.offsetY + shakeY
        )

        // 1. Deep space backdrop + twinkling depth-parallax stars
        drawDeepSpaceBackdrop(
            stars = stars,
            timeSeconds = current.worldTimeSeconds,
            showSubtleGrid = false,
            transform = shakenTransform,
            parallaxX = parallaxOffset.x,
            parallaxY = parallaxOffset.y
        )

        // Pre-resolve time-dependent body positions into reused buffer (zero allocations)
        val activeSimTime = if (current.phase == PlayPhase.REPLAYING) {
            current.replaySimTime
        } else {
            current.worldTimeSeconds
        }
        val resolvedPositions = GravityPhysicsEngine.resolveBodyPositions(
            bodies = current.level.bodies,
            simTime = activeSimTime,
            out = bodyPositionsBuffer
        )

        // 2. Curved Spacetime Gravitational Lensing Grid
        drawSpacetimeLensingGrid(spacetimeGrid, shakenTransform, gridPath, current.progress.debugVectorsEnabled)

        // 3. Ambient gravitational dust curving toward planets
        for (d in current.fx.dust) {
            drawCircle(
                color = Color(d.colorHex).copy(alpha = d.alpha * 0.72f),
                radius = shakenTransform.worldLengthToPx(d.radius),
                center = Offset(
                    d.x * shakenTransform.scale + shakenTransform.offsetX,
                    d.y * shakenTransform.scale + shakenTransform.offsetY
                ),
                blendMode = BlendMode.Screen
            )
        }

        // 4. Ghost Trail (last failed shot for current sector)
        val ghost = current.ghostTrail
        if (ghost != null && (current.phase == PlayPhase.AIMING || current.phase == PlayPhase.FLYING)) {
            val ghostAlpha = if (current.phase == PlayPhase.AIMING) 0.58f else 0.22f
            drawGhostTrail(
                ghost = ghost,
                launchPos = current.level.launchPosition,
                transform = shakenTransform,
                path = ghostPath,
                dashEffect = ghostDashEffect,
                alpha = ghostAlpha
            )
        }

        // 5. Reflective shields & absorbing barriers
        for (wall in current.level.walls) {
            drawBarrierWall(wall, shakenTransform, current.worldTimeSeconds)
        }

        // 5b. Paired wormhole portals (colorblind-safe concentric dual-tone rings + glyph count)
        for (portal in current.level.portals) {
            drawPortalPair(
                portal = portal,
                transform = shakenTransform,
                timeSeconds = current.worldTimeSeconds,
                portalDashEffect = portalDashEffect,
                tetherDashEffect = portalTetherDashEffect
            )
        }

        // 6. Moving target orbital track & target beacon
        drawTargetTrack(current, shakenTransform, targetDashEffect)
        drawTargetBeacon(current.lastTargetPosition, current.level.target.radius, shakenTransform, current.worldTimeSeconds)

        // 6b. Subtle circular orbit guide tracks + phase tick markers for orbiting/binary bodies
        drawOrbitTracks(current.level.bodies, shakenTransform, orbitDashEffect)

        // 7. Celestial bodies (at resolved time-synced positions)
        for (i in current.level.bodies.indices) {
            val body = current.level.bodies[i]
            drawCelestialBody(
                body = body,
                bodyPosition = resolvedPositions[i],
                transform = shakenTransform,
                timeSeconds = current.worldTimeSeconds,
                isGrazing = body.id in current.projectile.activeGrazeBodyIds,
                alreadyGrazed = body.id in current.projectile.grazedBodyIds,
                showDebugRings = current.progress.debugVectorsEnabled,
                grazeDashEffect = grazeDashEffect,
                accretionDashEffect = accretionDashEffect
            )
        }

        // 8. Debug / Vectores overlay
        if (current.progress.debugVectorsEnabled) {
            drawDebugVectors(
                state = current,
                copy = copy,
                bodyPositions = resolvedPositions,
                activeSimTime = activeSimTime,
                transform = shakenTransform,
                textPaint = debugTextPaint,
                dashEffect = debugDashEffect,
                arrowHeadPath = arrowHeadPath
            )
        }

        // 9. Launch pad & pulsing slingshot trajectory preview
        drawLauncherPad(current, shakenTransform)
        if (current.phase == PlayPhase.AIMING && current.aimDragVector != null) {
            drawAimAssist(current, shakenTransform, trailPreviewColor)
        }

        // 10. Concentric shockwave rings
        for (wave in current.fx.shockwaves) {
            drawCircle(
                color = Color(wave.colorHex).copy(alpha = wave.alpha * 0.78f),
                radius = shakenTransform.worldLengthToPx(wave.radius),
                center = Offset(
                    wave.x * shakenTransform.scale + shakenTransform.offsetX,
                    wave.y * shakenTransform.scale + shakenTransform.offsetY
                ),
                style = Stroke(width = (wave.strokeWidth * (0.45f + 0.55f * wave.alpha)) * shakenTransform.scale),
                blendMode = BlendMode.Screen
            )
        }

        // 11. BlendMode.Screen radial impact flashes
        for (fl in current.fx.flashes) {
            val center = Offset(
                fl.x * shakenTransform.scale + shakenTransform.offsetX,
                fl.y * shakenTransform.scale + shakenTransform.offsetY
            )
            val radPx = shakenTransform.worldLengthToPx(fl.radius).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        StarWhite.copy(alpha = fl.alpha * 0.90f),
                        Color(fl.colorHex).copy(alpha = fl.alpha * 0.58f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radPx
                ),
                radius = radPx,
                center = center,
                blendMode = BlendMode.Screen
            )
        }

        // 12. Tapered luminous projectile comet trail (skipping across wormhole jump breaks)
        val activeTrail = if (current.phase == PlayPhase.REPLAYING) current.replayTrail else current.trail
        if (activeTrail.size >= 2) {
            val count = activeTrail.size
            for (i in 1 until count) {
                val prevPt = activeTrail[i - 1]
                val currPt = activeTrail[i]
                if (currPt.isJumpBreak) continue
                val t = i.toFloat() / count
                val p0 = shakenTransform.worldToScreen(prevPt.position)
                val p1 = shakenTransform.worldToScreen(currPt.position)
                drawLine(
                    color = trailGlowColor.copy(alpha = t * 0.36f),
                    start = p0,
                    end = p1,
                    strokeWidth = (3.5f + t * 18f) * shakenTransform.scale,
                    cap = StrokeCap.Round,
                    blendMode = BlendMode.Screen
                )
                drawLine(
                    color = if (t > 0.78f) trailCoreColor.copy(alpha = t * 0.94f) else trailPrimaryColor.copy(alpha = t * 0.90f),
                    start = p0,
                    end = p1,
                    strokeWidth = (1.6f + t * 8.5f) * shakenTransform.scale,
                    cap = StrokeCap.Round
                )
            }
        }

        // 13. Projectile comet core (live flight or slow-mo replay)
        val coreWorldPos = if (current.phase == PlayPhase.REPLAYING) {
            current.replayPosition
        } else if (current.phase == PlayPhase.AIMING || current.phase == PlayPhase.FLYING || current.phase == PlayPhase.CELESTIAL_HIT) {
            current.projectile.position
        } else {
            null
        }
        if (coreWorldPos != null) {
            val projCenter = shakenTransform.worldToScreen(coreWorldPos)
            val projRadius = shakenTransform.worldLengthToPx(current.projectile.radius)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(trailGlowColor.copy(alpha = 0.80f), Color.Transparent),
                    center = projCenter,
                    radius = projRadius * 3.4f
                ),
                center = projCenter,
                radius = projRadius * 3.4f,
                blendMode = BlendMode.Screen
            )
            drawCircle(color = trailPrimaryColor, radius = projRadius * 1.15f, center = projCenter)
            drawCircle(color = trailCoreColor, radius = projRadius * 0.68f, center = projCenter)
        }

        // 14. Procedural particle system
        for (p in current.fx.particles) {
            val px = p.x * shakenTransform.scale + shakenTransform.offsetX
            val py = p.y * shakenTransform.scale + shakenTransform.offsetY
            val c = Color(p.colorHex).copy(alpha = p.alpha)
            if (p.isSpark) {
                val tailScale = 0.022f * shakenTransform.scale
                drawLine(
                    color = c,
                    start = Offset(px - p.vx * tailScale, py - p.vy * tailScale),
                    end = Offset(px, py),
                    strokeWidth = shakenTransform.worldLengthToPx(p.radius * 0.85f).coerceAtLeast(1.5f),
                    cap = StrokeCap.Round,
                    blendMode = BlendMode.Screen
                )
            } else {
                drawCircle(
                    color = c,
                    radius = shakenTransform.worldLengthToPx(p.radius * (0.4f + 0.6f * p.alpha)),
                    center = Offset(px, py),
                    blendMode = BlendMode.Screen
                )
            }
        }

        // 15. Floating bonus callouts
        for (popup in current.fx.callouts) {
            val sx = popup.x * shakenTransform.scale + shakenTransform.offsetX
            val sy = popup.y * shakenTransform.scale + shakenTransform.offsetY
            val c = Color(popup.colorHex)
            popupPaint.color = android.graphics.Color.argb(
                (popup.alpha * 255).roundToInt().coerceIn(0, 255),
                (c.red * 255).roundToInt(),
                (c.green * 255).roundToInt(),
                (c.blue * 255).roundToInt()
            )
            popupPaint.textSize = (32f * shakenTransform.scale).coerceIn(22f, 44f)
            drawContext.canvas.nativeCanvas.drawText(popup.text, sx, sy, popupPaint)
        }

        // 16. Sniper telemetry pill near finger while aiming (clamped inside screen bounds)
        val telemetry = current.aimTelemetry
        if (current.phase == PlayPhase.AIMING && telemetry != null) {
            drawSniperTelemetryPill(
                telemetry = telemetry,
                copy = copy,
                transform = shakenTransform,
                canvasWidth = size.width,
                canvasHeight = size.height,
                bgPaint = telemetryBgPaint,
                borderPaint = telemetryBorderPaint,
                primaryPaint = telemetryPrimaryPaint,
                deltaPaint = telemetryDeltaPaint,
                rect = telemetryRect
            )
        }

        // 17. One-time diegetic onboarding cues (dismissed on first aim interaction)
        if (current.phase == PlayPhase.AIMING && current.activeOnboardingCueFlag != OnboardingFlags.FLAG_NONE) {
            drawOnboardingCue(
                cueFlag = current.activeOnboardingCueFlag,
                state = current,
                copy = copy,
                bodyPositions = resolvedPositions,
                transform = shakenTransform,
                canvasWidth = size.width,
                canvasHeight = size.height,
                bgPaint = cueBgPaint,
                borderPaint = cueBorderPaint,
                textPaint = cueTextPaint,
                rect = cueRect
            )
        }
    }
}

private fun DrawScope.drawGhostTrail(
    ghost: GhostTrail,
    launchPos: Vec2,
    transform: WorldTransform,
    path: Path,
    dashEffect: PathEffect,
    alpha: Float
) {
    if (ghost.points.size < 2) return
    buildBreakAwarePath(ghost.points, transform, path)
    drawPath(
        path = path,
        color = Color(0xFFCBD5E1).copy(alpha = alpha),
        style = Stroke(width = 3.2f * transform.scale, cap = StrokeCap.Round, pathEffect = dashEffect)
    )

    // Tiny launch direction ghost marker
    val markerStart = transform.worldToScreen(launchPos)
    val dir = ghost.launchDir.normalized()
    val markerEnd = transform.worldToScreen(launchPos + dir * 72f)
    drawLine(
        color = Color(0xFFCBD5E1).copy(alpha = (alpha * 1.25f).coerceAtMost(0.82f)),
        start = markerStart,
        end = markerEnd,
        strokeWidth = 3.4f * transform.scale,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = OrbitalCyan.copy(alpha = alpha),
        radius = 5.8f * transform.scale,
        center = markerEnd
    )
}

private fun buildBreakAwarePath(
    points: List<TrailPoint>,
    transform: WorldTransform,
    path: Path
) {
    path.reset()
    for (i in points.indices) {
        val sample = points[i]
        val screenPt = transform.worldToScreen(sample.position)
        if (i == 0 || sample.isJumpBreak) {
            path.moveTo(screenPt.x, screenPt.y)
        } else {
            path.lineTo(screenPt.x, screenPt.y)
        }
    }
}

private fun DrawScope.drawPortalPair(
    portal: PortalPair,
    transform: WorldTransform,
    timeSeconds: Float,
    portalDashEffect: PathEffect,
    tetherDashEffect: PathEffect
) {
    val primary = Color(portal.colorHex)
    val secondary = Color(portal.secondaryHex)
    val posA = transform.worldToScreen(portal.centerA)
    val posB = transform.worldToScreen(portal.centerB)
    val rPx = transform.worldLengthToPx(portal.radius)

    // Faint dashed tether linking A <-> B
    drawLine(
        color = primary.copy(alpha = 0.22f),
        start = posA,
        end = posB,
        strokeWidth = 2.2f * transform.scale,
        cap = StrokeCap.Round,
        pathEffect = tetherDashEffect
    )

    for (idx in 0..1) {
        val center = if (idx == 0) posA else posB
        val spinDir = if (idx == 0) 1f else -1f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = 0.44f), secondary.copy(alpha = 0.16f), Color.Transparent),
                center = center,
                radius = rPx * 1.85f
            ),
            radius = rPx * 1.85f,
            center = center,
            blendMode = BlendMode.Screen
        )

        // Outer spinning ring
        drawContext.canvas.save()
        drawContext.canvas.translate(center.x, center.y)
        drawContext.canvas.rotate(timeSeconds * 48f * spinDir)
        drawCircle(
            color = primary.copy(alpha = 0.92f),
            radius = rPx,
            center = Offset.Zero,
            style = Stroke(width = 3.4f * transform.scale, pathEffect = portalDashEffect)
        )
        drawContext.canvas.restore()

        // Inner counter-spinning dual-tone ring
        drawContext.canvas.save()
        drawContext.canvas.translate(center.x, center.y)
        drawContext.canvas.rotate(-timeSeconds * 64f * spinDir)
        drawCircle(
            color = secondary.copy(alpha = 0.85f),
            radius = rPx * 0.72f,
            center = Offset.Zero,
            style = Stroke(width = 2.4f * transform.scale, pathEffect = portalDashEffect)
        )
        drawContext.canvas.restore()

        // Core void + colorblind-safe glyph dot count identifying the pair
        drawCircle(color = Color(0xFF040914), radius = rPx * 0.52f, center = center)
        val dotCount = portal.glyphCount.coerceIn(1, 3)
        val spacing = rPx * 0.24f
        val startX = center.x - ((dotCount - 1) * spacing * 0.5f)
        for (d in 0 until dotCount) {
            drawCircle(
                color = StarWhite.copy(alpha = 0.92f),
                radius = (3.6f * transform.scale).coerceAtLeast(2.2f),
                center = Offset(startX + d * spacing, center.y)
            )
        }
    }
}

private fun DrawScope.drawSniperTelemetryPill(
    telemetry: AimTelemetry,
    copy: GameCopy,
    transform: WorldTransform,
    canvasWidth: Float,
    canvasHeight: Float,
    bgPaint: Paint,
    borderPaint: Paint,
    primaryPaint: Paint,
    deltaPaint: Paint,
    rect: RectF
) {
    val anchorScreen = transform.worldToScreen(telemetry.dragWorldPos)
    val densityScale = (transform.scale * 1.15f).coerceIn(0.85f, 1.35f)
    primaryPaint.textSize = 26f * densityScale
    deltaPaint.textSize = 21f * densityScale

    val line1 = if (telemetry.isBelowThreshold) {
        copy.cancelShotHint
    } else {
        "${"%.1f".format(telemetry.angleDeg)}°   ${telemetry.powerPct}%"
    }
    val hasDelta = !telemetry.isBelowThreshold && telemetry.deltaAngleDeg != null && telemetry.deltaPowerPct != null
    val line2 = if (hasDelta) {
        val da = telemetry.deltaAngleDeg
        val dp = telemetry.deltaPowerPct
        val signA = if (da >= 0f) "+" else ""
        val signP = if (dp >= 0) "+" else ""
        "Δ $signA${"%.1f".format(da)}°   Δ $signP$dp%"
    } else ""

    val textW = maxOf(
        primaryPaint.measureText(line1),
        if (hasDelta) deltaPaint.measureText(line2) else 0f
    )
    val padH = 24f * densityScale
    val pillW = (textW + padH * 2f).coerceAtLeast(160f * densityScale)
    val pillH = if (hasDelta) 74f * densityScale else 46f * densityScale

    // Offset away from thumb above finger; flip below if too close to top HUD
    val margin = 16f * densityScale
    val verticalOffset = 104f * densityScale
    var cx = anchorScreen.x
    var cy = anchorScreen.y - verticalOffset
    if (cy - pillH * 0.5f < 180f * densityScale) {
        cy = anchorScreen.y + verticalOffset
    }

    // Clamp cleanly inside screen bounds
    cx = cx.coerceIn(pillW * 0.5f + margin, (canvasWidth - pillW * 0.5f - margin).coerceAtLeast(pillW * 0.5f + margin))
    cy = cy.coerceIn(pillH * 0.5f + margin, (canvasHeight - pillH * 0.5f - margin).coerceAtLeast(pillH * 0.5f + margin))

    rect.set(cx - pillW * 0.5f, cy - pillH * 0.5f, cx + pillW * 0.5f, cy + pillH * 0.5f)
    val corner = pillH * 0.42f

    borderPaint.color = if (telemetry.isBelowThreshold) {
        android.graphics.Color.argb(220, 251, 113, 133)
    } else {
        android.graphics.Color.argb(220, 34, 211, 238)
    }
    primaryPaint.color = if (telemetry.isBelowThreshold) {
        android.graphics.Color.argb(245, 253, 164, 175)
    } else {
        android.graphics.Color.argb(248, 241, 245, 249)
    }

    val canvas = drawContext.canvas.nativeCanvas
    canvas.drawRoundRect(rect, corner, corner, bgPaint)
    canvas.drawRoundRect(rect, corner, corner, borderPaint)

    if (hasDelta) {
        canvas.drawText(line1, cx, cy - 6f * densityScale, primaryPaint)
        canvas.drawText(line2, cx, cy + 22f * densityScale, deltaPaint)
    } else {
        canvas.drawText(line1, cx, cy + 9f * densityScale, primaryPaint)
    }
}

private fun DrawScope.drawSpacetimeLensingGrid(
    grid: SpacetimeGrid,
    transform: WorldTransform,
    path: Path,
    emphasize: Boolean
) {
    path.reset()
    for (r in 0 until grid.rows) {
        for (c in 0 until grid.cols) {
            val p = transform.worldToScreen(grid.at(c, r))
            if (c == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
    }
    for (c in 0 until grid.cols) {
        for (r in 0 until grid.rows) {
            val p = transform.worldToScreen(grid.at(c, r))
            if (r == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
    }
    drawPath(
        path = path,
        color = if (emphasize) OrbitalCyan.copy(alpha = 0.22f) else OrbitalCyan.copy(alpha = 0.085f),
        style = Stroke(width = if (emphasize) 1.4f else 1.0f)
    )
    drawRect(
        color = OrbitalCyan.copy(alpha = 0.24f),
        topLeft = Offset(transform.offsetX, transform.offsetY),
        size = Size(transform.viewportWidth, transform.viewportHeight),
        style = Stroke(width = 1.4f)
    )
}

private fun DrawScope.drawBarrierWall(
    wall: BarrierWall,
    transform: WorldTransform,
    timeSeconds: Float
) {
    val start = transform.worldToScreen(wall.start)
    val end = transform.worldToScreen(wall.end)
    val coreWidth = transform.worldLengthToPx(wall.thickness)
    val color = if (wall.reflective) OrbitalCyan else SingularityCoral

    drawLine(
        color = color.copy(alpha = 0.28f + 0.08f * sin(timeSeconds * 4f)),
        start = start,
        end = end,
        strokeWidth = coreWidth * 2.6f,
        cap = StrokeCap.Round,
        blendMode = BlendMode.Screen
    )
    drawLine(color = color, start = start, end = end, strokeWidth = coreWidth * 0.9f, cap = StrokeCap.Round)
    drawLine(
        color = StarWhite.copy(alpha = 0.85f),
        start = start,
        end = end,
        strokeWidth = coreWidth * 0.28f,
        cap = StrokeCap.Round
    )
    drawCircle(color = StarWhite, radius = coreWidth * 0.52f, center = start)
    drawCircle(color = StarWhite, radius = coreWidth * 0.52f, center = end)
}

private fun DrawScope.drawTargetTrack(
    state: GameState,
    transform: WorldTransform,
    dashEffect: PathEffect
) {
    val target = state.level.target
    if (target.moveAmplitude <= 0f || target.moveFrequencyHz <= 0f) return
    val axis = target.moveAxis.normalized()
    val p1 = transform.worldToScreen(target.basePosition - axis * target.moveAmplitude)
    val p2 = transform.worldToScreen(target.basePosition + axis * target.moveAmplitude)
    drawLine(
        color = TargetEmerald.copy(alpha = 0.26f),
        start = p1,
        end = p2,
        strokeWidth = 3f * transform.scale,
        cap = StrokeCap.Round,
        pathEffect = dashEffect
    )
}

private fun DrawScope.drawTargetBeacon(
    position: Vec2,
    radiusWorld: Float,
    transform: WorldTransform,
    timeSeconds: Float
) {
    val center = transform.worldToScreen(position)
    val radius = transform.worldLengthToPx(radiusWorld)
    val pulse = 1f + 0.12f * sin(timeSeconds * 4.5f)

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(TargetEmerald.copy(alpha = 0.44f), Color.Transparent),
            center = center,
            radius = radius * 2.6f * pulse
        ),
        center = center,
        radius = radius * 2.6f * pulse,
        blendMode = BlendMode.Screen
    )
    drawCircle(
        color = TargetEmerald,
        radius = radius,
        center = center,
        style = Stroke(width = 3.2f * transform.scale)
    )
    drawCircle(color = TargetEmerald.copy(alpha = 0.35f), radius = radius * 0.52f, center = center)
    drawCircle(color = StarWhite, radius = radius * 0.22f, center = center)

    val baseAngle = timeSeconds * 0.9f
    for (i in 0 until 4) {
        val a = baseAngle + i * (PI / 2.0).toFloat()
        val inner = center + Offset(cos(a) * radius * 0.72f, sin(a) * radius * 0.72f)
        val outer = center + Offset(cos(a) * radius * 1.35f, sin(a) * radius * 1.35f)
        drawLine(
            color = SolarAmber,
            start = inner,
            end = outer,
            strokeWidth = 3f * transform.scale,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawOrbitTracks(
    bodies: List<CelestialBody>,
    transform: WorldTransform,
    orbitDashEffect: PathEffect
) {
    for (body in bodies) {
        val orbit = body.orbit ?: continue
        val pivotPx = transform.worldToScreen(orbit.pivot)
        val radiusPx = transform.worldLengthToPx(orbit.radius)
        val accent = Color(body.accentHex)

        drawCircle(
            color = accent.copy(alpha = 0.24f),
            radius = radiusPx,
            center = pivotPx,
            style = Stroke(width = 1.8f * transform.scale, pathEffect = orbitDashEffect)
        )

        // Barycenter pivot crosshair
        val cross = (7f * transform.scale).coerceAtLeast(3f)
        drawLine(
            color = StarWhite.copy(alpha = 0.28f),
            start = Offset(pivotPx.x - cross, pivotPx.y),
            end = Offset(pivotPx.x + cross, pivotPx.y),
            strokeWidth = 1.4f * transform.scale
        )
        drawLine(
            color = StarWhite.copy(alpha = 0.28f),
            start = Offset(pivotPx.x, pivotPx.y - cross),
            end = Offset(pivotPx.x, pivotPx.y + cross),
            strokeWidth = 1.4f * transform.scale
        )

        // Tiny phase tick markers at 4 quadrant points
        for (k in 0 until 4) {
            val a = orbit.phaseRad + k * (PI / 2.0).toFloat()
            val inner = pivotPx + Offset(cos(a) * (radiusPx - 5f * transform.scale), sin(a) * (radiusPx - 5f * transform.scale))
            val outer = pivotPx + Offset(cos(a) * (radiusPx + 5f * transform.scale), sin(a) * (radiusPx + 5f * transform.scale))
            drawLine(
                color = accent.copy(alpha = 0.34f),
                start = inner,
                end = outer,
                strokeWidth = 1.5f * transform.scale
            )
        }
    }
}

private fun DrawScope.drawCelestialBody(
    body: CelestialBody,
    bodyPosition: Vec2,
    transform: WorldTransform,
    timeSeconds: Float,
    isGrazing: Boolean,
    alreadyGrazed: Boolean,
    showDebugRings: Boolean,
    grazeDashEffect: PathEffect,
    accretionDashEffect: PathEffect
) {
    val center = transform.worldToScreen(bodyPosition)
    val radius = transform.worldLengthToPx(body.radius)
    val grazeRadius = transform.worldLengthToPx(body.slingshotBonusRadius)
    val accent = Color(body.accentHex)

    val grazeColor = when {
        isGrazing -> SolarAmber
        alreadyGrazed -> SolarAmber.copy(alpha = 0.52f)
        else -> accent.copy(alpha = 0.22f)
    }
    drawContext.canvas.save()
    drawContext.canvas.translate(center.x, center.y)
    drawContext.canvas.rotate(timeSeconds * 10f)
    drawCircle(
        color = grazeColor,
        radius = grazeRadius,
        center = Offset.Zero,
        style = Stroke(
            width = (if (isGrazing) 4.2f else 2f) * transform.scale,
            pathEffect = grazeDashEffect
        )
    )
    drawContext.canvas.restore()

    if (showDebugRings) {
        drawCircle(
            color = accent.copy(alpha = 0.18f),
            radius = transform.worldLengthToPx(body.influenceRadius),
            center = center,
            style = Stroke(width = 1.6f * transform.scale)
        )
    }

    when (body.type) {
        BodyType.BLACK_HOLE -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SingularityCoral.copy(alpha = 0.58f), SolarAmber.copy(alpha = 0.20f), Color.Transparent),
                    center = center,
                    radius = radius * 2.65f
                ),
                center = center,
                radius = radius * 2.65f,
                blendMode = BlendMode.Screen
            )
            for (ring in 0..1) {
                val rr = radius * (1.25f + ring * 0.28f)
                drawContext.canvas.save()
                drawContext.canvas.translate(center.x, center.y)
                drawContext.canvas.rotate(timeSeconds * (if (ring == 0) 36f else -24f))
                drawCircle(
                    color = if (ring == 0) SingularityCoral.copy(alpha = 0.88f) else SolarAmber.copy(alpha = 0.58f),
                    radius = rr,
                    center = Offset.Zero,
                    style = Stroke(
                        width = (if (ring == 0) 4.2f else 2.2f) * transform.scale,
                        pathEffect = accretionDashEffect
                    )
                )
                drawContext.canvas.restore()
            }
            drawCircle(color = Color(0xFF02040A), radius = radius * 0.96f, center = center)
            drawCircle(
                color = SingularityCoral.copy(alpha = 0.92f),
                radius = radius,
                center = center,
                style = Stroke(width = 2.6f * transform.scale)
            )
        }

        BodyType.REPULSOR -> {
            // Distinct crimson/magenta outward-pulsing antimatter field rings
            for (ring in 0..1) {
                val waveProgress = (timeSeconds * 0.76f + ring * 0.5f) % 1f
                val ringColor = if (ring == 0) RepulsorCrimson else RepulsorMagenta
                drawCircle(
                    color = ringColor.copy(alpha = (1f - waveProgress) * 0.52f),
                    radius = radius * (1f + waveProgress * 1.55f),
                    center = center,
                    style = Stroke(width = 2.6f * transform.scale)
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(RepulsorMagenta.copy(alpha = 0.56f), RepulsorCrimson.copy(alpha = 0.22f), Color.Transparent),
                    center = center,
                    radius = radius * 2.05f
                ),
                center = center,
                radius = radius * 2.05f,
                blendMode = BlendMode.Screen
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(RepulsorMagenta.copy(alpha = 0.78f), Color(0xFF7F1D1D), Color(0xFF1F0A14)),
                    center = center,
                    radius = radius
                ),
                center = center,
                radius = radius
            )
            drawCircle(
                color = RepulsorCrimson,
                radius = radius,
                center = center,
                style = Stroke(width = 3.2f * transform.scale)
            )
            // Bright antimatter core + minus polarity glyph
            drawCircle(
                color = StarWhite.copy(alpha = 0.25f),
                radius = radius * 0.52f,
                center = center
            )
            drawLine(
                color = StarWhite,
                start = center + Offset(-radius * 0.40f, 0f),
                end = center + Offset(radius * 0.40f, 0f),
                strokeWidth = 5.2f * transform.scale,
                cap = StrokeCap.Round
            )
        }

        BodyType.PLANET -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.40f), Color.Transparent),
                    center = center,
                    radius = radius * 1.9f
                ),
                center = center,
                radius = radius * 1.9f,
                blendMode = BlendMode.Screen
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.46f),
                        Color(0xFF142038),
                        Color(0xFF070C18)
                    ),
                    center = center + Offset(-radius * 0.32f, -radius * 0.32f),
                    radius = radius * 1.45f
                ),
                center = center,
                radius = radius
            )
            drawCircle(
                color = accent.copy(alpha = 0.88f),
                radius = radius,
                center = center,
                style = Stroke(width = 2.6f * transform.scale)
            )
            drawArc(
                color = accent.copy(alpha = 0.34f),
                startAngle = 15f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.72f, center.y - radius * 0.25f),
                size = Size(radius * 1.44f, radius * 0.50f),
                style = Stroke(width = 2f * transform.scale)
            )
        }
    }
}

private fun DrawScope.drawLauncherPad(state: GameState, transform: WorldTransform) {
    val anchor = transform.worldToScreen(state.level.launchPosition)
    val baseRadius = transform.worldLengthToPx(28f)
    val pulse = 1f + 0.09f * sin(state.worldTimeSeconds * 3.8f)

    drawCircle(
        color = OrbitalCyan.copy(alpha = 0.26f),
        radius = baseRadius * 1.9f * pulse,
        center = anchor,
        style = Stroke(width = 1.8f * transform.scale)
    )
    drawCircle(color = OrbitalCyan.copy(alpha = 0.14f), radius = baseRadius, center = anchor)
    drawCircle(
        color = OrbitalCyan.copy(alpha = 0.82f),
        radius = baseRadius,
        center = anchor,
        style = Stroke(width = 2.4f * transform.scale)
    )
}

private fun DrawScope.drawAimAssist(
    state: GameState,
    transform: WorldTransform,
    previewTint: Color
) {
    val drag = state.aimDragVector ?: return
    val anchor = transform.worldToScreen(state.level.launchPosition)
    val pullPoint = transform.worldToScreen(state.level.launchPosition + drag)
    val powerFraction = (drag.length() / WorldConfig.MAX_DRAG_DISTANCE).coerceIn(0f, 1f)
    val gaugeColor = lerpColor(previewTint, SolarAmber, powerFraction * 0.75f)

    drawLine(
        color = gaugeColor.copy(alpha = 0.88f),
        start = anchor,
        end = pullPoint,
        strokeWidth = 4f * transform.scale,
        cap = StrokeCap.Round
    )
    drawCircle(color = gaugeColor, radius = transform.worldLengthToPx(14f), center = pullPoint)
    drawCircle(color = StarWhite, radius = transform.worldLengthToPx(6f), center = pullPoint)

    val preview = state.previewPoints
    val count = preview.size
    for (i in 1 until count) {
        val sample = preview[i]
        val fade = 1f - (i.toFloat() / count)
        val wave = 0.72f + 0.28f * sin(state.worldTimeSeconds * 7f - i * 0.48f)
        val alpha = (fade * wave * 0.96f).coerceIn(0.06f, 0.98f)
        val pt = transform.worldToScreen(sample.position)
        val dotRadius = transform.worldLengthToPx(3.6f + fade * 5.0f)

        if (sample.isJumpBreak) {
            // Distinct warp-exit ring marker without drawing a connecting line across the jump
            drawCircle(
                color = PortalTeal.copy(alpha = 0.92f),
                radius = dotRadius * 2.2f,
                center = pt,
                style = Stroke(width = 2.4f * transform.scale)
            )
        } else {
            drawCircle(
                color = gaugeColor.copy(alpha = alpha * 0.35f),
                radius = dotRadius * 2.1f,
                center = pt,
                blendMode = BlendMode.Screen
            )
            drawCircle(
                color = if (i % 5 == 0) StarWhite.copy(alpha = alpha) else gaugeColor.copy(alpha = alpha),
                radius = dotRadius,
                center = pt
            )
        }
    }
}

private fun DrawScope.drawDebugVectors(
    state: GameState,
    copy: GameCopy,
    bodyPositions: Array<Vec2>,
    activeSimTime: Float,
    transform: WorldTransform,
    textPaint: Paint,
    dashEffect: PathEffect,
    arrowHeadPath: Path
) {
    val probeWorld = when (state.phase) {
        PlayPhase.AIMING -> state.level.launchPosition
        PlayPhase.REPLAYING -> state.replayPosition ?: state.projectile.position
        else -> state.projectile.position
    }
    val probeScreen = transform.worldToScreen(probeWorld)

    val (liveAccel, liveSamples) = GravityPhysicsEngine.computeGravityAt(
        position = probeWorld,
        bodies = state.level.bodies,
        bodyPositions = bodyPositions
    )
    val samples = if (state.lastForceSamples.isNotEmpty() && state.phase == PlayPhase.FLYING) {
        state.lastForceSamples
    } else {
        liveSamples
    }

    for (sample in samples) {
        val body = state.level.bodies.firstOrNull { it.id == sample.bodyId }
        val isRepulsor = body?.type == BodyType.REPULSOR
        val bodyScreen = transform.worldToScreen(sample.origin)
        drawLine(
            color = if (isRepulsor) RepulsorMagenta.copy(alpha = 0.45f) else Color(0x6694A3B8),
            start = probeScreen,
            end = bodyScreen,
            strokeWidth = 1.6f * transform.scale,
            pathEffect = dashEffect
        )
        val forceEnd = probeScreen + Offset(
            x = sample.acceleration.x * 0.22f * transform.scale,
            y = sample.acceleration.y * 0.22f * transform.scale
        )
        val arrowColor = if (isRepulsor) RepulsorMagenta.copy(alpha = 0.92f) else SingularityCoral.copy(alpha = 0.85f)
        drawVectorArrow(probeScreen, forceEnd, arrowColor, 3.2f * transform.scale, arrowHeadPath)
    }

    // Debug legend tags near repulsor, orbiting bodies, and paired wormhole portals
    textPaint.textSize = (22f * transform.scale).coerceIn(16f, 28f)
    for (i in state.level.bodies.indices) {
        val body = state.level.bodies[i]
        val bPos = transform.worldToScreen(bodyPositions[i])
        val rPx = transform.worldLengthToPx(body.radius)
        if (body.type == BodyType.REPULSOR) {
            drawContext.canvas.nativeCanvas.drawText(
                copy.debugRepulsorTag,
                bPos.x - rPx * 0.5f,
                bPos.y - rPx - 10f * transform.scale,
                textPaint
            )
            for (k in 0 until 4) {
                val a = k * (PI / 2.0).toFloat() + PI.toFloat() / 4f
                val start = bPos + Offset(cos(a) * rPx * 1.05f, sin(a) * rPx * 1.05f)
                val end = bPos + Offset(cos(a) * rPx * 1.55f, sin(a) * rPx * 1.55f)
                drawVectorArrow(start, end, RepulsorCrimson.copy(alpha = 0.85f), 2.4f * transform.scale, arrowHeadPath)
            }
        } else if (body.orbit != null) {
            drawContext.canvas.nativeCanvas.drawText(
                copy.debugOrbitTag,
                bPos.x - rPx * 0.45f,
                bPos.y - rPx - 10f * transform.scale,
                textPaint
            )
        }
    }
    for (portal in state.level.portals) {
        val pA = transform.worldToScreen(portal.centerA)
        val pB = transform.worldToScreen(portal.centerB)
        val rPx = transform.worldLengthToPx(portal.radius)
        drawContext.canvas.nativeCanvas.drawText(
            "${copy.debugPortalTag}-${portal.glyphCount}A",
            pA.x - rPx * 0.65f,
            pA.y - rPx - 10f * transform.scale,
            textPaint
        )
        drawContext.canvas.nativeCanvas.drawText(
            "${copy.debugPortalTag}-${portal.glyphCount}B",
            pB.x - rPx * 0.65f,
            pB.y - rPx - 10f * transform.scale,
            textPaint
        )
    }

    val accel = if (state.phase == PlayPhase.REPLAYING) liveAccel else state.lastAcceleration
    if (accel.length() > 8f) {
        val accelEnd = probeScreen + Offset(
            x = accel.x * 0.26f * transform.scale,
            y = accel.y * 0.26f * transform.scale
        )
        drawVectorArrow(probeScreen, accelEnd, SolarAmber, 4.5f * transform.scale, arrowHeadPath)
    }

    val vel = when {
        state.phase == PlayPhase.AIMING && state.aimDragVector != null ->
            GravityPhysicsEngine.computeLaunchVelocity(state.aimDragVector) ?: Vec2.ZERO
        state.phase == PlayPhase.REPLAYING -> state.replayVelocity
        else -> state.projectile.velocity
    }
    if (vel.length() > 10f) {
        val velEnd = probeScreen + Offset(
            x = vel.x * 0.28f * transform.scale,
            y = vel.y * 0.28f * transform.scale
        )
        drawVectorArrow(probeScreen, velEnd, TargetEmerald, 4.5f * transform.scale, arrowHeadPath)
    }

    val readoutX = transform.offsetX + 18f * transform.scale
    val readoutY = transform.offsetY + 235f * transform.scale
    textPaint.textSize = (24f * transform.scale).coerceIn(18f, 32f)
    val speed = vel.length().roundToInt()
    val gravityG = accel.length() / 100f
    drawContext.canvas.nativeCanvas.drawText(
        "V=${speed} u/s  |  G=${"%.1f".format(gravityG)}",
        readoutX,
        readoutY,
        textPaint
    )
    drawContext.canvas.nativeCanvas.drawText(
        "${copy.debugBounces}=${state.projectile.bounces}  ${copy.debugGrazes}=${state.projectile.grazedBodyIds.size}  T=${"%.1f".format(activeSimTime)}s",
        readoutX,
        readoutY + textPaint.textSize * 1.35f,
        textPaint
    )
}

private fun DrawScope.drawVectorArrow(
    start: Offset,
    end: Offset,
    color: Color,
    strokeWidth: Float,
    headPath: Path
) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    if (dx * dx + dy * dy < 16f) return

    drawLine(color = color, start = start, end = end, strokeWidth = strokeWidth, cap = StrokeCap.Round)
    val angle = atan2(dy, dx)
    val headLength = (strokeWidth * 3.8f).coerceAtLeast(10f)
    val leftX = end.x - headLength * cos(angle - 0.52f)
    val leftY = end.y - headLength * sin(angle - 0.52f)
    val rightX = end.x - headLength * cos(angle + 0.52f)
    val rightY = end.y - headLength * sin(angle + 0.52f)
    headPath.reset()
    headPath.moveTo(end.x, end.y)
    headPath.lineTo(leftX, leftY)
    headPath.lineTo(rightX, rightY)
    headPath.close()
    drawPath(path = headPath, color = color)
}

private fun DrawScope.drawOnboardingCue(
    cueFlag: Int,
    state: GameState,
    copy: GameCopy,
    bodyPositions: Array<Vec2>,
    transform: WorldTransform,
    canvasWidth: Float,
    canvasHeight: Float,
    bgPaint: Paint,
    borderPaint: Paint,
    textPaint: Paint,
    rect: RectF
) {
    val t = state.worldTimeSeconds
    val pulse = 0.62f + 0.38f * sin(t * 4.2f)
    val scale = transform.scale
    val label: String
    val anchorWorld: Vec2
    val accentRgb: Triple<Int, Int, Int>

    when (cueFlag) {
        OnboardingFlags.FLAG_DRAG_SEC01 -> {
            label = copy.cueDragRelease
            accentRgb = Triple(34, 211, 238)
            val pullCycle = (t * 0.72f) % 1f
            val pullDist = 20f + pullCycle * 115f
            val launchScreen = transform.worldToScreen(state.level.launchPosition)
            val ghostFinger = transform.worldToScreen(state.level.launchPosition + Vec2(-pullDist * 0.22f, pullDist))
            val alphaLine = (1f - pullCycle) * 0.72f
            drawLine(
                color = OrbitalCyan.copy(alpha = alphaLine),
                start = launchScreen,
                end = ghostFinger,
                strokeWidth = 3.2f * scale,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = OrbitalCyan.copy(alpha = alphaLine * 0.55f),
                radius = 18f * scale,
                center = ghostFinger
            )
            drawCircle(
                color = StarWhite.copy(alpha = (1f - pullCycle) * 0.9f),
                radius = 7f * scale,
                center = ghostFinger
            )
            anchorWorld = state.level.launchPosition + Vec2(0f, -95f)
        }
        OnboardingFlags.FLAG_REPULSOR_SEC09 -> {
            val idx = state.level.bodies.indexOfFirst { it.type == BodyType.REPULSOR }
            val bodyPos = if (idx in bodyPositions.indices) bodyPositions[idx] else Vec2(500f, 900f)
            val rad = if (idx in state.level.bodies.indices) state.level.bodies[idx].radius else 50f
            label = copy.cueRepels
            accentRgb = Triple(244, 63, 94)
            anchorWorld = bodyPos + Vec2(0f, -(rad + 56f))
        }
        OnboardingFlags.FLAG_PORTAL_SEC11 -> {
            val portal = state.level.portals.firstOrNull()
            val pos = portal?.centerA ?: Vec2(500f, 900f)
            val rad = portal?.radius ?: 44f
            label = copy.cueWarp
            accentRgb = Triple(45, 212, 191)
            anchorWorld = pos + Vec2(0f, -(rad + 54f))
        }
        OnboardingFlags.FLAG_TIMING_SEC13 -> {
            val idx = state.level.bodies.indexOfFirst { it.orbit != null }
            val bodyPos = if (idx in bodyPositions.indices) bodyPositions[idx] else state.level.launchPosition
            val rad = if (idx in state.level.bodies.indices) state.level.bodies[idx].radius else 48f
            label = copy.cueTiming
            accentRgb = Triple(251, 191, 36)
            anchorWorld = bodyPos + Vec2(0f, -(rad + 58f))
        }
        else -> return
    }

    val anchorScreen = transform.worldToScreen(anchorWorld)
    val textPx = (23f * scale).coerceIn(17f, 29f)
    textPaint.textSize = textPx
    val textW = textPaint.measureText(label)
    val padH = (22f * scale).coerceAtLeast(14f)
    val pillW = textW + padH * 2f
    val pillH = (textPx * 1.95f)
    val margin = 16f
    val cx = anchorScreen.x.coerceIn(pillW * 0.5f + margin, (canvasWidth - pillW * 0.5f - margin).coerceAtLeast(pillW * 0.5f + margin))
    val cy = anchorScreen.y.coerceIn(pillH * 0.5f + margin + 100f * scale, (canvasHeight - pillH * 0.5f - margin).coerceAtLeast(pillH * 0.5f + margin + 100f * scale))

    rect.set(cx - pillW * 0.5f, cy - pillH * 0.5f, cx + pillW * 0.5f, cy + pillH * 0.5f)
    val alphaByte = (pulse * 240f).roundToInt().coerceIn(135, 245)
    bgPaint.color = android.graphics.Color.argb((pulse * 220f).roundToInt().coerceIn(155, 230), 6, 14, 28)
    borderPaint.color = android.graphics.Color.argb(alphaByte, accentRgb.first, accentRgb.second, accentRgb.third)
    textPaint.color = android.graphics.Color.argb(alphaByte, 248, 250, 252)

    val native = drawContext.canvas.nativeCanvas
    native.drawRoundRect(rect, pillH * 0.45f, pillH * 0.45f, bgPaint)
    native.drawRoundRect(rect, pillH * 0.45f, pillH * 0.45f, borderPaint)
    native.drawText(label, cx, cy + textPx * 0.34f, textPaint)
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t
    )
}
