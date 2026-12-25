package com.example.engine

/**
 * 4 skill-based cosmetic projectile trails (zero IAP, zero ads).
 * Planet, repulsor, and portal semantic colors are never overridden.
 */
enum class TrailStyle(
    val id: String,
    val primaryHex: Long,
    val glowHex: Long,
    val coreHex: Long,
    val previewTintHex: Long
) {
    QUANTUM_CYAN(
        id = "quantum_cyan",
        primaryHex = 0xFF22D3EEL,
        glowHex = 0xFF38BDF8L,
        coreHex = 0xFFE0F2FEL,
        previewTintHex = 0xFF22D3EEL
    ),
    SOLAR_GOLD(
        id = "solar_gold",
        primaryHex = 0xFFFBBF24L,
        glowHex = 0xFFFDE047L,
        coreHex = 0xFFFFF7CDL,
        previewTintHex = 0xFFFBBF24L
    ),
    CRIMSON_PLASMA(
        id = "crimson_plasma",
        primaryHex = 0xFFFB7185L,
        glowHex = 0xFFF43F5EL,
        coreHex = 0xFFFFE4E6L,
        previewTintHex = 0xFFFB7185L
    ),
    EMERALD_VOID(
        id = "emerald_void",
        primaryHex = 0xFF34D399L,
        glowHex = 0xFF10B981L,
        coreHex = 0xFFECFDF5L,
        previewTintHex = 0xFF34D399L
    );

    companion object {
        const val SOLAR_GOLD_STARS = 15
        const val CRIMSON_PLASMA_STARS = 30
        const val EMERALD_VOID_DAILY_STREAK = 7

        fun fromId(raw: String?): TrailStyle =
            entries.firstOrNull { it.id == raw } ?: QUANTUM_CYAN

        fun isUnlocked(
            style: TrailStyle,
            totalStars: Int,
            dailyStreak: Int,
            verifiedCustomCount: Int
        ): Boolean = when (style) {
            QUANTUM_CYAN -> true
            SOLAR_GOLD -> totalStars >= SOLAR_GOLD_STARS
            CRIMSON_PLASMA -> totalStars >= CRIMSON_PLASMA_STARS
            EMERALD_VOID -> dailyStreak >= EMERALD_VOID_DAILY_STREAK || verifiedCustomCount >= 1
        }

        fun effectiveTrail(
            selected: TrailStyle,
            totalStars: Int,
            dailyStreak: Int,
            verifiedCustomCount: Int
        ): TrailStyle = if (isUnlocked(selected, totalStars, dailyStreak, verifiedCustomCount)) {
            selected
        } else {
            QUANTUM_CYAN
        }

        fun unlockedSet(
            totalStars: Int,
            dailyStreak: Int,
            verifiedCustomCount: Int
        ): Set<TrailStyle> = entries
            .filter { isUnlocked(it, totalStars, dailyStreak, verifiedCustomCount) }
            .toSet()
    }
}
