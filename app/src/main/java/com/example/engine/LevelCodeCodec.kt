package com.example.engine

import com.example.physics.Vec2
import kotlin.math.roundToInt

enum class LevelDecodeError {
    EMPTY,
    INVALID_PREFIX,
    INVALID_BASE64,
    TRUNCATED,
    UNSUPPORTED_VERSION,
    BAD_CHECKSUM,
    INVALID_BODY_FLAG,
    INVALID_GEOMETRY
}

sealed class LevelDecodeResult {
    data class Success(val spec: CustomLevelSpec, val normalizedCode: String) : LevelDecodeResult()
    data class Failure(val error: LevelDecodeError, val validationError: CustomValidationError? = null) : LevelDecodeResult()
}

data class CustomDraftEntry(
    val id: Int,
    val code: String,
    val isVerified: Boolean
)

/**
 * Pure Kotlin binary codec for Sandbox levels ("G0L-<base64url>").
 * Uses NO java.util.Base64 and NO android.util.Base64 so it runs on API 24+ and headless JVM.
 *
 * Binary layout:
 * [version=1 (1B)] [flags (1B: bit0=hasPortal, bits1..3=bodyCount 0..4)]
 * [launcherXq (1B)] [launcherYq (1B)] [targetXq (1B)] [targetYq (1B)] [targetRadius (1B)]
 * [bodyCount * 3B: meta(bit0=kind, bits1..2=size), xq, yq]
 * [optional portal 4B: axq, ayq, bxq, byq]
 * [CRC-8 poly 0x07 (1B)]
 */
object LevelCodeCodec {
    const val PREFIX = "G0L-"
    const val VERSION: Int = 1
    const val MAX_SAVED_DRAFTS = 5

    private const val MIN_PACKET_BYTES = 8
    private const val HEADER_BYTES = 7
    private const val BODY_BYTES = 3
    private const val PORTAL_BYTES = 4
    private const val CRC_BYTES = 1

    private const val BASE64URL_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private val BASE64URL_DECODE = IntArray(128) { -1 }.apply {
        for (i in BASE64URL_ALPHABET.indices) {
            this[BASE64URL_ALPHABET[i].code] = i
        }
    }

    fun encode(spec: CustomLevelSpec): String {
        val q = spec.quantized()
        val bodyCount = q.bodies.size.coerceIn(0, CustomLevelSpec.MAX_BODIES)
        val hasPortal = q.portalPair != null
        val totalLen = HEADER_BYTES + bodyCount * BODY_BYTES + (if (hasPortal) PORTAL_BYTES else 0) + CRC_BYTES
        val bytes = ByteArray(totalLen)
        var pos = 0

        bytes[pos++] = (VERSION and 0xFF).toByte()
        val flags = (if (hasPortal) 1 else 0) or ((bodyCount and 0x07) shl 1)
        bytes[pos++] = (flags and 0xFF).toByte()
        bytes[pos++] = encodeQx(q.launcher.x)
        bytes[pos++] = encodeQy(q.launcher.y)
        bytes[pos++] = encodeQx(q.target.x)
        bytes[pos++] = encodeQy(q.target.y)
        bytes[pos++] = (q.targetRadius.roundToInt().coerceIn(
            CustomLevelSpec.MIN_TARGET_RADIUS,
            CustomLevelSpec.MAX_TARGET_RADIUS
        ) and 0xFF).toByte()

        for (i in 0 until bodyCount) {
            val body = q.bodies[i]
            val meta = (body.kind.code and 0x01) or ((body.size.code and 0x03) shl 1)
            bytes[pos++] = (meta and 0xFF).toByte()
            bytes[pos++] = encodeQx(body.position.x)
            bytes[pos++] = encodeQy(body.position.y)
        }

        if (hasPortal) {
            val pair = q.portalPair!!
            bytes[pos++] = encodeQx(pair.centerA.x)
            bytes[pos++] = encodeQy(pair.centerA.y)
            bytes[pos++] = encodeQx(pair.centerB.x)
            bytes[pos++] = encodeQy(pair.centerB.y)
        }

        val crc = crc8(bytes, 0, pos)
        bytes[pos] = (crc and 0xFF).toByte()
        return PREFIX + base64UrlEncode(bytes)
    }

