package com.example.game

/**
 * Pure Kotlin integer bitmask tracking diegetic first-run onboarding cues.
 * Safe against corrupt/negative persisted values; cleared cleanly on Reset Progress.
 */
object OnboardingFlags {
    const val FLAG_NONE = 0
    const val FLAG_DRAG_SEC01 = 1 shl 0
    const val FLAG_REPULSOR_SEC09 = 1 shl 1
    const val FLAG_PORTAL_SEC11 = 1 shl 2
    const val FLAG_TIMING_SEC13 = 1 shl 3

    const val ALL_KNOWN_MASK =
        FLAG_DRAG_SEC01 or FLAG_REPULSOR_SEC09 or FLAG_PORTAL_SEC11 or FLAG_TIMING_SEC13

    fun sanitize(rawMask: Int): Int = rawMask and ALL_KNOWN_MASK

    fun flagForSector(levelId: Int): Int = when (levelId) {
        1 -> FLAG_DRAG_SEC01
        9 -> FLAG_REPULSOR_SEC09
        11 -> FLAG_PORTAL_SEC11
        13 -> FLAG_TIMING_SEC13
        else -> FLAG_NONE
    }

    fun hasSeen(mask: Int, flag: Int): Boolean {
        val validFlag = sanitize(flag)
        if (validFlag == FLAG_NONE) return true
        return (sanitize(mask) and validFlag) == validFlag
    }

    fun markSeen(mask: Int, flag: Int): Int = sanitize(mask) or sanitize(flag)

    fun clear(mask: Int, flag: Int): Int = sanitize(mask) and sanitize(flag).inv()

    fun reset(): Int = FLAG_NONE
}
