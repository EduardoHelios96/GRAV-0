package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.GameCopy
import com.example.game.RoundScoreBreakdown
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.OrbitalCyan
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarAmberBright
import com.example.ui.theme.SpaceBorder
import com.example.ui.theme.StarWhite
import com.example.ui.theme.TargetEmerald
import com.example.ui.theme.TelemetryMuted
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Commercial-grade frosted glass victory overlay for GRAV-0.
 * Features double neon cyan framing, corner micro-brackets, pulsing record badge,
 * staggered 3-star volumetric bursts (200ms offset), stylized telemetry rows,
 * glowing digital total score, and dynamic gradient CTA with animated chevrons.
 */
@Composable
fun VictoryCard(
    breakdown: RoundScoreBreakdown,
    nextSectorSubtitle: String,
    copy: GameCopy,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    canReplay: Boolean = false,
    onReplay: (() -> Unit)? = null,
    onStarReveal: (Int) -> Unit = {},
    seedCode: String? = null,
    seedBestScore: Int = 0,
    onCopySeed: (() -> Unit)? = null,
    isSharing: Boolean = false,
    onShare: (() -> Unit)? = null,
    unlockPillText: String? = null,
    isSandboxClearCheck: Boolean = false,
    modifier: Modifier = Modifier
) {
    // Staggered animations for the 3 stars (200ms offset each) and score counter roll-up
    val starScales = remember(breakdown) { List(3) { Animatable(0f) } }
    val starBursts = remember(breakdown) { List(3) { Animatable(0f) } }
    val animatedTotal = remember(breakdown) { Animatable(0f) }

    LaunchedEffect(breakdown) {
        launch {
            animatedTotal.animateTo(
                targetValue = breakdown.totalPoints.toFloat(),
                animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing)
            )
        }
        for (i in 0 until 3) {
            delay(if (i == 0) 90L else 200L)
            if (i < breakdown.stars) {
                onStarReveal(i)
                launch {
                    starScales[i].animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
                launch {
                    starBursts[i].animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
                    )
                }
            } else {
                launch {
                    starScales[i].animateTo(
                        targetValue = 0.92f,
                        animationSpec = tween(durationMillis = 220)
                    )
                }
            }
        }
    }

    val infinite = rememberInfiniteTransition(label = "victory_card_fx")
    val pulse by infinite.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1150, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "record_pulse"
    )
    val chevronPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "chevron_sweep"
    )

    // Cache heavy static brushes outside drawBehind lambdas
    val panelBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xE80C162A),
                Color(0xF0081020),
                Color(0xF5050B16)
            )
        )
    }
    val ctaBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(OrbitalCyan, Color(0xFF14B8A6), TargetEmerald)
        )
    }
    val starGoldBrush = remember {
        Brush.radialGradient(
            colors = listOf(Color(0xFFFFF7CD), SolarAmberBright, Color(0xFFEA580C))
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 382.dp)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        // Frosted glass panel with double neon cyan border + corner micro-brackets
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (breakdown.isNewRecord) 18.dp else 0.dp)
                .drawBehind {
                    val corner = CornerRadius(26.dp.toPx(), 26.dp.toPx())
                    // Outer soft neon aura
                    drawRoundRect(
                        color = OrbitalCyan.copy(alpha = 0.16f),
                        topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                        size = Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()),
                        cornerRadius = CornerRadius(29.dp.toPx(), 29.dp.toPx()),
                        style = Stroke(width = 4.dp.toPx())
                    )
                    // Translucent dark frosted glass fill
                    drawRoundRect(brush = panelBrush, cornerRadius = corner)

                    // Subtle telemetry horizontal hairline grid inside panel
                    val lineSpacing = 28.dp.toPx()
                    var ly = 24.dp.toPx()
                    while (ly < size.height - 20.dp.toPx()) {
                        drawLine(
                            color = Color(0x0B22D3EE),
                            start = Offset(16.dp.toPx(), ly),
                            end = Offset(size.width - 16.dp.toPx(), ly),
                            strokeWidth = 1f
                        )
                        ly += lineSpacing
                    }

                    // Double 1.5dp neon cyan frame
                    drawRoundRect(
                        color = OrbitalCyan.copy(alpha = 0.85f),
                        cornerRadius = corner,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    val inset = 5.dp.toPx()
                    drawRoundRect(
                        color = OrbitalCyan.copy(alpha = 0.28f),
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2f, size.height - inset * 2f),
                        cornerRadius = CornerRadius(21.dp.toPx(), 21.dp.toPx()),
                        style = Stroke(width = 1.2.dp.toPx())
                    )

                    // Corner micro-brackets (tactical sci-fi lock framing)
                    drawCornerBrackets(
                        width = size.width,
                        height = size.height,
                        bracketLen = 18.dp.toPx(),
                        inset = 10.dp.toPx(),
                        color = TargetEmerald.copy(alpha = 0.88f),
                        strokeWidth = 2.2.dp.toPx()
                    )
                }
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (breakdown.isNewRecord) {
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Stylized title flanked by holographic diamond/line accents
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                HolographicWing(flipped = false, modifier = Modifier.weight(1f))
                Text(
                    text = copy.winTitle,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        letterSpacing = 2.4.sp
                    ),
                    color = TargetEmerald,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp)
                )
                HolographicWing(flipped = true, modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Sequential 3-Star Volumetric Canvas Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until 3) {
                    val isCenter = i == 1
                    val earned = i < breakdown.stars
                    VolumetricStarCanvas(
                        earned = earned,
                        scale = starScales[i].value,
                        burstProgress = starBursts[i].value,
                        goldBrush = starGoldBrush,
                        modifier = Modifier
                            .offset(y = if (isCenter) (-8).dp else 2.dp)
                            .size(if (isCenter) 70.dp else 56.dp)
                    )
                    if (i < 2) Spacer(modifier = Modifier.width(8.dp))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Stylized breakdown rows
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x55060C1A), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                TelemetryBreakdownRow(
                    icon = Icons.Rounded.GpsFixed,
                    iconTint = TargetEmerald,
                    label = copy.baseHitLabel,
                    value = "+${breakdown.basePoints}",
                    valueColor = StarWhite
                )
                if (breakdown.firstTryBonus > 0) {
                    TelemetryBreakdownRow(
                        icon = Icons.Rounded.Bolt,
                        iconTint = OrbitalCyan,
                        label = copy.firstTryBonus,
                        value = "+${breakdown.firstTryBonus}",
                        valueColor = OrbitalCyan
                    )
                }
                if (breakdown.grazeCount > 0) {
                    TelemetryBreakdownRow(
                        icon = Icons.Rounded.TrackChanges,
                        iconTint = SolarAmber,
                        label = "${copy.grazeBonus} ×${breakdown.grazeCount}",
                        value = "+${breakdown.grazePoints}",
                        valueColor = SolarAmberBright,
                        pillColor = SolarAmber.copy(alpha = 0.14f)
                    )
                }
                if (breakdown.bounceCount > 0) {
                    TelemetryBreakdownRow(
                        icon = Icons.Rounded.Refresh,
                        iconTint = OrbitalCyan,
                        label = "${copy.bounceBonus} ×${breakdown.bounceCount}",
                        value = "+${breakdown.bouncePoints}",
                        valueColor = OrbitalCyan
                    )
                }
                if (breakdown.multiplier > 1f) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = Color(0xFFFB923C),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = copy.comboLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFFDBA74)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0x38F97316),
                            border = BorderStroke(1.dp, Color(0xFFFB923C))
                        ) {
                            val multStr = "×${"%.2f".format(breakdown.multiplier).trimEnd('0').trimEnd('.')}"
                            Text(
                                text = multStr,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = SolarAmberBright,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

                if (unlockPillText != null && unlockPillText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = TargetEmerald.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, TargetEmerald.copy(alpha = 0.72f)),
                        modifier = Modifier.testTag("victory_unlock_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WorkspacePremium,
                                contentDescription = null,
                                tint = TargetEmerald,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = unlockPillText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = TargetEmerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (seedCode != null && onCopySeed != null && !isSandboxClearCheck) {
                    SeedCodePill(
                        seedCode = seedCode,
                        bestScore = seedBestScore,
                        onCopy = onCopySeed
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Glowing digital score display
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color(0x2822D3EE), Color.Transparent)
                        ),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (breakdown.isNewRecord) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = SolarAmberBright,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = "${copy.scoreLabel}: ${animatedTotal.value.roundToInt()}",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                        letterSpacing = 2.sp
                    ),
                    color = StarWhite
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Primary dynamic gradient CTA: "SIGUIENTE SECTOR" + animated chevrons + next sector subtitle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ctaBrush)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onNext
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("result_next_button"),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = if (isSandboxClearCheck) copy.sandboxBackToEditor else copy.nextSector,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp
                            ),
                            color = DeepSpace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        // Animated >>> chevron sweep
                        AnimatedChevrons(phase = chevronPhase)
                    }
                    if (nextSectorSubtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = nextSectorSubtitle,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = DeepSpace.copy(alpha = 0.80f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Secondary row: compact Slow-Mo Replay + Retry (360dp-safe in ES & EN)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (canReplay && onReplay != null) {
                    OutlinedButton(
                        onClick = onReplay,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("result_slowmo_replay_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, TargetEmerald.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = copy.replayDesc,
                            tint = TargetEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = copy.replayShot,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                            color = StarWhite,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("result_replay_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, OrbitalCyan.copy(alpha = 0.42f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = OrbitalCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = copy.retryShot,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = StarWhite,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onShare != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.65f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = onShare,
                            enabled = !isSharing,
                            modifier = Modifier.testTag("result_share_button")
                        ) {
                            if (isSharing) {
                                CircularProgressIndicator(
                                    color = SolarAmber,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = copy.shareCard,
                                    tint = SolarAmber,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating pulsing "NUEVO RÉCORD" crown badge anchored on top rim
        if (breakdown.isNewRecord) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF231705),
                border = BorderStroke(1.5.dp, SolarAmberBright.copy(alpha = 0.7f + 0.3f * pulse)),
                shadowElevation = 6.dp,
                modifier = Modifier.drawBehind {
                    drawRoundRect(
                        color = SolarAmber.copy(alpha = 0.35f * pulse),
                        topLeft = Offset(-5.dp.toPx(), -4.dp.toPx()),
                        size = Size(size.width + 10.dp.toPx(), size.height + 8.dp.toPx()),
                        cornerRadius = CornerRadius(50.dp.toPx(), 50.dp.toPx())
                    )
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = SolarAmberBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = copy.newRecord,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp
                        ),
                        color = SolarAmberBright
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryBreakdownRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color,
    pillColor: Color = Color.Transparent
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(pillColor, RoundedCornerShape(8.dp))
            .padding(horizontal = if (pillColor == Color.Transparent) 0.dp else 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TelemetryMuted
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = valueColor
        )
    }
}

@Composable
private fun AnimatedChevrons(phase: Float) {
    Row(horizontalArrangement = Arrangement.spacedBy((-3).dp)) {
        for (i in 0 until 3) {
            val active = (phase - i).let { d ->
                when {
                    d in 0f..1f -> 1f - d * 0.45f
                    else -> 0.35f
                }
            }
            Text(
                text = "›",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp
                ),
                color = DeepSpace.copy(alpha = active)
            )
        }
    }
}

@Composable
private fun HolographicWing(flipped: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.height(10.dp)) {
        val midY = size.height * 0.5f
        val startX = if (flipped) 0f else size.width
        val endX = if (flipped) size.width else 0f
        drawLine(
            color = TargetEmerald.copy(alpha = 0.65f),
            start = Offset(startX, midY),
            end = Offset(endX, midY),
            strokeWidth = 1.5.dp.toPx()
        )
        val diamondX = if (flipped) 4.dp.toPx() else size.width - 4.dp.toPx()
        val r = 3.dp.toPx()
        val path = Path().apply {
            moveTo(diamondX, midY - r)
            lineTo(diamondX + r, midY)
            lineTo(diamondX, midY + r)
            lineTo(diamondX - r, midY)
            close()
        }
        drawPath(path, color = OrbitalCyan)
    }
}

@Composable
private fun VolumetricStarCanvas(
    earned: Boolean,
    scale: Float,
    burstProgress: Float,
    goldBrush: Brush,
    modifier: Modifier = Modifier
) {
    val starPath = remember { Path() }

    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val maxR = size.minDimension * 0.38f

        // Circular micro-trail halo behind earned star
        if (earned && scale > 0.05f) {
            drawCircle(
                color = SolarAmber.copy(alpha = (0.36f * (1f - burstProgress * 0.55f)).coerceIn(0f, 0.4f)),
                radius = maxR * (1.0f + 0.52f * burstProgress),
                center = Offset(cx, cy),
                style = Stroke(width = 2.dp.toPx())
            )
            // Radial reveal spark burst
            if (burstProgress < 0.99f) {
                val sparkAlpha = (1f - burstProgress).coerceIn(0f, 1f)
                for (i in 0 until 8) {
                    val a = (i * (2.0 * PI / 8.0)).toFloat()
                    val dist = maxR * (0.7f + 0.95f * burstProgress)
                    drawCircle(
                        color = SolarAmberBright.copy(alpha = sparkAlpha * 0.9f),
                        radius = (3.2f * (1f - burstProgress)).coerceAtLeast(1f) * density / 2.2f,
                        center = Offset(cx + cos(a) * dist, cy + sin(a) * dist),
                        blendMode = BlendMode.Screen
                    )
                }
            }
        }

        val outerR = maxR * scale.coerceAtLeast(0.01f)
        val innerR = outerR * 0.46f
        starPath.reset()
        for (i in 0 until 10) {
            val angle = (-PI / 2.0 + i * (PI / 5.0)).toFloat()
            val r = if (i % 2 == 0) outerR else innerR
            val x = cx + cos(angle) * r
            val y = cy + sin(angle) * r
            if (i == 0) starPath.moveTo(x, y) else starPath.lineTo(x, y)
        }
        starPath.close()

        if (earned && scale > 0.05f) {
            drawPath(path = starPath, brush = goldBrush)
            drawPath(
                path = starPath,
                color = Color(0xFFFFF7CD).copy(alpha = 0.9f),
                style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
            )
        } else {
            drawPath(
                path = starPath,
                color = Color(0xFF0E182B)
            )
            drawPath(
                path = starPath,
                color = SpaceBorder,
                style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
            )
        }
    }
}

private fun DrawScope.drawCornerBrackets(
    width: Float,
    height: Float,
    bracketLen: Float,
    inset: Float,
    color: Color,
    strokeWidth: Float
) {
    // Top-left
    drawLine(color, Offset(inset, inset + bracketLen), Offset(inset, inset), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(inset, inset), Offset(inset + bracketLen, inset), strokeWidth, StrokeCap.Round)
    // Top-right
    drawLine(color, Offset(width - inset - bracketLen, inset), Offset(width - inset, inset), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(width - inset, inset), Offset(width - inset, inset + bracketLen), strokeWidth, StrokeCap.Round)
    // Bottom-left
    drawLine(color, Offset(inset, height - inset - bracketLen), Offset(inset, height - inset), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(inset, height - inset), Offset(inset + bracketLen, height - inset), strokeWidth, StrokeCap.Round)
    // Bottom-right
    drawLine(color, Offset(width - inset - bracketLen, height - inset), Offset(width - inset, height - inset), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(width - inset, height - inset), Offset(width - inset, height - inset - bracketLen), strokeWidth, StrokeCap.Round)
}
