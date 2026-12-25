package com.example

import com.example.game.GamePreferences
import com.example.game.ProceduralLevelGenerator
import com.example.game.SeedCodec
import com.example.physics.WorldConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeedCodecAndGeneratorTest {

    @Test
    fun `seed codec round trips boundaries and mid values`() {
        val samples = intArrayOf(0, 1, 0x00FF10, 0x4F8A2C, 0xABCDEF, 0xFFFFFE, 0xFFFFFF)
        for (seed in samples) {
            val encoded = SeedCodec.encode(seed)
            assertTrue("Expected GRAV- prefix: $encoded", encoded.startsWith("GRAV-"))
            assertEquals(11, encoded.length)
            assertEquals(seed, SeedCodec.decode(encoded))
        }
        assertEquals("GRAV-000000", SeedCodec.encode(0))
        assertEquals("GRAV-FFFFFF", SeedCodec.encode(0xFFFFFF))
        assertEquals("GRAV-000001", SeedCodec.encode(0x01000001)) // masked to 24-bit
    }

    @Test
    fun `seed codec normalizes whitespace lowercase and missing prefix`() {
        assertEquals(0x4F8A2C, SeedCodec.decode("  grav-4f8a2c  "))
        assertEquals(0x4F8A2C, SeedCodec.decode("4f8a2c"))
        assertEquals(0x0000AB, SeedCodec.decode("\t0000ab\n"))
        assertEquals(0xABCDEF, SeedCodec.decode("GrAv-AbCdEf"))
    }

    @Test
    fun `seed codec rejects invalid inputs cleanly`() {
        val invalid = listOf("", "   ", "GRAV-", "12345", "1234567", "GRAV-12345G", "SEED-4F8A2C", "4F 8A 2C", "-00001")
        for (bad in invalid) {
            assertNull("Expected null for invalid seed: '$bad'", SeedCodec.decode(bad))
        }
    }

    @Test
    fun `per-seed score parser handles corrupt tokens and enforces 50 entry cap`() {
        val parsed = GamePreferences.parseSeedScores("BAD;00000A:1200;ZZZZZZ:500;00000B:-5;00000C:900;00000A:1500")
        assertEquals(2, parsed.size)
        assertEquals(900, parsed["00000C"])
        assertEquals(1500, parsed["00000A"])

        val many = LinkedHashMap<String, Int>()
        for (i in 0 until 65) {
            many[SeedCodec.toHex(i)] = i * 10
        }
        val capped = GamePreferences.parseSeedScores(GamePreferences.serializeSeedScores(many))
        assertEquals(GamePreferences.MAX_SEED_ENTRIES, capped.size)
        assertNull(capped[SeedCodec.toHex(0)])
        assertEquals(640, capped[SeedCodec.toHex(64)])
    }

    @Test
    fun `procedural generator is strictly deterministic for identical seed`() {
        val seed = 0x4F8A2C
        val a = ProceduralLevelGenerator.generate(sectorNumber = 4, seed = seed)
        val b = ProceduralLevelGenerator.generate(sectorNumber = 4, seed = seed)
        assertEquals(a, b)

        val waveSeed = SeedCodec.deriveWaveSeed(seed, 2)
        assertEquals(waveSeed, SeedCodec.deriveWaveSeed(seed, 2))
        assertEquals(
            ProceduralLevelGenerator.generate(sectorNumber = 2, seed = waveSeed),
            ProceduralLevelGenerator.generate(sectorNumber = 2, seed = waveSeed)
        )
    }

    @Test
    fun `generator satisfies playability and bounds invariants across 200 seeds`() {
        for (i in 0 until 200) {
            val seed = SeedCodec.mask24Bit(i * 83917 + 0x1357)
            val sector = (i % 12) + 1
            val level = ProceduralLevelGenerator.generate(sectorNumber = sector, seed = seed)

            assertTrue("Seed ${SeedCodec.encode(seed)} sector $sector invalid", ProceduralLevelGenerator.isGeometricallyValid(level))
            assertTrue(level.launchPosition.x in 0f..WorldConfig.WIDTH)
            assertTrue(level.launchPosition.y in 0f..WorldConfig.HEIGHT)
            assertTrue(level.target.basePosition.x in 0f..WorldConfig.WIDTH)
            assertTrue(level.target.basePosition.y in 0f..WorldConfig.HEIGHT)
            assertTrue(level.bodies.isNotEmpty())

            for (body in level.bodies) {
                assertTrue(body.mass.isFinite() && body.mass > 0f)
                assertTrue(body.radius.isFinite() && body.radius > 0f)
                assertTrue(body.position.x in 0f..WorldConfig.WIDTH)
                assertTrue(body.position.y in 0f..WorldConfig.HEIGHT)
                assertTrue(body.position.distanceTo(level.launchPosition) >= body.radius + 170f)
                assertTrue(body.position.distanceTo(level.target.basePosition) >= body.radius + level.target.radius + 130f)
            }
        }
    }
}