    /**
     * Forgiving prefix parser: trims whitespace and accepts G0L-/g0l- prefix case-insensitively,
     * while strictly preserving Base64URL payload case sensitivity.
     */
    fun decode(rawInput: String?): LevelDecodeResult {
        val trimmed = rawInput?.trim().orEmpty()
        if (trimmed.isEmpty()) return LevelDecodeResult.Failure(LevelDecodeError.EMPTY)

        val payloadStr = when {
            trimmed.length >= PREFIX.length &&
                trimmed.substring(0, PREFIX.length).equals(PREFIX, ignoreCase = true) -> {
                trimmed.substring(PREFIX.length)
            }
            else -> return LevelDecodeResult.Failure(LevelDecodeError.INVALID_PREFIX)
        }

        if (payloadStr.isEmpty()) return LevelDecodeResult.Failure(LevelDecodeError.TRUNCATED)
        val bytes = base64UrlDecode(payloadStr)
            ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_BASE64)

        if (bytes.size < MIN_PACKET_BYTES) {
            return LevelDecodeResult.Failure(LevelDecodeError.TRUNCATED)
        }

        val expectedCrc = crc8(bytes, 0, bytes.size - 1)
        val actualCrc = bytes[bytes.lastIndex].toInt() and 0xFF
        if (expectedCrc != actualCrc) {
            return LevelDecodeResult.Failure(LevelDecodeError.BAD_CHECKSUM)
        }

        val version = bytes[0].toInt() and 0xFF
        if (version != VERSION) {
            return LevelDecodeResult.Failure(LevelDecodeError.UNSUPPORTED_VERSION)
        }

        val flags = bytes[1].toInt() and 0xFF
        val hasPortal = (flags and 0x01) != 0
        val bodyCount = (flags ushr 1) and 0x07
        if (bodyCount > CustomLevelSpec.MAX_BODIES || (flags and 0xF0) != 0) {
            return LevelDecodeResult.Failure(LevelDecodeError.INVALID_BODY_FLAG)
        }

        val expectedLen = HEADER_BYTES + bodyCount * BODY_BYTES + (if (hasPortal) PORTAL_BYTES else 0) + CRC_BYTES
        if (bytes.size != expectedLen) {
            return LevelDecodeResult.Failure(LevelDecodeError.TRUNCATED)
        }

