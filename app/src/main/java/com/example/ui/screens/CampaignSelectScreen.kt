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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.CampaignLevels
import com.example.game.GameLanguage
import com.example.game.GameState
import com.example.game.LocalGameStrings
import com.example.game.SectorMasteryHelper
import com.example.game.SectorZoneProgress
import com.example.physics.LevelDefinition
import com.example.physics.LevelDifficulty
import com.example.physics.Vec2
import com.example.ui.components.StarfieldGenerator
import com.example.ui.components.drawDeepSpaceBackdrop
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
import com.example.ui.theme.TelemetrySubtle

/**
 * Compact 360dp-safe Zone & Sector Map Hub (3 zones x 5 sectors, X/45 star mastery).
 */
@Composable
fun CampaignSelectScreen(
    state: GameState,
    onBack: () -> Unit,
    onSelectLevel: (Int) -> Unit,
    parallaxOffset: Vec2 = Vec2.ZERO
) {
    BackHandler(onBack = onBack)

    val copy = LocalGameStrings.current
    val stars = remember { StarfieldGenerator.createStars(count = 72, seed = 3141) }
    val initialZone = remember(state.progress.unlockedCampaignLevel) {
        SectorZoneProgress.from(state.progress.unlockedCampaignLevel).zoneNumber
            .coerceIn(1, SectorMasteryHelper.ZONE_COUNT)
    }
    var selectedZone by remember(initialZone) { mutableIntStateOf(initialZone) }

    val totalStars = SectorMasteryHelper.totalStars(state.progress.levelBestStars)
    val zoneLevels = remember(selectedZone) {
        val ids = SectorMasteryHelper.zoneSectorIds(selectedZone).toSet()
        CampaignLevels.all.filter { it.id in ids }
    }
    val selectedZoneStars = SectorMasteryHelper.zoneStars(selectedZone, state.progress.levelBestStars)

    Box(modifier = Modifier.fillMaxSize().background(DeepSpace)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawDeepSpaceBackdrop(
                stars = stars,
                timeSeconds = 0.5f,
                showSubtleGrid = false,
                parallaxX = parallaxOffset.x,
                parallaxY = parallaxOffset.y
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header: Back + Title + Total X/45★ mastery badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = SpaceSurface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, SpaceBorder)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("campaign_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = copy.backToBase,
                            tint = StarWhite
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = copy.sectorsTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        ),
                        color = StarWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${copy.zoneMasteryLabel} · Z$selectedZone $selectedZoneStars/${SectorMasteryHelper.MAX_ZONE_STARS} ★",
                        style = MaterialTheme.typography.labelSmall,
                        color = OrbitalCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = SolarAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("hub_total_mastery_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = SolarAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "$totalStars/${SectorMasteryHelper.MAX_TOTAL_STARS}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = SolarAmber,
                            maxLines = 1
                        )
                    }
                }
            }

            // 3 compact zone tabs (Z1 / Z2 / Z3) — safe at 360dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (zone in 1..SectorMasteryHelper.ZONE_COUNT) {
                    val isSelected = selectedZone == zone
                    val zStars = SectorMasteryHelper.zoneStars(zone, state.progress.levelBestStars)
                    val tabLabel = when (zone) {
                        1 -> copy.zoneTab1
                        2 -> copy.zoneTab2
                        else -> copy.zoneTab3
                    }
                    val accent = if (isSelected) OrbitalCyan else SpaceBorder
                    Surface(
                        onClick = { selectedZone = zone },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) OrbitalCyan.copy(alpha = 0.16f) else SpaceSurface.copy(alpha = 0.72f),
                        border = BorderStroke(if (isSelected) 1.4.dp else 1.dp, accent),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("zone_tab_$zone")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = tabLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = if (isSelected) StarWhite else TelemetryMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$zStars/${SectorMasteryHelper.MAX_ZONE_STARS} ★",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp
                                ),
                                color = if (zStars >= SectorMasteryHelper.MAX_ZONE_STARS) TargetEmerald else SolarAmber,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 5 compact mission cards for the active zone
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(zoneLevels, key = { it.id }) { level ->
                    val unlocked = SectorMasteryHelper.isUnlocked(level.id, state.progress.unlockedCampaignLevel)
                    val bestScore = state.progress.levelBestScores[level.id] ?: 0
                    val earnedStars = SectorMasteryHelper.effectiveStarsForSector(
                        storedStars = state.progress.levelBestStars[level.id],
                        bestScore = bestScore
                    )
                    SectorRowCard(
                        level = level,
                        language = state.progress.language,
                        unlocked = unlocked,
                        earnedStars = earnedStars,
                        bestScore = bestScore,
                        onClick = { if (unlocked) onSelectLevel(level.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SectorRowCard(
    level: LevelDefinition,
    language: GameLanguage,
    unlocked: Boolean,
    earnedStars: Int,
    bestScore: Int,
    onClick: () -> Unit
) {
    val diffColor = when (level.difficulty) {
        LevelDifficulty.EASY -> TargetEmerald
        LevelDifficulty.MEDIUM -> OrbitalCyan
        LevelDifficulty.HARD -> SolarAmber
        LevelDifficulty.EXTREME -> SingularityCoral
    }
    val title = if (language == GameLanguage.ES) level.titleEs else level.titleEn

    Surface(
        onClick = onClick,
        enabled = unlocked,
        shape = RoundedCornerShape(16.dp),
        color = if (unlocked) SpaceSurfaceElevated.copy(alpha = 0.90f) else SpaceSurface.copy(alpha = 0.50f),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                earnedStars >= 3 -> TargetEmerald.copy(alpha = 0.65f)
                unlocked && earnedStars > 0 -> OrbitalCyan.copy(alpha = 0.55f)
                else -> SpaceBorder
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(78.dp)
            .testTag("sector_card_${level.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sector code badge
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (unlocked) diffColor.copy(alpha = 0.14f) else DeepSpace.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, if (unlocked) diffColor.copy(alpha = 0.5f) else SpaceBorder),
                modifier = Modifier.size(width = 62.dp, height = 46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (unlocked) {
                        Text(
                            text = level.code,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = diffColor,
                            maxLines = 1
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = TelemetrySubtle,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (unlocked) StarWhite else TelemetrySubtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (bestScore > 0) {
                    Text(
                        text = bestScore.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = TelemetryMuted,
                        maxLines = 1
                    )
                }
            }

            // 0-3 stars
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (starIndex in 1..3) {
                    val filled = starIndex <= earnedStars
                    Icon(
                        imageVector = if (filled) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = null,
                        tint = if (filled) SolarAmber else SpaceBorder,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
