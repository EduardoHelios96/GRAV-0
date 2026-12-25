package com.example.engine

import com.example.physics.BodyType
import com.example.physics.CelestialBody
import com.example.physics.GravityPhysicsEngine
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight, allocation-conscious particle element.
 */
data class FxParticle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float,
    val colorHex: Long,
    val life: Float,
    val maxLife: Float,
    val drag: Float = 2.4f,
    val affectedByGravity: Boolean = false,
    val isSpark: Boolean = false
) {
    val alpha: Float get() = (life / maxLife).coerceIn(0f, 1f)
}

/**
 * Expanding translucent shockwave ring for impacts, grazes, and ricochets.
 */
data class ShockwaveRing(
    val x: Float,
    val y: Float,
    val radius: Float,
    val maxRadius: Float,
    val colorHex: Long,
    val life: Float,
    val maxLife: Float,
    val strokeWidth: Float = 4.5f
) {
    val alpha: Float get() = (life / maxLife).coerceIn(0f, 1f)
}

/**
 * Radial screen-blended flash burst emitted at impact epicenter.
 */
data class ImpactFlash(
    val x: Float,
    val y: Float,
    val radius: Float,
    val maxRadius: Float,
    val colorHex: Long,
    val life: Float,
    val maxLife: Float
) {
    val alpha: Float get() = (life / maxLife).coerceIn(0f, 1f)
}

/**
 * Ambient micro-dust pulled toward celestial gravity wells to visualize attraction fields.
 */
data class GravityDust(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float,
    val colorHex: Long,
    val life: Float,
    val maxLife: Float
) {
    val alpha: Float
        get() {
            val t = (life / maxLife).coerceIn(0f, 1f)
            // Smooth fade-in and fade-out bell curve
            return (sin(t * PI).toFloat() * 0.65f).coerceIn(0f, 0.7f)
        }
}

data class FloatingCallout(
    val text: String,
    val x: Float,
    val y: Float,
    val colorHex: Long,
    val life: Float,
    val maxLife: Float = 1.0f
) {
    val alpha: Float get() = (life / maxLife).coerceIn(0f, 1f)
}

/**
 * Immutable visual snapshot consumed by [GameCanvas] each frame.
 */
data class ParticleSnapshot(
    val particles: List<FxParticle> = emptyList(),
    val shockwaves: List<ShockwaveRing> = emptyList(),
    val flashes: List<ImpactFlash> = emptyList(),
    val dust: List<GravityDust> = emptyList(),
    val callouts: List<FloatingCallout> = emptyList()
)

/**
 * Pure Kotlin procedural effects engine (no Android UI dependencies).
 * Uses internal reusable buffers and hard caps to keep GC pauses zero at 120 FPS.
 */