        var pos = 2
        val lx = decodeQx(bytes[pos++]) ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_GEOMETRY)
        val ly = decodeQy(bytes[pos++]) ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_GEOMETRY)
        val tx = decodeQx(bytes[pos++]) ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_GEOMETRY)
        val ty = decodeQy(bytes[pos++]) ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_GEOMETRY)
        val targetR = (bytes[pos++].toInt() and 0xFF).toFloat()

        val bodies = ArrayList<CustomBodySpec>(bodyCount)
        for (i in 0 until bodyCount) {
            val meta = bytes[pos++].toInt() and 0xFF
            if ((meta and 0xF8) != 0) return LevelDecodeResult.Failure(LevelDecodeError.INVALID_BODY_FLAG)
            val kind = CustomBodyKind.fromCode(meta and 0x01)
                ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_BODY_FLAG)
            val size = SizePreset.fromCode((meta ushr 1) and 0x03)
                ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_BODY_FLAG)
            val bx = decodeQx(bytes[pos++]) ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_GEOMETRY)
            val by = decodeQy(bytes[pos++]) ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_GEOMETRY)
            bodies.add(CustomBodySpec(kind = kind, size = size, position = Vec2(bx, by)))
        }

        val portalPair = if (hasPortal) {
            val ax = decodeQx(bytes[pos++]) ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_GEOMETRY)
            val ay = decodeQy(bytes[pos++]) ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_GEOMETRY)
            val bx = decodeQx(bytes[pos++]) ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_GEOMETRY)
            val by = decodeQy(bytes[pos++]) ?: return LevelDecodeResult.Failure(LevelDecodeError.INVALID_GEOMETRY)
            CustomPortalSpec(centerA = Vec2(ax, ay), centerB = Vec2(bx, by))
        } else {
            null
        }

        val spec = CustomLevelSpec(
            launcher = Vec2(lx, ly),
            target = Vec2(tx, ty),
            targetRadius = targetR,
            bodies = bodies,
            portalPair = portalPair
        )
        val validationError = validateCustomLevel(spec)
        if (validationError != null) {
            return LevelDecodeResult.Failure(LevelDecodeError.INVALID_GEOMETRY, validationError)
        }
        return LevelDecodeResult.Success(spec = spec, normalizedCode = PREFIX + payloadStr)
    }

    /**
     * Compact CRC-8 (polynomial 0x07, initial value 0x00) safe on empty/odd slices.
     */
    fun crc8(data: ByteArray, offset: Int = 0, length: Int = data.size): Int {
        if (length <= 0 || offset < 0 || offset + length > data.size) return 0
        var crc = 0
        for (i in offset until offset + length) {
            crc = crc xor (data[i].toInt() and 0xFF)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x80) != 0) {
                    ((crc shl 1) xor 0x07) and 0xFF
                } else {
                    (crc shl 1) and 0xFF
                }
            }
        }
        return crc and 0xFF
    }

    fun base64UrlEncode(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder((input.size * 4 + 2) / 3)
        var i = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val hasB1 = i + 1 < input.size
            val hasB2 = i + 2 < input.size
            val b1 = if (hasB1) input[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) input[i + 2].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(BASE64URL_ALPHABET[(triple ushr 18) and 0x3F])
            sb.append(BASE64URL_ALPHABET[(triple ushr 12) and 0x3F])
            if (hasB1) sb.append(BASE64URL_ALPHABET[(triple ushr 6) and 0x3F])
            if (hasB2) sb.append(BASE64URL_ALPHABET[triple and 0x3F])
            i += 3
        }
        return sb.toString()
    }

    fun base64UrlDecode(input: String): ByteArray? {
        if (input.isEmpty()) return ByteArray(0)
        // RFC 4648 unpadded Base64URL length mod 4 can never be 1
        if (input.length % 4 == 1) return null

        val outLen = (input.length * 3) / 4
        val out = ByteArray(outLen)
        var inIdx = 0
        var outIdx = 0
        while (inIdx < input.length) {
            val remaining = input.length - inIdx
            val c0 = decodeChar(input[inIdx]) ?: return null
            val c1 = decodeChar(input[inIdx + 1]) ?: return null
            val c2 = if (remaining >= 3) decodeChar(input[inIdx + 2]) ?: return null else 0
            val c3 = if (remaining >= 4) decodeChar(input[inIdx + 3]) ?: return null else 0

            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            out[outIdx++] = ((triple ushr 16) and 0xFF).toByte()
            if (remaining >= 3) {
                out[outIdx++] = ((triple ushr 8) and 0xFF).toByte()
            }
            if (remaining >= 4) {
                out[outIdx++] = (triple and 0xFF).toByte()
            }
            inIdx += 4
        }
        return out
    }

    /**
     * Delimiter-encoded persistence for up to 5 local Sandbox drafts ("id:flag:code;...").
     * Corrupt entries are skipped cleanly with zero JSON library dependencies.
     */
    fun parseDraftsCompact(raw: String?): List<CustomDraftEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val entries = ArrayList<CustomDraftEntry>(MAX_SAVED_DRAFTS)
        val seenIds = HashSet<Int>()
        for (token in raw.split(';')) {
            val parts = token.split(':')
            if (parts.size != 3) continue
            val id = parts[0].trim().toIntOrNull() ?: continue
            if (id <= 0 || !seenIds.add(id)) continue
            val verified = parts[1].trim() == "1"
            val code = parts[2].trim()
            if (decode(code) is LevelDecodeResult.Success) {
                entries.add(CustomDraftEntry(id = id, code = code, isVerified = verified))
                if (entries.size >= MAX_SAVED_DRAFTS) break
            }
        }
        return entries
    }

    fun serializeDraftsCompact(drafts: List<CustomDraftEntry>): String {
        return drafts
            .take(MAX_SAVED_DRAFTS)
            .filter { it.id > 0 && it.code.startsWith(PREFIX, ignoreCase = true) }
            .joinToString(";") { "${it.id}:${if (it.isVerified) 1 else 0}:${it.code}" }
    }

    private fun decodeChar(ch: Char): Int? {
        val code = ch.code
        if (code >= BASE64URL_DECODE.size) return null
        val v = BASE64URL_DECODE[code]
        return if (v >= 0) v else null
    }

    private fun encodeQx(x: Float): Byte {
        val q = ((if (x.isFinite()) x else 500f) / CustomLevelSpec.QUANT_STEP_X)
            .roundToInt()
            .coerceIn(0, 250)
        return (q and 0xFF).toByte()
    }

    private fun encodeQy(y: Float): Byte {
        val q = ((if (y.isFinite()) y else 900f) / CustomLevelSpec.QUANT_STEP_Y)
            .roundToInt()
            .coerceIn(0, 225)
        return (q and 0xFF).toByte()
    }

    private fun decodeQx(b: Byte): Float? {
        val v = b.toInt() and 0xFF
        return if (v in 0..250) v * CustomLevelSpec.QUANT_STEP_X else null
    }

    private fun decodeQy(b: Byte): Float? {
        val v = b.toInt() and 0xFF
        return if (v in 0..225) v * CustomLevelSpec.QUANT_STEP_Y else null
    }
}
