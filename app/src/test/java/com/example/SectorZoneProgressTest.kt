package com.example

import com.example.game.CampaignLevels
import com.example.game.GameMode
import com.example.game.GameState
import com.example.game.SectorZoneProgress
import org.junit.Assert.assertEquals
import org.junit.Test

class SectorZoneProgressTest {

    @Test
    fun mapsFifteenCampaignSectorsIntoThreeZonesOfFive() {
        val sec01 = SectorZoneProgress.from(1)
        assertEquals(1, sec01.zoneNumber)
        assertEquals(1, sec01.stepInZone)
        assertEquals("Z1 · 1/5", sec01.label)

        val sec05 = SectorZoneProgress.from(5)
        assertEquals(1, sec05.zoneNumber)
        assertEquals(5, sec05.stepInZone)
        assertEquals("Z1 · 5/5", sec05.label)

        val sec06 = SectorZoneProgress.from(6)
        assertEquals(2, sec06.zoneNumber)
        assertEquals(1, sec06.stepInZone)
        assertEquals("Z2 · 1/5", sec06.label)

        val sec10 = SectorZoneProgress.from(10)
        assertEquals(2, sec10.zoneNumber)
        assertEquals(5, sec10.stepInZone)
        assertEquals("Z2 · 5/5", sec10.label)

        val sec11 = SectorZoneProgress.from(11)
        assertEquals(3, sec11.zoneNumber)
        assertEquals(1, sec11.stepInZone)
        assertEquals("Z3 · 1/5", sec11.label)

        val sec15 = SectorZoneProgress.from(15)
        assertEquals(3, sec15.zoneNumber)
        assertEquals(5, sec15.stepInZone)
        assertEquals("Z3 · 5/5", sec15.label)
    }

    @Test
    fun gameStateExposesConsistentZoneInfoForCampaignAndInfinite() {
        val level12 = CampaignLevels.byId(12)
        val campaignState = GameState(mode = GameMode.CAMPAIGN, level = level12)
        assertEquals("Z3 · 2/5", campaignState.zoneInfo.label)
        assertEquals(2, campaignState.sectorBlockIndex)
        assertEquals(5, campaignState.sectorBlockSize)

        val infiniteState = GameState(mode = GameMode.INFINITE, infiniteStreak = 5)
        assertEquals("Z2 · 1/5", infiniteState.zoneInfo.label)
    }

    @Test
    fun clampsNonPositiveSectorNumbersToZoneOneStepOne() {
        assertEquals("Z1 · 1/5", SectorZoneProgress.from(0).label)
        assertEquals("Z1 · 1/5", SectorZoneProgress.from(-7).label)
    }
}
