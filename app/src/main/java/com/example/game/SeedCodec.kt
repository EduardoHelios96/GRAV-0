package com.example.game

import java.util.Locale
import kotlin.random.Random

/**
 * Pure Kotlin deterministic codec for 24-bit unsigned challenge seeds (0..0xFFFFFF).
 * Formats as "GRAV-XXXXXX" using Locale.US with forgiving input parsing.
 */
object SeedCodec {
    const val PREFIX = "GRAV-"
    const val MIN_SEED = 0
    const val MAX_SEED = 0xFFFFFF
    const val HEX_LENGTH = 6

    private val HEX_REGEX = Regex("^[0-9A-F]{6}$")

    fun mask24Bit(seed: Int): Int = seed and MAX_SEED

    fun encode(seed: Int): String = "$PREFIX${toHex(seed)}"

    fun toHex(seed: Int): String =
        String.format(Locale.US, "%06X", mask24Bit(seed))

    /**
     * Parses a user-entered code (trims whitespace, uppercases with Locale.US,
     * accepts with or without "GRAV-" prefix). Returns null on invalid input.
     */
    fun decode(raw: String): Int? {
        val cleaned = raw.trim().uppercase(Locale.US)
        if (cleaned.isEmpty()) return null
        val hexPart = if (cleaned.startsWith(PREFIX)) {
            cleaned.removePrefix(PREFIX)
        } else {
            cleaned
        }
        if (hexPart.length != HEX_LENGTH || !HEX_REGEX.matches(hexPart)) return null
        return hexPart.toIntOrNull(16)?.takeIf { it in MIN_SEED..MAX_SEED }
    }

    /**
     * Derives a deterministic 24-bit seed for subsequent Endless waves from a root challenge seed.
     */
    fun deriveWaveSeed(rootSeed: Int, waveNumber: Int): Int {
        val safeRoot = mask24Bit(rootSeed)
        val mixed = safeRoot xor (waveNumber * 0x9E3779B1.toInt())
        return mask24Bit(mixed + waveNumber * 7919)
    }

    fun randomSeed(rng: Random = Random.Default): Int = rng.nextInt(0, MAX_SEED + 1)
}
