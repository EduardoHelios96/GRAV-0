package com.example

import com.example.engine.CustomBodyKind
import com.example.engine.CustomBodySpec
import com.example.engine.CustomDraftEntry
import com.example.engine.CustomLevelSpec
import com.example.engine.CustomPortalSpec
import com.example.engine.CustomValidationError
import com.example.engine.LevelCodeCodec
import com.example.engine.LevelDecodeError
import com.example.engine.LevelDecodeResult
import com.example.engine.MedalEvalInput
import com.example.engine.MedalsHelper
import com.example.engine.SizePreset
import com.example.engine.SkillMedal
import com.example.engine.TrailStyle
import com.example.engine.validateCustomLevel
import com.example.game.GameState
import com.example.physics.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class V120FeaturesTest {

    @Test
    fun codec_roundTripsZeroBodyLevel() {
        val spec = CustomLevelSpec(
            launcher = Vec2(500f, 1504f),
            target = Vec2(500f, 304f),
            targetRadius = 40f,
            bodies = emptyList(),
            portalPair = null
        )
        assertNull(validateCustomLevel(spec))
        val encoded = LevelCodeCodec.encode(spec)
        assertTrue(encoded.startsWith(LevelCodeCodec.PREFIX))

        val decoded = LevelCodeCodec.decode(encoded)
        assertTrue(decoded is LevelDecodeResult.Success)
        val result = decoded as LevelDecodeResult.Success
        assertEquals(spec.quantized(), result.spec)
        assertEquals(encoded, result.normalizedCode)
    }

    @Test
    fun codec_roundTripsMaxFourMixedBodiesAndPortalPair() {
        val spec = CustomLevelSpec(
            launcher = Vec2(500f, 1544f),
            target = Vec2(500f, 240f),
            targetRadius = 36f,
            bodies = listOf(
                CustomBodySpec(CustomBodyKind.ATTRACTOR, SizePreset.S, Vec2(260f, 1120f)),
                CustomBodySpec(CustomBodyKind.REPULSOR, SizePreset.M, Vec2(740f, 1120f)),
                CustomBodySpec(CustomBodyKind.ATTRACTOR, SizePreset.L, Vec2(300f, 640f)),
                CustomBodySpec(CustomBodyKind.REPULSOR, SizePreset.S, Vec2(760f, 520f))
            ),
            portalPair = CustomPortalSpec(
                centerA = Vec2(160f, 880f),
                centerB = Vec2(820f, 880f)
            )
        )
        assertNull(validateCustomLevel(spec))
        val encoded = LevelCodeCodec.encode(spec)
        val decoded = LevelCodeCodec.decode(encoded)
        assertTrue("Expected success but got $decoded", decoded is LevelDecodeResult.Success)
        val result = decoded as LevelDecodeResult.Success
        assertEquals(4, result.spec.bodies.size)
        assertNotNull(result.spec.portalPair)
        assertEquals(spec.quantized(), result.spec)
    }

    @Test
    fun codec_quantizationDriftWithinHalfStep() {
        val unaligned = CustomLevelSpec(
            launcher = Vec2(501.9f, 1507.5f),
            target = Vec2(498.2f, 300.1f),
            targetRadius = 44f,
            bodies = listOf(
                CustomBodySpec(CustomBodyKind.ATTRACTOR, SizePreset.M, Vec2(361.4f, 923.8f))
            )
        )
        val q = unaligned.quantized()
        assertTrue(abs(q.launcher.x - unaligned.launcher.x) <= CustomLevelSpec.QUANT_STEP_X * 0.5f + 0.01f)
        assertTrue(abs(q.launcher.y - unaligned.launcher.y) <= CustomLevelSpec.QUANT_STEP_Y * 0.5f + 0.01f)
        assertTrue(abs(q.target.x - unaligned.target.x) <= CustomLevelSpec.QUANT_STEP_X * 0.5f + 0.01f)
        assertTrue(abs(q.target.y - unaligned.target.y) <= CustomLevelSpec.QUANT_STEP_Y * 0.5f + 0.01f)
        assertTrue(abs(q.bodies[0].position.x - unaligned.bodies[0].position.x) <= CustomLevelSpec.QUANT_STEP_X * 0.5f + 0.01f)
        assertTrue(abs(q.bodies[0].position.y - unaligned.bodies[0].position.y) <= CustomLevelSpec.QUANT_STEP_Y * 0.5f + 0.01f)
    }

    @Test
    fun codec_prefixCaseInsensitiveAndTrimmed_payloadCaseSensitive() {
        val code = LevelCodeCodec.encode(CustomLevelSpec.defaultStarter())
        val payload = code.removePrefix(LevelCodeCodec.PREFIX)
        val lowerPrefix = "  g0l-$payload  "

        val ok = LevelCodeCodec.decode(lowerPrefix)
        assertTrue(ok is LevelDecodeResult.Success)
        assertEquals(code, (ok as LevelDecodeResult.Success).normalizedCode)

        // Flip case of first alpha character in payload -> must fail checksum or version
        val alphaIdx = payload.indexOfFirst { it.isLetter() }
        assertTrue(alphaIdx >= 0)
        val flipped = payload.toCharArray().apply {
            this[alphaIdx] = if (this[alphaIdx].isUpperCase()) {
                this[alphaIdx].lowercaseChar()
            } else {
                this[alphaIdx].uppercaseChar()
            }
        }.concatToString()
        val fail = LevelCodeCodec.decode(LevelCodeCodec.PREFIX + flipped)
        assertTrue(fail is LevelDecodeResult.Failure)
    }

    @Test
    fun codec_rejectsInvalidInputsCorruptCrcWrongVersionAndTruncated() {
        assertEquals(
            LevelDecodeError.EMPTY,
            (LevelCodeCodec.decode("   ") as LevelDecodeResult.Failure).error
        )
        assertEquals(
            LevelDecodeError.INVALID_PREFIX,
            (LevelCodeCodec.decode("GRAV-4F8A2C") as LevelDecodeResult.Failure).error
        )
        assertEquals(
            LevelDecodeError.INVALID_BASE64,
            (LevelCodeCodec.decode("G0L-***===") as LevelDecodeResult.Failure).error
        )
        assertEquals(
            LevelDecodeError.TRUNCATED,
            (LevelCodeCodec.decode("G0L-AAAA") as LevelDecodeResult.Failure).error
        )

        // Flip a byte in a valid packet (CRC mismatch)
        val rawValid = LevelCodeCodec.base64UrlDecode(
            LevelCodeCodec.encode(CustomLevelSpec.defaultStarter()).removePrefix(LevelCodeCodec.PREFIX)
        )!!
        rawValid[rawValid.lastIndex] = (rawValid[rawValid.lastIndex].toInt() xor 0xFF).toByte()
        val badCrcCode = LevelCodeCodec.PREFIX + LevelCodeCodec.base64UrlEncode(rawValid)
        assertEquals(
            LevelDecodeError.BAD_CHECKSUM,
            (LevelCodeCodec.decode(badCrcCode) as LevelDecodeResult.Failure).error
        )

        // Wrong version with recomputed CRC
        val wrongVer = rawValid.copyOf()
        wrongVer[0] = 9.toByte()
        wrongVer[wrongVer.lastIndex] = LevelCodeCodec.crc8(wrongVer, 0, wrongVer.size - 1).toByte()
        val wrongVerCode = LevelCodeCodec.PREFIX + LevelCodeCodec.base64UrlEncode(wrongVer)
        assertEquals(
            LevelDecodeError.UNSUPPORTED_VERSION,
            (LevelCodeCodec.decode(wrongVerCode) as LevelDecodeResult.Failure).error
        )
    }

    @Test
    fun codec_rejectsOverlappingGeometryInPacket() {
        val overlapping = CustomLevelSpec(
            launcher = Vec2(500f, 1504f),
            target = Vec2(500f, 304f),
            targetRadius = 44f,
            bodies = listOf(
                CustomBodySpec(CustomBodyKind.ATTRACTOR, SizePreset.M, Vec2(500f, 1480f))
            )
        )
        val encoded = LevelCodeCodec.encode(overlapping)
        val decoded = LevelCodeCodec.decode(encoded)
        assertTrue(decoded is LevelDecodeResult.Failure)
        val failure = decoded as LevelDecodeResult.Failure
        assertEquals(LevelDecodeError.INVALID_GEOMETRY, failure.error)
        assertEquals(CustomValidationError.BODY_OVERLAP_LAUNCHER, failure.validationError)
    }

    @Test
    fun draftsCompact_capsAtFiveAndSkipsCorruptEntries() {
        val validCode = LevelCodeCodec.encode(CustomLevelSpec.defaultStarter())
        val many = (1..7).map { id ->
            CustomDraftEntry(id = id, code = validCode, isVerified = id % 2 == 0)
        }
        val serialized = LevelCodeCodec.serializeDraftsCompact(many)
        val parsed = LevelCodeCodec.parseDraftsCompact(serialized)
        assertEquals(LevelCodeCodec.MAX_SAVED_DRAFTS, parsed.size)
        assertEquals(listOf(1, 2, 3, 4, 5), parsed.map { it.id })
        assertTrue(parsed[1].isVerified)
        assertFalse(parsed[0].isVerified)

        val noisy = "bad;0:1:$validCode;9:1:G0L-BAD;2:1:$validCode;2:0:$validCode;3:0:$validCode"
        val clean = LevelCodeCodec.parseDraftsCompact(noisy)
        assertEquals(2, clean.size)
        assertEquals(listOf(2, 3), clean.map { it.id })
    }

    @Test
    fun validateCustomLevel_enforcesBoundsOverlapsAndPortalClearance() {
        val base = CustomLevelSpec.defaultStarter()
        assertNull(validateCustomLevel(base))

        assertEquals(
            CustomValidationError.OUT_OF_BOUNDS,
            validateCustomLevel(base.copy(launcher = Vec2(10f, 1504f)))
        )
        assertEquals(
            CustomValidationError.LAUNCHER_TARGET_OVERLAP,
            validateCustomLevel(base.copy(target = Vec2(500f, 1460f), bodies = emptyList()))
        )
        assertEquals(
            CustomValidationError.BODY_OVERLAP_TARGET,
            validateCustomLevel(
                base.copy(
                    bodies = listOf(CustomBodySpec(CustomBodyKind.ATTRACTOR, SizePreset.L, Vec2(500f, 340f)))
                )
            )
        )
        assertEquals(
            CustomValidationError.BODY_OVERLAP_BODY,
            validateCustomLevel(
                base.copy(
                    bodies = listOf(
                        CustomBodySpec(CustomBodyKind.ATTRACTOR, SizePreset.M, Vec2(400f, 900f)),
                        CustomBodySpec(CustomBodyKind.REPULSOR, SizePreset.M, Vec2(460f, 900f))
                    )
                )
            )
        )
        assertEquals(
            CustomValidationError.PORTAL_OVERLAP_PORTAL,
            validateCustomLevel(
                base.copy(
                    portalPair = CustomPortalSpec(Vec2(640f, 800f), Vec2(690f, 800f))
                )
            )
        )
        assertEquals(
            CustomValidationError.PORTAL_OVERLAP_BODY,
            validateCustomLevel(
                base.copy(
                    portalPair = CustomPortalSpec(Vec2(410f, 920f), Vec2(780f, 600f))
                )
            )
        )
    }

    @Test
    fun medalsHelper_evaluatesAllEightIndividuallyAndIsIdempotent() {
        val cases = listOf(
            SkillMedal.FIRST_STRIKE to MedalEvalInput(isVictory = true, shotsThisLevel = 1),
            SkillMedal.ORBITAL_SURGEON to MedalEvalInput(isVictory = true, grazeCount = 3),
            SkillMedal.SURGICAL_WARP to MedalEvalInput(isVictory = true, warpedPortal = true, flightTimeSeconds = 1.5f),
            SkillMedal.ANTIMATTER_ACE to MedalEvalInput(isVictory = true, grazedRepulsor = true),
            SkillMedal.ZONE_CLEAR to MedalEvalInput(zoneStars = listOf(10, 15, 3)),
            SkillMedal.GRAND_MASTER to MedalEvalInput(totalCampaignStars = 45),
            SkillMedal.DAILY_DEVOTEE to MedalEvalInput(dailyStreak = 3),
            SkillMedal.ARCHITECT to MedalEvalInput(verifiedCustomCount = 1)
        )

        var fullMask = 0
        for ((medal, input) in cases) {
            val (mask, newly) = MedalsHelper.evaluate(0, input)
            assertTrue("Expected $medal unlocked", MedalsHelper.has(mask, medal))
            assertTrue(medal in newly)

            // Idempotency: re-evaluating returns no new unlocks
            val (maskAgain, newlyAgain) = MedalsHelper.evaluate(mask, input)
            assertEquals(mask, maskAgain)
            assertTrue(newlyAgain.isEmpty())

            fullMask = MedalsHelper.mark(fullMask, medal)
        }
        assertEquals(8, MedalsHelper.unlockedCount(fullMask))

        // Corrupt negative mask sanitizes cleanly to known 8 bits
        assertEquals(MedalsHelper.ALL_KNOWN_MASK, MedalsHelper.sanitize(-1))
        assertEquals(8, MedalsHelper.unlockedCount(-1))

        // SURGICAL_WARP boundary: 1.51s must NOT unlock
        val (slowWarpMask, _) = MedalsHelper.evaluate(
            0,
            MedalEvalInput(isVictory = true, warpedPortal = true, flightTimeSeconds = 1.51f)
        )
        assertFalse(MedalsHelper.has(slowWarpMask, SkillMedal.SURGICAL_WARP))
    }

    @Test
    fun trailStyle_unlockRulesAndEffectiveFallback() {
        assertEquals(TrailStyle.QUANTUM_CYAN, TrailStyle.effectiveTrail(TrailStyle.SOLAR_GOLD, 14, 0, 0))
        assertTrue(TrailStyle.isUnlocked(TrailStyle.SOLAR_GOLD, 15, 0, 0))
        assertEquals(TrailStyle.SOLAR_GOLD, TrailStyle.effectiveTrail(TrailStyle.SOLAR_GOLD, 15, 0, 0))

        assertFalse(TrailStyle.isUnlocked(TrailStyle.CRIMSON_PLASMA, 29, 10, 5))
        assertTrue(TrailStyle.isUnlocked(TrailStyle.CRIMSON_PLASMA, 30, 0, 0))

        assertFalse(TrailStyle.isUnlocked(TrailStyle.EMERALD_VOID, 45, 6, 0))
        assertTrue(TrailStyle.isUnlocked(TrailStyle.EMERALD_VOID, 0, 7, 0))
        assertTrue(TrailStyle.isUnlocked(TrailStyle.EMERALD_VOID, 0, 0, 1))
        assertEquals(TrailStyle.QUANTUM_CYAN, TrailStyle.fromId("unknown_id"))
    }

    @Test
    fun clearCheckInvariant_editRevisionInvalidatesVerification() {
        val verifiedState = GameState(
            editingRevision = 3,
            verifiedRevision = 3,
            verifiedCustomCode = LevelCodeCodec.encode(CustomLevelSpec.defaultStarter())
        )
        assertTrue(verifiedState.isSandboxVerified)

        val editedState = verifiedState.copy(editingRevision = 4)
        assertFalse(editedState.isSandboxVerified)
    }
}
