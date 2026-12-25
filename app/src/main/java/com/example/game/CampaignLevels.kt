package com.example.game

import com.example.physics.BarrierWall
import com.example.physics.BodyType
import com.example.physics.CelestialBody
import com.example.physics.LevelDefinition
import com.example.physics.LevelDifficulty
import com.example.physics.OrbitParams
import com.example.physics.PortalPair
import com.example.physics.TargetOrb
import com.example.physics.Vec2
import kotlin.math.PI

/**
 * 15 handcrafted orbital campaign sectors with progressive mechanics:
 * single planet curve, binary wells, moving targets, reflective shields,
 * antimatter repulsors, black holes, paired wormhole portals, and orbiting binaries.
 */
object CampaignLevels {

    val all: List<LevelDefinition> = listOf(
        // Sector 01 — Single gentle planet teaching slingshot bend
        LevelDefinition(
            id = 1,
            code = "SEC-01",
            titleEs = "Órbita Inicial",
            titleEn = "First Arc",
            launchPosition = Vec2(240f, 1460f),
            target = TargetOrb(basePosition = Vec2(760f, 400f), radius = 44f),
            bodies = listOf(
                CelestialBody(
                    id = "p1",
                    position = Vec2(500f, 940f),
                    radius = 68f,
                    mass = 115f,
                    type = BodyType.PLANET,
                    accentHex = 0xFF38BDF8L
                )
            ),
            difficulty = LevelDifficulty.EASY
        ),

        // Sector 02 — Wider bend around a heavier golden world
        LevelDefinition(
            id = 2,
            code = "SEC-02",
            titleEs = "Pozo Ámbar",
            titleEn = "Amber Well",
            launchPosition = Vec2(500f, 1500f),
            target = TargetOrb(basePosition = Vec2(500f, 340f), radius = 42f),
            bodies = listOf(
                CelestialBody(
                    id = "p2a",
                    position = Vec2(500f, 910f),
                    radius = 84f,
                    mass = 185f,
                    type = BodyType.PLANET,
                    accentHex = 0xFFF59E0BL
                )
            ),
            difficulty = LevelDifficulty.EASY
        ),

        // Sector 03 — Binary twin planets forming an S-curve corridor
        LevelDefinition(
            id = 3,
            code = "SEC-03",
            titleEs = "Anomalía de Kepler",
            titleEn = "Kepler Anomaly",
            launchPosition = Vec2(190f, 1480f),
            target = TargetOrb(basePosition = Vec2(810f, 350f), radius = 40f),
            bodies = listOf(
                CelestialBody(
                    id = "p3a",
                    position = Vec2(330f, 1080f),
                    radius = 60f,
                    mass = 140f,
                    type = BodyType.PLANET,
                    accentHex = 0xFF22D3EEL
                ),
                CelestialBody(
                    id = "p3b",
                    position = Vec2(690f, 700f),
                    radius = 66f,
                    mass = 155f,
                    type = BodyType.PLANET,
                    accentHex = 0xFFFBBF24L
                )
            ),
            difficulty = LevelDifficulty.EASY
        ),

        // Sector 04 — First reflective energy shield + gravity bend
        LevelDefinition(
            id = 4,
            code = "SEC-04",
            titleEs = "Rebote Táctico",
            titleEn = "Vector Bank",
            launchPosition = Vec2(210f, 1460f),
            target = TargetOrb(basePosition = Vec2(240f, 360f), radius = 40f),
            bodies = listOf(
                CelestialBody(
                    id = "p4a",
                    position = Vec2(560f, 930f),
                    radius = 70f,
                    mass = 165f,
                    type = BodyType.PLANET,
                    accentHex = 0xFF38BDF8L
                )
            ),
            walls = listOf(
                BarrierWall(
                    id = "w4a",
                    start = Vec2(840f, 520f),
                    end = Vec2(840f, 1260f),
                    thickness = 16f,
                    reflective = true,
                    restitution = 0.90f
                ),
                BarrierWall(
                    id = "w4b",
                    start = Vec2(120f, 890f),
                    end = Vec2(360f, 890f),
                    thickness = 16f,
                    reflective = false
                )
            ),
            difficulty = LevelDifficulty.MEDIUM
        ),

        // Sector 05 — Moving orbital beacon target
        LevelDefinition(
            id = 5,
            code = "SEC-05",
            titleEs = "Blanco en Tránsito",
            titleEn = "Moving Lock",
            launchPosition = Vec2(500f, 1500f),
            target = TargetOrb(
                basePosition = Vec2(500f, 360f),
                radius = 40f,
                moveAxis = Vec2(1f, 0f),
                moveAmplitude = 230f,
                moveFrequencyHz = 0.24f
            ),
            bodies = listOf(
                CelestialBody(
                    id = "p5a",
                    position = Vec2(290f, 980f),
                    radius = 58f,
                    mass = 135f,
                    type = BodyType.PLANET,
                    accentHex = 0xFF22D3EEL
                ),
                CelestialBody(
                    id = "p5b",
                    position = Vec2(710f, 830f),
                    radius = 62f,
                    mass = 145f,
                    type = BodyType.PLANET,
                    accentHex = 0xFFF59E0BL
                )
            ),
            difficulty = LevelDifficulty.MEDIUM
        ),

        // Sector 06 — Introduction to exotic Repulsor core
        LevelDefinition(
            id = 6,
            code = "SEC-06",
            titleEs = "Nodo Repulsor",
            titleEn = "Repulse Field",
            launchPosition = Vec2(210f, 1480f),
            target = TargetOrb(basePosition = Vec2(790f, 360f), radius = 38f),
            bodies = listOf(
                CelestialBody(
                    id = "p6r",
                    position = Vec2(490f, 960f),
                    radius = 62f,
                    mass = 190f,
                    type = BodyType.REPULSOR,
                    accentHex = 0xFFA78BFAL
                ),
                CelestialBody(
                    id = "p6a",
                    position = Vec2(760f, 980f),
                    radius = 50f,
                    mass = 125f,
                    type = BodyType.PLANET,
                    accentHex = 0xFF38BDF8L
                )
            ),
            difficulty = LevelDifficulty.MEDIUM
        ),

        // Sector 07 — First Black Hole gravity well
        LevelDefinition(
            id = 7,
            code = "SEC-07",
            titleEs = "Horizonte de Sucesos",
            titleEn = "Event Horizon",
            launchPosition = Vec2(180f, 1460f),
            target = TargetOrb(basePosition = Vec2(820f, 340f), radius = 38f),
            bodies = listOf(
                CelestialBody(
                    id = "bh7",
                    position = Vec2(500f, 890f),
                    radius = 56f,
                    mass = 265f,
                    type = BodyType.BLACK_HOLE,
                    slingshotBonusRadius = 152f,
                    influenceRadius = 390f,
                    accentHex = 0xFFFB7185L
                )
            ),
            difficulty = LevelDifficulty.HARD
        ),

        // Sector 08 — Angled shield corridor + binary attraction
        LevelDefinition(
            id = 8,
            code = "SEC-08",
            titleEs = "Espejo Astral",
            titleEn = "Astral Mirror",
            launchPosition = Vec2(800f, 1480f),
            target = TargetOrb(
                basePosition = Vec2(320f, 340f),
                radius = 38f,
                moveAxis = Vec2(0f, 1f),
                moveAmplitude = 70f,
                moveFrequencyHz = 0.28f
            ),
            bodies = listOf(
                CelestialBody(
                    id = "p8a",
                    position = Vec2(470f, 1070f),
                    radius = 56f,
                    mass = 150f,
                    type = BodyType.PLANET,
                    accentHex = 0xFF38BDF8L
                ),
                CelestialBody(
                    id = "p8b",
                    position = Vec2(620f, 620f),
                    radius = 52f,
                    mass = 135f,
                    type = BodyType.PLANET,
                    accentHex = 0xFFF59E0BL
                )
            ),
            walls = listOf(
                BarrierWall(
                    id = "w8a",
                    start = Vec2(120f, 620f),
                    end = Vec2(210f, 1260f),
                    thickness = 16f,
                    reflective = true,
                    restitution = 0.92f
                ),
                BarrierWall(
                    id = "w8b",
                    start = Vec2(560f, 1300f),
                    end = Vec2(880f, 1140f),
                    thickness = 14f,
                    reflective = false
                )
            ),
            difficulty = LevelDifficulty.HARD
        ),

        // Sector 09 — Repulsor introduction (curve around antimatter push)
        LevelDefinition(
            id = 9,
            code = "SEC-09",
            titleEs = "Empuje Antimateria",
            titleEn = "Antimatter Push",
            launchPosition = Vec2(220f, 1490f),
            target = TargetOrb(basePosition = Vec2(790f, 340f), radius = 40f),
            bodies = listOf(
                CelestialBody(
                    id = "r9_intro",
                    position = Vec2(490f, 940f),
                    radius = 66f,
                    mass = 205f,
                    type = BodyType.REPULSOR,
                    slingshotBonusRadius = 160f,
                    accentHex = 0xFFF43F5EL
                )
            ),
            difficulty = LevelDifficulty.HARD
        ),

        // Sector 10 — Attractor + Repulsor S-curve bank shot
        LevelDefinition(
            id = 10,
            code = "SEC-10",
            titleEs = "Curva Dual",
            titleEn = "Dual Curve",
            launchPosition = Vec2(210f, 1500f),
            target = TargetOrb(basePosition = Vec2(790f, 330f), radius = 38f),
            bodies = listOf(
                CelestialBody(
                    id = "r10_rep",
                    position = Vec2(330f, 1090f),
                    radius = 56f,
                    mass = 190f,
                    type = BodyType.REPULSOR,
                    slingshotBonusRadius = 148f,
                    accentHex = 0xFFF43F5EL
                ),
                CelestialBody(
                    id = "p10_att",
                    position = Vec2(690f, 700f),
                    radius = 58f,
                    mass = 165f,
                    type = BodyType.PLANET,
                    accentHex = 0xFF38BDF8L
                )
            ),
            walls = listOf(
                BarrierWall(
                    id = "w10_bank",
                    start = Vec2(120f, 470f),
                    end = Vec2(120f, 920f),
                    thickness = 16f,
                    reflective = true,
                    restitution = 0.90f
                )
            ),
            difficulty = LevelDifficulty.HARD
        ),

        // Sector 11 — Single Wormhole Portal warp bypassing blocking planet
        LevelDefinition(
            id = 11,
            code = "SEC-11",
            titleEs = "Salto de Gusano",
            titleEn = "Wormhole Jump",
            launchPosition = Vec2(240f, 1500f),
            target = TargetOrb(basePosition = Vec2(760f, 320f), radius = 40f),
            bodies = listOf(
                CelestialBody(
                    id = "p11_block",
                    position = Vec2(500f, 910f),
                    radius = 90f,
                    mass = 175f,
                    type = BodyType.PLANET,
                    accentHex = 0xFFF59E0BL
                )
            ),
            walls = listOf(
                BarrierWall(
                    id = "w11_div",
                    start = Vec2(100f, 910f),
                    end = Vec2(360f, 910f),
                    thickness = 16f,
                    reflective = false
                )
            ),
            portals = listOf(
                PortalPair(
                    id = "wh11_a",
                    centerA = Vec2(270f, 1180f),
                    centerB = Vec2(680f, 640f),
                    radius = 48f,
                    exitMargin = 14f,
                    colorHex = 0xFF2DD4BFL,
                    secondaryHex = 0xFF38BDF8L,
                    glyphCount = 1
                )
            ),
            difficulty = LevelDifficulty.EXTREME
        ),

        // Sector 12 — Finale combining Attractor + Repulsor + Portal + high slingshot line
        LevelDefinition(
            id = 12,
            code = "SEC-12",
            titleEs = "Anomalía Cero",
            titleEn = "Zero Anomaly",
            launchPosition = Vec2(200f, 1520f),
            target = TargetOrb(
                basePosition = Vec2(760f, 290f),
                radius = 38f,
                moveAxis = Vec2(1f, 0f),
                moveAmplitude = 100f,
                moveFrequencyHz = 0.22f
            ),
            bodies = listOf(
                CelestialBody(
                    id = "p12_att",
                    position = Vec2(360f, 1160f),
                    radius = 52f,
                    mass = 145f,
                    type = BodyType.PLANET,
                    accentHex = 0xFF38BDF8L
                ),
                CelestialBody(
                    id = "r12_rep",
                    position = Vec2(560f, 820f),
                    radius = 54f,
                    mass = 195f,
                    type = BodyType.REPULSOR,
                    slingshotBonusRadius = 152f,
                    accentHex = 0xFFF43F5EL
                ),
                CelestialBody(
                    id = "p12_hi",
                    position = Vec2(780f, 690f),
                    radius = 46f,
                    mass = 130f,
                    type = BodyType.PLANET,
                    accentHex = 0xFFF59E0BL
                )
            ),
            portals = listOf(
                PortalPair(
                    id = "wh12_a",
                    centerA = Vec2(260f, 760f),
                    centerB = Vec2(540f, 490f),
                    radius = 46f,
                    exitMargin = 14f,
                    colorHex = 0xFF2DD4BFL,
                    secondaryHex = 0xFFA78BFAL,
                    glyphCount = 2
                )
            ),
            difficulty = LevelDifficulty.EXTREME
        ),

        // Sector 13 — Orbiting attractor gate (timing around moving gravity well)
        LevelDefinition(
            id = 13,
            code = "SEC-13",
            titleEs = "Puerta Orbital",
            titleEn = "Orbit Gate",
            launchPosition = Vec2(240f, 1500f),
            target = TargetOrb(basePosition = Vec2(760f, 320f), radius = 40f),
            bodies = listOf(
                CelestialBody(
                    id = "o13_gate",
                    position = Vec2(655f, 920f),
                    radius = 54f,
                    mass = 155f,
                    type = BodyType.PLANET,
                    accentHex = 0xFF38BDF8L,
                    orbit = OrbitParams(
                        pivot = Vec2(500f, 920f),
                        radius = 155f,
                        angularSpeedRad = 0.85f,
                        phaseRad = 0f
                    )
                )
            ),
            difficulty = LevelDifficulty.HARD
        ),

        // Sector 14 — True equal-mass binary orbiting pair revolving PI rad apart
        LevelDefinition(
            id = 14,
            code = "SEC-14",
            titleEs = "Par Binario",
            titleEn = "Binary Pair",
            launchPosition = Vec2(210f, 1500f),
            target = TargetOrb(basePosition = Vec2(790f, 320f), radius = 38f),
            bodies = listOf(
                CelestialBody(
                    id = "b14_a",
                    position = Vec2(650f, 920f),
                    radius = 48f,
                    mass = 135f,
                    type = BodyType.PLANET,
                    accentHex = 0xFF22D3EEL,
                    orbit = OrbitParams(
                        pivot = Vec2(500f, 920f),
                        radius = 150f,
                        angularSpeedRad = 0.92f,
                        phaseRad = 0f
                    )
                ),
                CelestialBody(
                    id = "b14_b",
                    position = Vec2(350f, 920f),
                    radius = 48f,
                    mass = 135f,
                    type = BodyType.PLANET,
                    accentHex = 0xFFF59E0BL,
                    orbit = OrbitParams(
                        pivot = Vec2(500f, 920f),
                        radius = 150f,
                        angularSpeedRad = 0.92f,
                        phaseRad = PI.toFloat()
                    )
                )
            ),
            difficulty = LevelDifficulty.EXTREME
        ),

        // Sector 15 — Grand Finale: binary orbiting pair + static repulsor + wormhole portal
        LevelDefinition(
            id = 15,
            code = "SEC-15",
            titleEs = "Gran Anomalía",
            titleEn = "Grand Finale",
            launchPosition = Vec2(190f, 1530f),
            target = TargetOrb(basePosition = Vec2(800f, 290f), radius = 38f),
            bodies = listOf(
                CelestialBody(
                    id = "b15_a",
                    position = Vec2(640f, 980f),
                    radius = 44f,
                    mass = 125f,
                    type = BodyType.PLANET,
                    accentHex = 0xFF22D3EEL,
                    orbit = OrbitParams(
                        pivot = Vec2(500f, 980f),
                        radius = 140f,
                        angularSpeedRad = 0.88f,
                        phaseRad = 0f
                    )
                ),
                CelestialBody(
                    id = "b15_b",
                    position = Vec2(360f, 980f),
                    radius = 44f,
                    mass = 125f,
                    type = BodyType.PLANET,
                    accentHex = 0xFFF59E0BL,
                    orbit = OrbitParams(
                        pivot = Vec2(500f, 980f),
                        radius = 140f,
                        angularSpeedRad = 0.88f,
                        phaseRad = PI.toFloat()
                    )
                ),
                CelestialBody(
                    id = "r15_static",
                    position = Vec2(740f, 620f),
                    radius = 48f,
                    mass = 185f,
                    type = BodyType.REPULSOR,
                    slingshotBonusRadius = 140f,
                    accentHex = 0xFFF43F5EL
                )
            ),
            portals = listOf(
                PortalPair(
                    id = "wh15_a",
                    centerA = Vec2(230f, 1080f),
                    centerB = Vec2(450f, 490f),
                    radius = 46f,
                    exitMargin = 14f,
                    colorHex = 0xFF2DD4BFL,
                    secondaryHex = 0xFF38BDF8L,
                    glyphCount = 1
                )
            ),
            difficulty = LevelDifficulty.EXTREME
        )
    )

    fun byId(id: Int): LevelDefinition = all.firstOrNull { it.id == id } ?: all.first()
}