class ParticleSystem(
    private val maxParticles: Int = 180,
    private val maxDust: Int = 46,
    private val random: Random = Random(0x68A70)
) {
    private val particles = ArrayList<FxParticle>(maxParticles)
    private val shockwaves = ArrayList<ShockwaveRing>(16)
    private val flashes = ArrayList<ImpactFlash>(8)
    private val dust = ArrayList<GravityDust>(maxDust)
    private val callouts = ArrayList<FloatingCallout>(10)
    private var dustSpawnAccumulator = 0f

    fun clear() {
        particles.clear()
        shockwaves.clear()
        flashes.clear()
        dust.clear()
        callouts.clear()
        dustSpawnAccumulator = 0f
    }

    fun seedAmbientDust(bodies: List<CelestialBody>) {
        dust.clear()
        if (bodies.isEmpty()) return
        repeat(min(maxDust, bodies.size * 12)) {
            spawnSingleDust(bodies)?.let { dust.add(it) }
        }
    }

    fun emitLaunchBurst(origin: Vec2) {
        addShockwave(origin.x, origin.y, 16f, 108f, COLOR_CYAN, 0.30f, 4.2f)
        addFlash(origin.x, origin.y, 14f, 82f, COLOR_CYAN, 0.16f)
        emitRadial(
            origin = origin,
            count = 14,
            colorHex = COLOR_CYAN,
            minSpeed = 95f,
            maxSpeed = 290f,
            minLife = 0.24f,
            maxLife = 0.48f,
            minRadius = 2.8f,
            maxRadius = 5.6f,
            isSpark = true
        )
    }

    fun emitTrailWake(position: Vec2, velocity: Vec2) {
        if (particles.size >= maxParticles - 24) return
        val speed = velocity.length()
        if (speed < 120f) return
        val inv = 1f / speed
        val nx = -velocity.x * inv
        val ny = -velocity.y * inv
        val spread = (random.nextFloat() - 0.5f) * 90f
        val px = -ny * spread
        val py = nx * spread
        addParticle(
            FxParticle(
                x = position.x + (random.nextFloat() - 0.5f) * 6f,
                y = position.y + (random.nextFloat() - 0.5f) * 6f,
                vx = nx * (35f + random.nextFloat() * 55f) + px,
                vy = ny * (35f + random.nextFloat() * 55f) + py,
                radius = 2.2f + random.nextFloat() * 2.8f,
                colorHex = if (random.nextFloat() < 0.72f) COLOR_CYAN else COLOR_TURQUOISE,
                life = 0.28f + random.nextFloat() * 0.20f,
                maxLife = 0.48f,
                drag = 3.2f
            )
        )
    }

    fun emitOrbitalGraze(origin: Vec2, body: CelestialBody, calloutText: String) {
        addShockwave(body.position.x, body.position.y, body.radius, body.slingshotBonusRadius * 1.24f, COLOR_AMBER, 0.46f, 5f)
        addFlash(origin.x, origin.y, 12f, 92f, COLOR_GOLD, 0.22f)
        emitRadial(
            origin = origin,
            count = 18,
            colorHex = COLOR_AMBER,
            minSpeed = 120f,
            maxSpeed = 340f,
            minLife = 0.34f,
            maxLife = 0.72f,
            minRadius = 2.6f,
            maxRadius = 6.0f,
            affectedByGravity = true,
            isSpark = true
        )
        addCallout(calloutText, origin.x, origin.y - 42f, COLOR_GOLD, 1.05f)
    }

    fun emitRicochet(origin: Vec2, calloutText: String) {
        addShockwave(origin.x, origin.y, 12f, 126f, COLOR_CYAN, 0.38f, 4.8f)
        addFlash(origin.x, origin.y, 14f, 95f, COLOR_CYAN, 0.18f)
        emitRadial(
            origin = origin,
            count = 16,
            colorHex = COLOR_TURQUOISE,
            minSpeed = 140f,
            maxSpeed = 360f,
            minLife = 0.28f,
            maxLife = 0.56f,
            minRadius = 2.6f,
            maxRadius = 5.4f,
            isSpark = true
        )
        addCallout(calloutText, origin.x, origin.y - 36f, COLOR_CYAN, 0.95f)
    }

    /**
     * Signature target hit burst: dual concentric shockwaves, bright BlendMode.Screen flash,
     * and 38 gold/emerald/cyan particles that disperse and decelerate smoothly.
     */
    fun emitTargetHitBurst(origin: Vec2) {
        addFlash(origin.x, origin.y, 26f, 240f, COLOR_GOLD, 0.34f)
        addFlash(origin.x, origin.y, 16f, 150f, COLOR_EMERALD, 0.26f)
        addShockwave(origin.x, origin.y, 22f, 265f, COLOR_EMERALD, 0.72f, 6.5f)
        addShockwave(origin.x, origin.y, 12f, 190f, COLOR_GOLD, 0.54f, 4.5f)
        addShockwave(origin.x, origin.y, 10f, 120f, COLOR_CYAN, 0.38f, 3.2f)

        emitRadial(
            origin = origin,
            count = 22,
            colorHex = COLOR_GOLD,
            minSpeed = 150f,
            maxSpeed = 520f,
            minLife = 0.45f,
            maxLife = 0.95f,
            minRadius = 3.5f,
            maxRadius = 7.4f,
            drag = 2.8f,
            isSpark = true
        )
        emitRadial(
            origin = origin,
            count = 16,
            colorHex = COLOR_EMERALD,
            minSpeed = 110f,
            maxSpeed = 400f,
            minLife = 0.42f,
            maxLife = 0.85f,
            minRadius = 3.0f,
            maxRadius = 6.2f,
            drag = 2.4f,
            isSpark = false
        )
    }

    fun emitCrashBurst(origin: Vec2, isBlackHole: Boolean) {
        val primary = if (isBlackHole) COLOR_CORAL else COLOR_AMBER
        val secondary = if (isBlackHole) COLOR_GOLD else COLOR_CORAL
        addFlash(origin.x, origin.y, 18f, 165f, primary, 0.28f)
        addShockwave(origin.x, origin.y, 14f, 175f, primary, 0.48f, 5.2f)
        addShockwave(origin.x, origin.y, 8f, 105f, secondary, 0.32f, 3.0f)
        emitRadial(
            origin = origin,
            count = 24,
            colorHex = primary,
            minSpeed = 110f,
            maxSpeed = 390f,
            minLife = 0.32f,
            maxLife = 0.72f,
            minRadius = 3.0f,
            maxRadius = 6.5f,
            drag = if (isBlackHole) 1.5f else 2.6f,
            isSpark = true
        )
        emitRadial(
            origin = origin,
            count = 10,
            colorHex = secondary,
            minSpeed = 80f,
            maxSpeed = 240f,
            minLife = 0.30f,
            maxLife = 0.58f,
            minRadius = 2.4f,
            maxRadius = 5.0f
        )
    }

    /**
     * Advances particles, shockwaves, flashes, callouts, and ambient gravitational dust.
     * Safe to invoke during hitstop so explosions keep glowing while physics pauses!
     */
    fun step(dt: Float, bodies: List<CelestialBody>) {
        if (dt <= 0f) return
        val safeDt = dt.coerceAtMost(0.05f)

        // Update particles
        var i = particles.size - 1
        while (i >= 0) {
            val p = particles[i]
            val nextLife = p.life - safeDt
            if (nextLife <= 0f) {
                particles.removeAt(i)
            } else {
                var nvx = p.vx
                var nvy = p.vy
                if (p.affectedByGravity && bodies.isNotEmpty()) {
                    val (acc, _) = GravityPhysicsEngine.computeGravity(Vec2(p.x, p.y), bodies)
                    nvx += acc.x * 0.25f * safeDt
                    nvy += acc.y * 0.25f * safeDt
                }
                val damp = (1f - p.drag * safeDt).coerceIn(0.4f, 1f)
                nvx *= damp
                nvy *= damp
                particles[i] = p.copy(
                    x = p.x + nvx * safeDt,
                    y = p.y + nvy * safeDt,
                    vx = nvx,
                    vy = nvy,
                    life = nextLife
                )
            }
            i--
        }

        // Update shockwave rings with snappy ease-out expansion
        var s = shockwaves.size - 1
        while (s >= 0) {
            val w = shockwaves[s]
            val nextLife = w.life - safeDt
            if (nextLife <= 0f) {
                shockwaves.removeAt(s)
            } else {
                val factor = (safeDt * 8.2f).coerceIn(0f, 1f)
                val nextRadius = (w.radius + (w.maxRadius - w.radius) * factor).coerceAtMost(w.maxRadius)
                shockwaves[s] = w.copy(radius = nextRadius, life = nextLife)
            }
            s--
        }

        // Update BlendMode.Screen flashes
        var f = flashes.size - 1
        while (f >= 0) {
            val fl = flashes[f]
            val nextLife = fl.life - safeDt
            if (nextLife <= 0f) {
                flashes.removeAt(f)
            } else {
                val progress = 1f - (nextLife / fl.maxLife)
                val eased = fl.radius + (fl.maxRadius - fl.radius) * (progress * 0.55f + safeDt * 6f).coerceIn(0f, 1f)
                flashes[f] = fl.copy(radius = eased.coerceAtMost(fl.maxRadius), life = nextLife)
            }
            f--
        }

        // Update floating text callouts
        var c = callouts.size - 1
        while (c >= 0) {
            val ca = callouts[c]
            val nextLife = ca.life - safeDt
            if (nextLife <= 0f) {
                callouts.removeAt(c)
            } else {
                callouts[c] = ca.copy(y = ca.y - 72f * safeDt, life = nextLife)
            }
            c--
        }

        // Update ambient gravitational dust orbiting/falling toward bodies
        if (bodies.isNotEmpty()) {
            var d = dust.size - 1
            while (d >= 0) {
                val item = dust[d]
                val nextLife = item.life - safeDt
                val insideBody = bodies.any { b ->
                    val dx = item.x - b.position.x
                    val dy = item.y - b.position.y
                    dx * dx + dy * dy < (b.radius * 0.92f) * (b.radius * 0.92f)
                }
                if (nextLife <= 0f || insideBody) {
                    dust.removeAt(d)
                } else {
                    val (acc, _) = GravityPhysicsEngine.computeGravity(Vec2(item.x, item.y), bodies)
                    val pullScale = 0.085f
                    val nvx = (item.vx + acc.x * pullScale * safeDt).coerceIn(-180f, 180f)
                    val nvy = (item.vy + acc.y * pullScale * safeDt).coerceIn(-180f, 180f)
                    dust[d] = item.copy(
                        x = item.x + nvx * safeDt,
                        y = item.y + nvy * safeDt,
                        vx = nvx,
                        vy = nvy,
                        life = nextLife
                    )
                }
                d--
            }

            dustSpawnAccumulator += safeDt
            if (dustSpawnAccumulator >= 0.07f && dust.size < maxDust) {
                dustSpawnAccumulator = 0f
                spawnSingleDust(bodies)?.let { dust.add(it) }
            }
        }
    }

    fun snapshot(): ParticleSnapshot = ParticleSnapshot(
        particles = particles.toList(),
        shockwaves = shockwaves.toList(),
        flashes = flashes.toList(),
        dust = dust.toList(),
        callouts = callouts.toList()
    )

    private fun spawnSingleDust(bodies: List<CelestialBody>): GravityDust? {
        if (bodies.isEmpty()) return null
        val host = bodies[random.nextInt(bodies.size)]
        val angle = random.nextFloat() * (2f * PI).toFloat()
        val spawnDist = host.radius * 1.45f + random.nextFloat() * host.influenceRadius * 0.65f
        val x = (host.position.x + cos(angle) * spawnDist).coerceIn(20f, WorldConfig.WIDTH - 20f)
        val y = (host.position.y + sin(angle) * spawnDist).coerceIn(20f, WorldConfig.HEIGHT - 20f)
        val speed = if (host.type == BodyType.REPULSOR) 28f else 18f
        val radialSign = if (host.type == BodyType.REPULSOR) 1f else -1f
        val life = 1.6f + random.nextFloat() * 1.8f
        return GravityDust(
            x = x,
            y = y,
            vx = cos(angle) * speed * radialSign + (-sin(angle) * 20f),
            vy = sin(angle) * speed * radialSign + (cos(angle) * 20f),
            radius = 1.8f + random.nextFloat() * 2.4f,
            colorHex = host.accentHex,
            life = life,
            maxLife = life
        )
    }

    private fun emitRadial(
        origin: Vec2,
        count: Int,
        colorHex: Long,
        minSpeed: Float,
        maxSpeed: Float,
        minLife: Float,
        maxLife: Float,
        minRadius: Float,
        maxRadius: Float,
        drag: Float = 2.4f,
        affectedByGravity: Boolean = false,
        isSpark: Boolean = false
    ) {
        repeat(count) {
            val angle = random.nextFloat() * (2f * PI).toFloat()
            val speed = minSpeed + random.nextFloat() * (maxSpeed - minSpeed)
            val life = minLife + random.nextFloat() * (maxLife - minLife)
            val radius = minRadius + random.nextFloat() * (maxRadius - minRadius)
            addParticle(
                FxParticle(
                    x = origin.x,
                    y = origin.y,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    radius = radius,
                    colorHex = colorHex,
                    life = life,
                    maxLife = life,
                    drag = drag,
                    affectedByGravity = affectedByGravity,
                    isSpark = isSpark
                )
            )
        }
    }

    private fun addParticle(p: FxParticle) {
        if (particles.size >= maxParticles) {
            particles.removeAt(0)
        }
        particles.add(p)
    }

    private fun addShockwave(
        x: Float,
        y: Float,
        startRadius: Float,
        maxRadius: Float,
        colorHex: Long,
        life: Float,
        strokeWidth: Float
    ) {
        if (shockwaves.size >= 16) shockwaves.removeAt(0)
        shockwaves.add(
            ShockwaveRing(
                x = x,
                y = y,
                radius = startRadius,
                maxRadius = maxRadius,
                colorHex = colorHex,
                life = life,
                maxLife = life,
                strokeWidth = strokeWidth
            )
        )
    }

    private fun addFlash(
        x: Float,
        y: Float,
        startRadius: Float,
        maxRadius: Float,
        colorHex: Long,
        life: Float
    ) {
        if (flashes.size >= 8) flashes.removeAt(0)
        flashes.add(
            ImpactFlash(
                x = x,
                y = y,
                radius = startRadius,
                maxRadius = maxRadius,
                colorHex = colorHex,
                life = life,
                maxLife = life
            )
        )
    }

    private fun addCallout(text: String, x: Float, y: Float, colorHex: Long, life: Float) {
        if (callouts.size >= 10) callouts.removeAt(0)
        callouts.add(
            FloatingCallout(text = text, x = x, y = y, colorHex = colorHex, life = life, maxLife = life)
        )
    }

    companion object {
        const val COLOR_CYAN = 0xFF22D3EEL
        const val COLOR_TURQUOISE = 0xFF2DD4BFL
        const val COLOR_GOLD = 0xFFFBBF24L
        const val COLOR_AMBER = 0xFFF59E0BL
        const val COLOR_EMERALD = 0xFF34D399L
        const val COLOR_CORAL = 0xFFFB7185L
    }
}

