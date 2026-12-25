package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.GameState
import com.example.physics.Vec2
import com.example.ui.components.AboutDialog
import com.example.ui.components.StarfieldGenerator
import com.example.ui.components.drawDeepSpaceBackdrop
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.OrbitalCyan
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpaceBorder
import com.example.ui.theme.SpaceSurface
import com.example.ui.theme.SpaceSurfaceElevated
import com.example.ui.theme.StarWhite
import com.example.ui.theme.TargetEmerald
import com.example.ui.theme.TelemetryMuted
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HomeScreen(
    state: GameState,
    onPlayCampaign: () -> Unit,
    onPlayInfinite: () -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleHaptics: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenSeedDialog: () -> Unit,
    onStartDaily: () -> Unit = {},
    onToggleParallax: () -> Unit = {},
    onResetProgress: () -> Unit = {},
    onOpenSandbox: () -> Unit = {},
    onOpenHangar: () -> Unit = {},
    parallaxOffset: Vec2 = Vec2.ZERO
) {
    val copy = com.example.game.LocalGameStrings.current
    val stars = remember { StarfieldGenerator.createStars(count = 100, seed = 9001) }
    var animTime by remember { mutableFloatStateOf(0f) }
    var showAboutDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    animTime += dt
                }
                lastNanos = nanos
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(DeepSpace)) {
        // Live ambient orbital simulation backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawDeepSpaceBackdrop(
                stars = stars,
                timeSeconds = animTime,
                showSubtleGrid = false,
                parallaxX = parallaxOffset.x,
                parallaxY = parallaxOffset.y
            )

            val center = Offset(size.width * 0.5f, size.height * 0.34f)
            val orbitA = size.minDimension * 0.31f
            val orbitB = size.minDimension * 0.43f

            drawCircle(
                color = OrbitalCyan.copy(alpha = 0.16f),
                radius = orbitA,
                center = center,
                style = Stroke(
                    width = 1.6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), phase = animTime * 18f)
                )
            )
            drawCircle(
                color = SolarAmber.copy(alpha = 0.12f),
                radius = orbitB,
                center = center,
                style = Stroke(width = 1.2f)
            )

            // Central dark-core stylized planet
            val planetRadius = size.minDimension * 0.12f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF0E7490).copy(alpha = 0.45f), Color.Transparent),
                    center = center,
                    radius = planetRadius * 2.1f
                ),
                center = center,
                radius = planetRadius * 2.1f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF1E293B), Color(0xFF090E1C)),
                    center = center + Offset(-planetRadius * 0.28f, -planetRadius * 0.28f),
                    radius = planetRadius * 1.35f
                ),
                center = center,
                radius = planetRadius
            )
            drawCircle(
                color = OrbitalCyan.copy(alpha = 0.55f),
                radius = planetRadius,
                center = center,
                style = Stroke(width = 2.4f)
            )

            // Orbiting cyan comet
            val angleA = animTime * 0.85f
            val satA = center + Offset(cos(angleA) * orbitA, sin(angleA) * orbitA)
            for (i in 1..14) {
                val trailAngle = angleA - i * 0.055f
                val trailPos = center + Offset(cos(trailAngle) * orbitA, sin(trailAngle) * orbitA)
                val alpha = (1f - i / 15f) * 0.55f
                drawCircle(
                    color = OrbitalCyan.copy(alpha = alpha),
                    radius = (1f - i / 16f) * 6f,
                    center = trailPos
                )
            }
            drawCircle(color = StarWhite, radius = 6.5f, center = satA)
            drawCircle(color = OrbitalCyan.copy(alpha = 0.35f), radius = 16f, center = satA)

            // Orbiting amber probe
            val angleB = -animTime * 0.48f + 1.2f
            val satB = center + Offset(cos(angleB) * orbitB, sin(angleB) * orbitB)
            drawCircle(color = SolarAmber, radius = 5f, center = satB)
            drawCircle(color = SolarAmber.copy(alpha = 0.28f), radius = 14f, center = satB)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top utility bar: ES/EN toggle + Mute + Parallax + Haptics + About (360dp-safe)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onToggleLanguage,
                    shape = RoundedCornerShape(50),
                    color = SpaceSurface.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, SpaceBorder),
                    modifier = Modifier.testTag("home_language_toggle")
                ) {
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.progress.language.code == "es") "ES / EN" else "EN / ES",
                            style = MaterialTheme.typography.labelLarge,
                            color = OrbitalCyan,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = SpaceSurface.copy(alpha = 0.82f),
                    border = BorderStroke(
                        1.dp,
                        if (!state.progress.audioMuted) OrbitalCyan.copy(alpha = 0.65f) else SpaceBorder
                    )
                ) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier.testTag("home_mute_toggle")
                    ) {
                        Icon(
                            imageVector = if (state.progress.audioMuted) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = if (state.progress.audioMuted) copy.unmuteLabel else copy.muteLabel,
                            tint = if (state.progress.audioMuted) TelemetryMuted else OrbitalCyan,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = SpaceSurface.copy(alpha = 0.82f),
                    border = BorderStroke(
                        1.dp,
                        if (state.progress.parallaxEnabled) OrbitalCyan.copy(alpha = 0.65f) else SpaceBorder
                    )
                ) {
                    IconButton(
                        onClick = onToggleParallax,
                        modifier = Modifier.testTag("home_parallax_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Explore,
                            contentDescription = copy.parallaxDesc,
                            tint = if (state.progress.parallaxEnabled) OrbitalCyan else TelemetryMuted,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = SpaceSurface.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, SpaceBorder)
                ) {
                    IconButton(
                        onClick = onToggleHaptics,
                        modifier = Modifier.testTag("home_haptics_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Vibration,
                            contentDescription = copy.hapticsLabel,
                            tint = if (state.progress.hapticsEnabled) OrbitalCyan else TelemetryMuted,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = SpaceSurface.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, SpaceBorder)
                ) {
                    IconButton(
                        onClick = { showAboutDialog = true },
                        modifier = Modifier.testTag("home_about_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = copy.aboutDesc,
                            tint = TelemetryMuted,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1.1f))

            // Title lockup
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "GRAV-0",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 58.sp,
                        letterSpacing = 8.sp
                    ),
                    color = StarWhite,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = copy.subtitle,
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 3.2.sp),
                    color = OrbitalCyan,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.weight(0.75f))

            // Compact local records card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                shape = RoundedCornerShape(18.dp),
                color = SpaceSurface.copy(alpha = 0.84f),
                border = BorderStroke(1.dp, SpaceBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RecordMetric(
                        label = copy.campaignBestLabel,
                        value = state.progress.campaignBestTotalScore.toString(),
                        accent = OrbitalCyan
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 1.dp, height = 34.dp)
                            .background(SpaceBorder)
                    )
                    RecordMetric(
                        label = copy.infiniteBestLabel,
                        value = state.progress.infiniteBestScore.toString(),
                        accent = SolarAmber
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 1.dp, height = 34.dp)
                            .background(SpaceBorder)
                    )
                    RecordMetric(
                        label = copy.streakBestLabel,
                        value = "${state.progress.infiniteBestStreak}x",
                        accent = Color(0xFF34D399)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Compact 360dp-safe Offline Daily Challenge card
            DailyChallengeCard(
                seedCode = state.dailySeedCode,
                streak = state.dailyCurrentStreak,
                completedToday = state.dailyCompletedToday,
                bestScore = if (state.dailyCompletedToday) state.progress.dailyBestScore else 0,
                title = copy.dailyTitle,
                doneLabel = copy.dailyCompleted,
                playDesc = copy.dailyPlayDesc,
                onClick = onStartDaily,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Primary CTAs
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onPlayCampaign,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("play_campaign_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OrbitalCyan,
                        contentColor = DeepSpace
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = copy.playCampaign,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        )
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = DeepSpace.copy(alpha = 0.22f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "${state.totalStarsEarned}/${com.example.game.SectorMasteryHelper.MAX_TOTAL_STARS}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = DeepSpace,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = DeepSpace,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onPlayInfinite,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("play_infinite_button"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, SolarAmber.copy(alpha = 0.85f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = SpaceSurfaceElevated.copy(alpha = 0.72f),
                        contentColor = SolarAmber
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AllInclusive,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = copy.playInfinite,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.8.sp
                        )
                    )
                }

                androidx.compose.material3.TextButton(
                    onClick = onOpenSeedDialog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("home_play_seed_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tag,
                        contentDescription = null,
                        tint = SolarAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = copy.playSeed,
                        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.6.sp),
                        color = SolarAmber
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenSandbox,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_sandbox_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OrbitalCyan.copy(alpha = 0.52f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SpaceSurface.copy(alpha = 0.72f),
                            contentColor = OrbitalCyan
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Build,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = copy.sandboxButton,
                            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.2.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenHangar,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_hangar_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, TargetEmerald.copy(alpha = 0.52f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SpaceSurface.copy(alpha = 0.72f),
                            contentColor = TargetEmerald
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${copy.hangarButton} ${state.unlockedMedalsCount}/${com.example.engine.MedalsHelper.MAX_MEDALS}",
                            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.0.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }

        if (showAboutDialog) {
            AboutDialog(
                onDismiss = { showAboutDialog = false },
                onResetProgress = onResetProgress,
                hapticsEnabled = state.progress.hapticsEnabled,
                onToggleHaptics = onToggleHaptics
            )
        }
    }
}

@Composable
private fun RecordMetric(
    label: String,
    value: String,
    accent: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = Icons.Rounded.EmojiEvents,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = StarWhite
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TelemetryMuted,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun DailyChallengeCard(
    seedCode: String,
    streak: Int,
    completedToday: Boolean,
    bestScore: Int,
    title: String,
    doneLabel: String,
    playDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (completedToday) TargetEmerald else SolarAmber
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = SpaceSurfaceElevated.copy(alpha = 0.86f),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
        modifier = modifier
            .height(60.dp)
            .testTag("home_daily_challenge_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (completedToday) Icons.Rounded.CheckCircle else Icons.Rounded.Today,
                contentDescription = playDesc,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    ),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = seedCode,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = StarWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (streak > 0) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = SolarAmber.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = SolarAmber,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = streak.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = SolarAmber,
                            maxLines = 1
                        )
                    }
                }
            }
            if (completedToday && bestScore > 0) {
                Text(
                    text = "$doneLabel · $bestScore",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TargetEmerald,
                    maxLines = 1
                )
            }
        }
    }
}
