package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.GameCopy
import com.example.game.GameLanguage
import com.example.game.GameMode
import com.example.game.GameState
import com.example.game.LocalGameStrings
import com.example.game.PlayPhase
import com.example.physics.FlightOutcome
import com.example.physics.Vec2
import com.example.ui.components.SeedCodePill
import com.example.ui.components.VictoryCard
import com.example.ui.components.copySeedToClipboard
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.OrbitalCyan
import com.example.ui.theme.SingularityCoral
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpaceBorder
import com.example.ui.theme.SpaceSurface
import com.example.ui.theme.SpaceSurfaceElevated
import com.example.ui.theme.StarWhite
import com.example.ui.theme.TargetEmerald
import com.example.ui.theme.TelemetryMuted

@Composable
fun PlayingScreen(
    state: GameState,
    onFrame: (Float) -> Unit,
    onAimUpdate: (Vec2) -> Unit,
    onAimCancel: () -> Unit,
    onReleaseShot: () -> Unit,
    onBack: () -> Unit,
    onRestart: () -> Unit,
    onNextLevel: () -> Unit,
    onGoHome: () -> Unit,
    onToggleDebug: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleLanguage: () -> Unit,
    onStarReveal: (Int) -> Unit,
    onOpenSeedDialog: () -> Unit,
    onReplay: () -> Unit,
    onSkipReplay: () -> Unit,
    onShareCard: () -> Unit = {},
    parallaxOffset: Vec2 = Vec2.ZERO
) {
    BackHandler {
        if (state.phase == PlayPhase.REPLAYING) {
            onSkipReplay()
        } else {
            onBack()
        }
    }
    val copy = LocalGameStrings.current
    val context = LocalContext.current

    Box(modifier = Modifier.fillMaxSize().background(DeepSpace)) {
        GameCanvas(
            state = state,
            onFrame = onFrame,
            onAimUpdate = onAimUpdate,
            onAimCancel = onAimCancel,
            onReleaseShot = onReleaseShot,
            parallaxOffset = parallaxOffset
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.phase == PlayPhase.REPLAYING) {
                ReplayHudBar(
                    debugEnabled = state.progress.debugVectorsEnabled,
                    copy = copy,
                    onToggleDebug = onToggleDebug,
                    onSkip = onSkipReplay,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TopGameHudBar(
                        state = state,
                        copy = copy,
                        onBack = onBack,
                        onRestart = onRestart,
                        onToggleDebug = onToggleDebug,
                        onToggleMute = onToggleMute
                    )
                    SectorProgressRail(
                        currentStep = state.sectorBlockIndex,
                        totalSteps = state.sectorBlockSize,
                        zoneLabel = state.zoneInfo.label,
                        isInfinite = state.mode == GameMode.INFINITE,
                        hasGhost = state.ghostTrail != null,
                        ghostLabel = copy.ghostLabel
                    )
                    val seedCode = state.currentSeedCode
                    if (state.mode == GameMode.INFINITE && seedCode != null) {
                        SeedCodePill(
                            seedCode = seedCode,
                            bestScore = state.currentSeedBestScore,
                            onCopy = { copySeedToClipboard(context, seedCode, copy.seedCopied) },
                            onTapCode = onOpenSeedDialog
                        )
                    }
                }
            }

            // Bottom aim tip only before first shot while not dragging
            AnimatedVisibility(
                visible = state.phase == PlayPhase.AIMING && state.aimDragVector == null && state.shotsThisLevel == 0,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = SpaceSurface.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, SpaceBorder),
                    modifier = Modifier.padding(bottom = 14.dp)
                ) {
                    Text(
                        text = copy.aimHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TelemetryMuted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Result modal overlay (VICTORY_SCREEN / DEFEAT / CAMPAIGN COMPLETE)
        AnimatedVisibility(
            visible = state.phase == PlayPhase.VICTORY_SCREEN || state.phase == PlayPhase.DEFEAT,
            enter = fadeIn() + scaleIn(initialScale = 0.90f),
            exit = fadeOut() + scaleOut(targetScale = 0.95f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            when {
                state.isCampaignComplete && state.phase == PlayPhase.VICTORY_SCREEN -> {
                    CampaignCompleteCard(
                        state = state,
                        copy = copy,
                        onGoHome = onGoHome,
                        onRetry = onRestart
                    )
                }
                state.phase == PlayPhase.VICTORY_SCREEN -> {
                    val breakdown = state.roundScore
                    if (breakdown != null) {
                        val seedCode = state.currentSeedCode
                        val unlockLabels = buildList {
                            state.newlyUnlockedMedals.forEach { medal ->
                                add(
                                    when (medal) {
                                        com.example.engine.SkillMedal.FIRST_STRIKE -> copy.medalFirstStrikeName
                                        com.example.engine.SkillMedal.ORBITAL_SURGEON -> copy.medalOrbitalSurgeonName
                                        com.example.engine.SkillMedal.SURGICAL_WARP -> copy.medalSurgicalWarpName
                                        com.example.engine.SkillMedal.ANTIMATTER_ACE -> copy.medalAntimatterAceName
                                        com.example.engine.SkillMedal.ZONE_CLEAR -> copy.medalZoneClearName
                                        com.example.engine.SkillMedal.GRAND_MASTER -> copy.medalGrandMasterName
                                        com.example.engine.SkillMedal.DAILY_DEVOTEE -> copy.medalDailyDevoteeName
                                        com.example.engine.SkillMedal.ARCHITECT -> copy.medalArchitectName
                                    }
                                )
                            }
                            state.newlyUnlockedTrails.forEach { trail ->
                                add(
                                    when (trail) {
                                        com.example.engine.TrailStyle.QUANTUM_CYAN -> copy.trailQuantumCyan
                                        com.example.engine.TrailStyle.SOLAR_GOLD -> copy.trailSolarGold
                                        com.example.engine.TrailStyle.CRIMSON_PLASMA -> copy.trailCrimsonPlasma
                                        com.example.engine.TrailStyle.EMERALD_VOID -> copy.trailEmeraldVoid
                                    }
                                )
                            }
                        }
                        val unlockPill = if (unlockLabels.isNotEmpty()) {
                            "${copy.unlockPillPrefix}: ${unlockLabels.first()}" +
                                if (unlockLabels.size > 1) " +${unlockLabels.size - 1}" else ""
                        } else {
                            null
                        }
                        VictoryCard(
                            breakdown = breakdown,
                            nextSectorSubtitle = state.nextSectorSubtitle,
                            copy = copy,
                            onNext = onNextLevel,
                            onRetry = onRestart,
                            canReplay = state.replayFrames.size >= 2,
                            onReplay = onReplay,
                            onStarReveal = onStarReveal,
                            seedCode = seedCode,
                            seedBestScore = state.currentSeedBestScore,
                            onCopySeed = seedCode?.let { code ->
                                { copySeedToClipboard(context, code, copy.seedCopied) }
                            },
                            isSharing = state.isSharingCard,
                            onShare = onShareCard,
                            unlockPillText = unlockPill,
                            isSandboxClearCheck = state.mode == GameMode.SANDBOX_TEST
                        )
                    }
                }
                else -> {
                    MissResultCard(
                        state = state,
                        copy = copy,
                        onRetry = onRestart,
                        onBack = onBack,
                        onToggleLanguage = onToggleLanguage
                    )
                }
            }
        }
    }
}

@Composable
private fun ReplayHudBar(
    debugEnabled: Boolean,
    copy: GameCopy,
    onToggleDebug: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = SpaceSurface.copy(alpha = 0.88f),
            border = BorderStroke(1.2.dp, TargetEmerald.copy(alpha = 0.78f)),
            modifier = Modifier.testTag("replay_speed_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SlowMotionVideo,
                    contentDescription = null,
                    tint = TargetEmerald,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = copy.replaySpeedBadge,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    color = TargetEmerald,
                    maxLines = 1
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (debugEnabled) {
                    OrbitalCyan.copy(alpha = 0.22f)
                } else {
                    SpaceSurface.copy(alpha = 0.85f)
                },
                border = BorderStroke(
                    1.dp,
                    if (debugEnabled) OrbitalCyan else SpaceBorder
                )
            ) {
                IconButton(
                    onClick = onToggleDebug,
                    modifier = Modifier.testTag("replay_debug_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = copy.vectorsLabel,
                        tint = if (debugEnabled) OrbitalCyan else TelemetryMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Surface(
                onClick = onSkip,
                shape = RoundedCornerShape(50),
                color = SpaceSurface.copy(alpha = 0.88f),
                border = BorderStroke(1.2.dp, OrbitalCyan.copy(alpha = 0.78f)),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("replay_skip_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = copy.replaySkip,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = StarWhite,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = copy.skipReplayDesc,
                        tint = OrbitalCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectorProgressRail(
    currentStep: Int,
    totalSteps: Int,
    zoneLabel: String,
    isInfinite: Boolean,
    hasGhost: Boolean,
    ghostLabel: String
) {
    val activeColor = if (isInfinite) SolarAmber else OrbitalCyan
    Surface(
        shape = RoundedCornerShape(50),
        color = SpaceSurface.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, SpaceBorder.copy(alpha = 0.85f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .width(106.dp)
                    .height(12.dp)
            ) {
                val midY = size.height * 0.5f
                val stepCount = totalSteps.coerceAtLeast(2)
                val padX = 6.dp.toPx()
                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                val gap = usableW / (stepCount - 1)

                for (i in 0 until stepCount - 1) {
                    val x0 = padX + i * gap
                    val x1 = padX + (i + 1) * gap
                    val completed = (i + 1) < currentStep
                    drawLine(
                        color = if (completed) activeColor.copy(alpha = 0.85f) else SpaceBorder,
                        start = Offset(x0, midY),
                        end = Offset(x1, midY),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                for (i in 0 until stepCount) {
                    val cx = padX + i * gap
                    val nodeNum = i + 1
                    when {
                        nodeNum < currentStep -> {
                            drawCircle(color = activeColor, radius = 3.8.dp.toPx(), center = Offset(cx, midY))
                        }
                        nodeNum == currentStep -> {
                            drawCircle(color = activeColor.copy(alpha = 0.30f), radius = 6.2.dp.toPx(), center = Offset(cx, midY))
                            drawCircle(color = TargetEmerald, radius = 4.0.dp.toPx(), center = Offset(cx, midY))
                        }
                        else -> {
                            drawCircle(color = DeepSpace, radius = 3.6.dp.toPx(), center = Offset(cx, midY))
                            drawCircle(
                                color = TelemetryMuted.copy(alpha = 0.55f),
                                radius = 3.6.dp.toPx(),
                                center = Offset(cx, midY),
                                style = Stroke(width = 1.4.dp.toPx())
                            )
                        }
                    }
                }
            }
            Text(
                text = zoneLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = activeColor,
                maxLines = 1,
                softWrap = false
            )
            if (hasGhost) {
                Text(
                    text = "· $ghostLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = TelemetryMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Designed for zero wrapping/overflow at 360dp width in both ES and EN:
 * Back (48dp) + flexible Sector Badge (~140dp+) + Mute (48dp) + Debug (48dp) + Restart (48dp).
 */
@Composable
private fun TopGameHudBar(
    state: GameState,
    copy: GameCopy,
    onBack: () -> Unit,
    onRestart: () -> Unit,
    onToggleDebug: () -> Unit,
    onToggleMute: () -> Unit
) {
    val sectorTitle = if (state.progress.language == GameLanguage.ES) {
        state.level.titleEs
    } else {
        state.level.titleEn
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = SpaceSurface.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, SpaceBorder)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("hud_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = copy.backToBase,
                    tint = StarWhite,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
            color = SpaceSurface.copy(alpha = 0.82f),
            border = BorderStroke(1.dp, SpaceBorder)
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = state.level.code,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (state.mode == GameMode.INFINITE) SolarAmber else OrbitalCyan,
                        maxLines = 1
                    )
                    if (state.currentMultiplier > 1f) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "×${"%.2f".format(state.currentMultiplier).trimEnd('0').trimEnd('.')}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = SolarAmber,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = if (state.mode == GameMode.INFINITE) {
                        "${copy.streakLabel} ${state.infiniteStreak} · ${state.infiniteRunScore}"
                    } else {
                        sectorTitle
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TelemetryMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Mute / Unmute Audio circular toggle
        Surface(
            shape = CircleShape,
            color = if (!state.progress.audioMuted) {
                OrbitalCyan.copy(alpha = 0.14f)
            } else {
                SpaceSurface.copy(alpha = 0.85f)
            },
            border = BorderStroke(
                1.dp,
                if (!state.progress.audioMuted) OrbitalCyan.copy(alpha = 0.72f) else SpaceBorder
            )
        ) {
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("hud_mute_toggle")
            ) {
                Icon(
                    imageVector = if (state.progress.audioMuted) {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    contentDescription = if (state.progress.audioMuted) copy.unmuteLabel else copy.muteLabel,
                    tint = if (state.progress.audioMuted) TelemetryMuted else OrbitalCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Debug gravity vectors toggle
        Surface(
            shape = CircleShape,
            color = if (state.progress.debugVectorsEnabled) {
                OrbitalCyan.copy(alpha = 0.22f)
            } else {
                SpaceSurface.copy(alpha = 0.85f)
            },
            border = BorderStroke(
                1.dp,
                if (state.progress.debugVectorsEnabled) OrbitalCyan else SpaceBorder
            )
        ) {
            IconButton(
                onClick = onToggleDebug,
                modifier = Modifier.testTag("hud_debug_vectors_toggle")
            ) {
                Icon(
                    imageVector = Icons.Rounded.BugReport,
                    contentDescription = copy.vectorsLabel,
                    tint = if (state.progress.debugVectorsEnabled) OrbitalCyan else TelemetryMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Restart sector button
        Surface(
            shape = CircleShape,
            color = SpaceSurface.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, SpaceBorder)
        ) {
            IconButton(
                onClick = onRestart,
                modifier = Modifier.testTag("hud_restart_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = copy.retryShot,
                    tint = StarWhite,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MissResultCard(
    state: GameState,
    copy: GameCopy,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onToggleLanguage: () -> Unit
) {
    val reason = when {
        state.lastOutcome == FlightOutcome.HIT_BODY && state.hitBodyTypeIsBlackHole -> copy.missBlackHole
        state.lastOutcome == FlightOutcome.HIT_BODY -> copy.missImpactBody
        state.lastOutcome == FlightOutcome.HIT_BARRIER -> copy.missBarrier
        state.lastOutcome == FlightOutcome.TIMEOUT -> copy.missTimeout
        else -> copy.missOutOfBounds
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 340.dp)
            .padding(horizontal = 24.dp),
        shape = RoundedCornerShape(22.dp),
        color = SpaceSurfaceElevated.copy(alpha = 0.95f),
        border = BorderStroke(1.5.dp, SingularityCoral.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = reason,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                ),
                color = SingularityCoral,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${copy.shotsLabel}: ${state.shotsThisLevel}",
                style = MaterialTheme.typography.labelLarge,
                color = TelemetryMuted
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("miss_retry_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OrbitalCyan,
                    contentColor = DeepSpace
                )
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = copy.retryShot,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("miss_back_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SpaceBorder)
                ) {
                    Text(
                        text = if (state.mode == GameMode.CAMPAIGN) copy.sectorsMenu else copy.backToBase,
                        color = TelemetryMuted,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onToggleLanguage,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("miss_language_toggle"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, OrbitalCyan.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = state.progress.language.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = OrbitalCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun CampaignCompleteCard(
    state: GameState,
    copy: GameCopy,
    onGoHome: () -> Unit,
    onRetry: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .padding(horizontal = 24.dp),
        shape = RoundedCornerShape(24.dp),
        color = SpaceSurfaceElevated.copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, SolarAmber.copy(alpha = 0.8f))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = null,
                tint = SolarAmber,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = copy.campaignCompleteTitle,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = SolarAmber,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = copy.campaignCompleteSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TelemetryMuted,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "${copy.campaignBestLabel}: ${state.progress.campaignBestTotalScore}",
                style = MaterialTheme.typography.labelLarge,
                color = OrbitalCyan
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onGoHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("campaign_complete_home_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SolarAmber,
                    contentColor = DeepSpace
                )
            ) {
                Icon(Icons.Rounded.Home, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = copy.backToBase,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SpaceBorder)
            ) {
                Text(text = copy.retryShot, color = StarWhite)
            }
        }
    }
}
