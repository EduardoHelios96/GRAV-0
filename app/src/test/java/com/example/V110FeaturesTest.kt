package com.example

import com.example.engine.RectBounds
import com.example.engine.ThumbnailProjection
import com.example.game.OnboardingFlags
import com.example.game.SectorMasteryHelper
import com.example.physics.TrailPoint
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for v1.1.0 helpers (zero Android UI/Robolectric/Mockito imports).
 */
class V110FeaturesTest {

    @Test
    fun sectorMasteryComputesZoneTotalsTotalStarsAndUnlockRules() {
        val rawStored = mapOf(
            1 to 3, 2 to 2, 3 to 5, // 5 clamps to 3
            6 to -1, // -1 clamps to 0, falls back to 1 when score > 0
            15 to 3
        )
        val bestScores = mapOf(
            1 to 1400, 2 to 900, 3 to 1200,
            4 to 750, // legacy score with no star stored -> 1 star
            6 to 600,
            15 to 1800
        )
        val resolved = SectorMasteryHelper.resolveStarsMap(
            storedStars = rawStored,
            bestScores = bestScores,
            sectorIds = 1..15
        )
        assertEquals(3, resolved[3]) // clamped from 5
        assertEquals(1, resolved[4]) // legacy fallback
        assertEquals(1, resolved[6]) // clamped from -1 then fallback because score > 0

        assertEquals(9, SectorMasteryHelper.zoneStars(1, resolved)) // 3+2+3+1+0
        assertEquals(1, SectorMasteryHelper.zoneStars(2, resolved)) // 1
        assertEquals(3, SectorMasteryHelper.zoneStars(3, resolved)) // 3
        assertEquals(13, SectorMasteryHelper.totalStars(resolved))

        assertTrue(SectorMasteryHelper.isUnlocked(1, 5))
        assertTrue(SectorMasteryHelper.isUnlocked(5, 5))
        assertFalse(SectorMasteryHelper.isUnlocked(6, 5))
        assertFalse(SectorMasteryHelper.isUnlocked(0, 15))
    }

    @Test
    fun sectorMasteryCompactCodecHandlesCorruptEntriesAndClamping() {
        val parsed = SectorMasteryHelper.parseStarsCompact("1:3;bad;2:9;3:-2;99:3;4:1;5:abc")
        assertEquals(3, parsed[1])
        assertEquals(3, parsed[2])
        assertEquals(null, parsed[3])
        assertEquals(null, parsed[99])
        assertEquals(1, parsed[4])

        val serialized = SectorMasteryHelper.serializeStarsCompact(mapOf(4 to 1, 1 to 3, 2 to 5))
        assertEquals("1:3;2:3;4:1", serialized)
    }

    @Test
    fun onboardingFlagsSupportSetHasClearSanitizeAndReset() {
        var mask = OnboardingFlags.FLAG_NONE
        assertFalse(OnboardingFlags.hasSeen(mask, OnboardingFlags.FLAG_DRAG_SEC01))

        mask = OnboardingFlags.markSeen(mask, OnboardingFlags.FLAG_DRAG_SEC01)
        mask = OnboardingFlags.markSeen(mask, OnboardingFlags.FLAG_PORTAL_SEC11)
        assertTrue(OnboardingFlags.hasSeen(mask, OnboardingFlags.FLAG_DRAG_SEC01))
        assertFalse(OnboardingFlags.hasSeen(mask, OnboardingFlags.FLAG_REPULSOR_SEC09))
        assertTrue(OnboardingFlags.hasSeen(mask, OnboardingFlags.FLAG_PORTAL_SEC11))

        mask = OnboardingFlags.clear(mask, OnboardingFlags.FLAG_DRAG_SEC01)
        assertFalse(OnboardingFlags.hasSeen(mask, OnboardingFlags.FLAG_DRAG_SEC01))
        assertTrue(OnboardingFlags.hasSeen(mask, OnboardingFlags.FLAG_PORTAL_SEC11))

        val corrupt = -1
        val sanitized = OnboardingFlags.sanitize(corrupt)
        assertEquals(OnboardingFlags.ALL_KNOWN_MASK, sanitized)

        assertEquals(OnboardingFlags.FLAG_NONE, OnboardingFlags.reset())
        assertEquals(OnboardingFlags.FLAG_TIMING_SEC13, OnboardingFlags.flagForSector(13))
        assertEquals(OnboardingFlags.FLAG_NONE, OnboardingFlags.flagForSector(7))
    }

    @Test
    fun thumbnailProjectionFitsProportionallyCentersAndGuardsNaN() {
        val target = RectBounds(left = 104f, top = 248f, right = 976f, bottom = 902f)
        val proj = ThumbnailProjection(
            worldWidth = WorldConfig.WIDTH,
            worldHeight = WorldConfig.HEIGHT,
            targetRect = target,
            padding = 34f
        )
        assertTrue(proj.scale > 0f && proj.scale.isFinite())

        val tl = proj.map(Vec2(0f, 0f))
        val br = proj.map(Vec2(WorldConfig.WIDTH, WorldConfig.HEIGHT))
        assertTrue(tl.x >= target.left + 33.9f && br.x <= target.right - 33.9f)
        assertTrue(tl.y >= target.top + 33.9f && br.y <= target.bottom - 33.9f)

        // Centered horizontally inside wide map frame
        val leftMargin = tl.x - (target.left + 34f)
        val rightMargin = (target.right - 34f) - br.x
        assertEquals(leftMargin, rightMargin, 0.5f)

        // Aspect ratio preserved (1000 : 1800)
        val mappedAspect = (br.x - tl.x) / (br.y - tl.y)
        assertEquals(WorldConfig.WIDTH / WorldConfig.HEIGHT, mappedAspect, 0.001f)

        // Degenerate zero-size target produces finite outputs (zero NaN)
        val zeroProj = ThumbnailProjection(0f, -10f, RectBounds(10f, 10f, 10f, 10f), padding = 50f)
        val mappedNan = zeroProj.map(Vec2(Float.NaN, Float.POSITIVE_INFINITY))
        assertTrue(mappedNan.isFinite())
    }

    @Test
    fun thumbnailProjectionSplitsPathAtPortalJumpBreaks() {
        val proj = ThumbnailProjection(
            worldWidth = WorldConfig.WIDTH,
            worldHeight = WorldConfig.HEIGHT,
            targetRect = RectBounds(0f, 0f, 400f, 600f),
            padding = 20f
        )
        val points = listOf(
            TrailPoint(Vec2(100f, 1500f), isJumpBreak = false),
            TrailPoint(Vec2(180f, 1200f), isJumpBreak = false),
            TrailPoint(Vec2(240f, 950f), isJumpBreak = false),
            // Portal warp exit -> must start a brand-new segment
            TrailPoint(Vec2(760f, 520f), isJumpBreak = true),
            TrailPoint(Vec2(800f, 340f), isJumpBreak = false)
        )
        val segments = proj.buildPathSegments(points)
        assertEquals(2, segments.size)
        assertEquals(3, segments[0].size)
        assertEquals(2, segments[1].size)
    }
}
