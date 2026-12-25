package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.MedalsHelper
import com.example.engine.SkillMedal
import com.example.engine.TrailStyle
import com.example.game.GameCopy
import com.example.game.GameState
import com.example.game.LocalGameStrings
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.OrbitalCyan
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpaceBorder
import com.example.ui.theme.SpaceSurface
import com.example.ui.theme.SpaceSurfaceElevated
import com.example.ui.theme.StarWhite
import com.example.ui.theme.TargetEmerald
import com.example.ui.theme.TelemetryMuted

@Composable
fun HangarScreen(
    state: GameState,
    onBack: () -> Unit,
    onSelectTrail: (TrailStyle) -> Unit
) {
    BackHandler { onBack() }
    val copy = LocalGameStrings.current
    val activeTrail = state.activeTrailStyle
    val totalStars = state.totalStarsEarned
    val dailyStreak = state.dailyCurrentStreak
    val verifiedCustom = state.progress.verifiedCustomCount
    val medalsMask = state.progress.medalsMask
    val unlockedMedals = state.unlockedMedalsCount

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepSpace)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = SpaceSurface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, SpaceBorder)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("hangar_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = copy.backToBase,
                            tint = StarWhite,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = copy.hangarTitle,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    ),
                    color = StarWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = TargetEmerald.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, TargetEmerald.copy(alpha = 0.7f)),
                    modifier = Modifier.testTag("hangar_medals_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = TargetEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "$unlockedMedals/${MedalsHelper.MAX_MEDALS}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = TargetEmerald
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Cosmetic Trails Section
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = OrbitalCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = copy.hangarTrailsSection,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp
                            ),
                            color = OrbitalCyan
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(end = 4.dp)
                    ) {
                        items(TrailStyle.entries) { trail ->
                            val unlocked = TrailStyle.isUnlocked(
                                style = trail,
                                totalStars = totalStars,
                                dailyStreak = dailyStreak,
                                verifiedCustomCount = verifiedCustom
                            )
                            val equipped = trail == activeTrail
                            TrailSwatchCard(
                                trail = trail,
                                name = trailName(copy, trail),
                                requirement = trailReq(copy, trail),
                                unlocked = unlocked,
                                equipped = equipped,
                                copy = copy,
                                onClick = { if (unlocked) onSelectTrail(trail) }
                            )
                        }
                    }
                }

                // Skill Medals 2-column Grid
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = null,
                            tint = SolarAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = copy.hangarMedalsSection,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp
                            ),
                            color = SolarAmber
                        )
                    }

                    val rows = SkillMedal.entries.chunked(2)
                    rows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { medal ->
                                val unlocked = MedalsHelper.has(medalsMask, medal)
                                MedalGridCard(
                                    medal = medal,
                                    name = medalName(copy, medal),
                                    requirement = medalReq(copy, medal),
                                    unlocked = unlocked,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun TrailSwatchCard(
    trail: TrailStyle,
    name: String,
    requirement: String,
    unlocked: Boolean,
    equipped: Boolean,
    copy: GameCopy,
    onClick: () -> Unit
) {
    val primary = Color(trail.primaryHex)
    val glow = Color(trail.glowHex)
    val core = Color(trail.coreHex)
    val borderColor = when {
        equipped -> primary
        unlocked -> primary.copy(alpha = 0.45f)
        else -> SpaceBorder
    }

    Surface(
        onClick = onClick,
        enabled = unlocked,
        shape = RoundedCornerShape(16.dp),
        color = if (equipped) SpaceSurfaceElevated else SpaceSurface.copy(alpha = 0.80f),
        border = BorderStroke(if (equipped) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .width(146.dp)
            .testTag("trail_card_${trail.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Comet preview strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(Color(0xFF060C1A), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
                    val midY = size.height * 0.5f
                    val startX = 4f
                    val endX = size.width - 10f
                    drawLine(
                        brush = Brush.horizontalGradient(listOf(Color.Transparent, glow.copy(alpha = 0.45f))),
                        start = Offset(startX, midY),
                        end = Offset(endX, midY),
                        strokeWidth = 14f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        brush = Brush.horizontalGradient(listOf(Color.Transparent, primary)),
                        start = Offset(startX + 10f, midY),
                        end = Offset(endX, midY),
                        strokeWidth = 6f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(color = glow.copy(alpha = 0.45f), radius = 14f, center = Offset(endX, midY))
                    drawCircle(color = primary, radius = 7f, center = Offset(endX, midY))
                    drawCircle(color = core, radius = 4f, center = Offset(endX, midY))
                }
            }

            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (unlocked) StarWhite else TelemetryMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when {
                    equipped -> {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = copy.trailEquipped,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = primary,
                            maxLines = 1
                        )
                    }
                    unlocked -> {
                        Text(
                            text = requirement,
                            style = MaterialTheme.typography.labelSmall,
                            color = TelemetryMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = copy.trailLocked,
                            tint = TelemetryMuted,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = requirement,
                            style = MaterialTheme.typography.labelSmall,
                            color = TelemetryMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MedalGridCard(
    medal: SkillMedal,
    name: String,
    requirement: String,
    unlocked: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = when (medal) {
        SkillMedal.FIRST_STRIKE -> OrbitalCyan
        SkillMedal.ORBITAL_SURGEON -> SolarAmber
        SkillMedal.SURGICAL_WARP -> Color(0xFF2DD4BF)
        SkillMedal.ANTIMATTER_ACE -> Color(0xFFF43F5E)
        SkillMedal.ZONE_CLEAR -> TargetEmerald
        SkillMedal.GRAND_MASTER -> SolarAmber
        SkillMedal.DAILY_DEVOTEE -> Color(0xFFFB923C)
        SkillMedal.ARCHITECT -> OrbitalCyan
    }

    Surface(
        modifier = modifier.testTag("medal_card_${medal.name.lowercase()}"),
        shape = RoundedCornerShape(16.dp),
        color = if (unlocked) SpaceSurfaceElevated else SpaceSurface.copy(alpha = 0.62f),
        border = BorderStroke(
            width = if (unlocked) 1.4.dp else 1.dp,
            color = if (unlocked) accent.copy(alpha = 0.72f) else SpaceBorder.copy(alpha = 0.6f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(
                            if (unlocked) accent.copy(alpha = 0.18f) else Color(0xFF0A1222),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (unlocked) medalIcon(medal) else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (unlocked) accent else TelemetryMuted.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (unlocked) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = TargetEmerald,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (unlocked) StarWhite else TelemetryMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = requirement,
                style = MaterialTheme.typography.labelSmall,
                color = if (unlocked) TelemetryMuted else TelemetryMuted.copy(alpha = 0.65f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun trailName(copy: GameCopy, trail: TrailStyle): String = when (trail) {
    TrailStyle.QUANTUM_CYAN -> copy.trailQuantumCyan
    TrailStyle.SOLAR_GOLD -> copy.trailSolarGold
    TrailStyle.CRIMSON_PLASMA -> copy.trailCrimsonPlasma
    TrailStyle.EMERALD_VOID -> copy.trailEmeraldVoid
}

private fun trailReq(copy: GameCopy, trail: TrailStyle): String = when (trail) {
    TrailStyle.QUANTUM_CYAN -> copy.trailReqDefault
    TrailStyle.SOLAR_GOLD -> copy.trailReqStars15
    TrailStyle.CRIMSON_PLASMA -> copy.trailReqStars30
    TrailStyle.EMERALD_VOID -> copy.trailReqEmerald
}

private fun medalName(copy: GameCopy, medal: SkillMedal): String = when (medal) {
    SkillMedal.FIRST_STRIKE -> copy.medalFirstStrikeName
    SkillMedal.ORBITAL_SURGEON -> copy.medalOrbitalSurgeonName
    SkillMedal.SURGICAL_WARP -> copy.medalSurgicalWarpName
    SkillMedal.ANTIMATTER_ACE -> copy.medalAntimatterAceName
    SkillMedal.ZONE_CLEAR -> copy.medalZoneClearName
    SkillMedal.GRAND_MASTER -> copy.medalGrandMasterName
    SkillMedal.DAILY_DEVOTEE -> copy.medalDailyDevoteeName
    SkillMedal.ARCHITECT -> copy.medalArchitectName
}

private fun medalReq(copy: GameCopy, medal: SkillMedal): String = when (medal) {
    SkillMedal.FIRST_STRIKE -> copy.medalFirstStrikeReq
    SkillMedal.ORBITAL_SURGEON -> copy.medalOrbitalSurgeonReq
    SkillMedal.SURGICAL_WARP -> copy.medalSurgicalWarpReq
    SkillMedal.ANTIMATTER_ACE -> copy.medalAntimatterAceReq
    SkillMedal.ZONE_CLEAR -> copy.medalZoneClearReq
    SkillMedal.GRAND_MASTER -> copy.medalGrandMasterReq
    SkillMedal.DAILY_DEVOTEE -> copy.medalDailyDevoteeReq
    SkillMedal.ARCHITECT -> copy.medalArchitectReq
}

private fun medalIcon(medal: SkillMedal): ImageVector = when (medal) {
    SkillMedal.FIRST_STRIKE -> Icons.Rounded.Bolt
    SkillMedal.ORBITAL_SURGEON -> Icons.Rounded.TrackChanges
    SkillMedal.SURGICAL_WARP -> Icons.Rounded.SwapHoriz
    SkillMedal.ANTIMATTER_ACE -> Icons.Rounded.BlurOn
    SkillMedal.ZONE_CLEAR -> Icons.Rounded.Shield
    SkillMedal.GRAND_MASTER -> Icons.Rounded.WorkspacePremium
    SkillMedal.DAILY_DEVOTEE -> Icons.Rounded.LocalFireDepartment
    SkillMedal.ARCHITECT -> Icons.Rounded.Architecture
}
