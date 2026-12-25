package com.example

import com.example.engine.ParticleSystem
import com.example.engine.SpacetimeGrid
import com.example.game.CampaignLevels
import com.example.physics.BodyType
import com.example.physics.CelestialBody
import com.example.physics.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParticleSystemTest {

    @Test
    fun `target hit burst emits dual flashes, concentric shockwaves, and 38 particles`() {
        val fx = ParticleSystem()
        fx.emitTargetHitBurst(Vec2(500f, 400f))
        val snap = fx.snapshot()
        assertEquals(2, snap.flashes.size)
        assertEquals(3, snap.shockwaves.size)
        assertEquals(38, snap.particles.size)
    }

    @Test
    fun `particles decay cleanly and leave no NaN after stepping`() {
        val fx = ParticleSystem()
        val bodies = CampaignLevels.byId(7).bodies
        fx.seedAmbientDust(bodies)
        fx.emitTargetHitBurst(Vec2(500f, 400f))

        repeat(90) {
            fx.step(0.016f, bodies)
        }
        val after = fx.snapshot()
        assertTrue("Expected particles to finish decaying after ~1.44s", after.particles.isEmpty())
        assertTrue("Expected flashes to finish decaying", after.flashes.isEmpty())
        assertTrue("Expected shockwaves to finish decaying", after.shockwaves.isEmpty())
        for (d in after.dust) {
            assertTrue(d.x.isFinite() && d.y.isFinite())
        }
    }

    @Test
    fun `spacetime grid curves inward around planet and outward around repulsor`() {
        val planet = CelestialBody("p", Vec2(500f, 900f), radius = 60f, mass = 200f, type = BodyType.PLANET)
        val gridIn = SpacetimeGrid.build(listOf(planet), cols = 11, rows = 19)
        val baseX = (4f / 10f) * 1000f // col 4 is left of center (x = 400)
        assertTrue("Planet should pull grid vertex inward toward x=500", gridIn.at(4, 9).x > baseX)

        val repulsor = planet.copy(type = BodyType.REPULSOR)
        val gridOut = SpacetimeGrid.build(listOf(repulsor), cols = 11, rows = 19)
        assertTrue("Repulsor should push grid vertex outward away from x=500", gridOut.at(4, 9).x < baseX)
    }
}