/**
 * Cached spacetime curvature grid deformed proportionally by gravitational bodies
 * (F ~ m / (r^2 + eps^2)). Precomputed once per level/resize so 120 FPS rendering
 * performs zero trigonometry or allocations per frame.
 */
data class SpacetimeGrid(
    val cols: Int,
    val rows: Int,
    val vertices: List<Vec2>
) {
    fun at(col: Int, row: Int): Vec2 = vertices[row * cols + col]

    companion object {
        fun build(
            bodies: List<CelestialBody>,
            cols: Int = 11,
            rows: Int = 19
        ): SpacetimeGrid {
            val out = ArrayList<Vec2>(cols * rows)
            for (r in 0 until rows) {
                val baseY = (r.toFloat() / (rows - 1)) * WorldConfig.HEIGHT
                for (c in 0 until cols) {
                    val baseX = (c.toFloat() / (cols - 1)) * WorldConfig.WIDTH
                    var dispX = 0f
                    var dispY = 0f

                    // Keep perimeter locked cleanly to the world border
                    val isEdge = c == 0 || c == cols - 1 || r == 0 || r == rows - 1
                    if (!isEdge) {
                        for (body in bodies) {
                            val dx = body.position.x - baseX
                            val dy = body.position.y - baseY
                            val distSq = dx * dx + dy * dy
                            val softening = 140f * 140f
                            val dist = kotlin.math.sqrt(distSq + 1f)
                            val pull = ((body.mass * 24_000f) / (distSq + softening)).coerceAtMost(48f)
                            val sign = if (body.type == BodyType.REPULSOR) -0.95f else 1f
                            dispX += (dx / dist) * pull * sign
                            dispY += (dy / dist) * pull * sign
                        }
                    }

                    out.add(
                        Vec2(
                            x = (baseX + dispX).coerceIn(0f, WorldConfig.WIDTH),
                            y = (baseY + dispY).coerceIn(0f, WorldConfig.HEIGHT)
                        )
                    )
                }
            }
            return SpacetimeGrid(cols = cols, rows = rows, vertices = out)
        }
    }
}
