package com.example.engine

/**
 * 8 skill-based medals stored as a corrupt-safe integer bitmask.
 */
enum class SkillMedal(val bit: Int) {
    FIRST_STRIKE(0),
    ORBITAL_SURGEON(1),
    SURGICAL_WARP(2),
    ANTIMATTER_ACE(3),
    ZONE_CLEAR(4),
    GRAND_MASTER(5),
    DAILY_DEVOTEE(6),
    ARCHITECT(7);

    val mask: Int get() = 1 shl bit
}

data class MedalEvalInput(
    val shotsThisLevel: Int = 0,
    val grazeCount: Int = 0,
    val warpedPortal: Boolean = false,
    val flightTimeSeconds: Float = Float.MAX_VALUE,
    val grazedRepulsor: Boolean = false,
    val zoneStars: List<Int> = emptyList(),
    val totalCampaignStars: Int = 0,
    val dailyStreak: Int = 0,
    val verifiedCustomCount: Int = 0,
    val isVictory: Boolean = false
)

object MedalsHelper {
    const val MAX_MEDALS = 8
    const val ALL_KNOWN_MASK = (1 shl MAX_MEDALS) - 1

    fun sanitize(rawMask: Int): Int = rawMask and ALL_KNOWN_MASK

    fun has(mask: Int, medal: SkillMedal): Boolean =
        (sanitize(mask) and medal.mask) == medal.mask

    fun mark(mask: Int, medal: SkillMedal): Int =
        sanitize(mask) or medal.mask

    fun unlockedCount(mask: Int): Int {
        val safe = sanitize(mask)
        var count = 0
        for (medal in SkillMedal.entries) {
            if ((safe and medal.mask) != 0) count += 1
        }
        return count
    }

    /**
     * Evaluates all 8 medal rules idempotently and returns newly unlocked medals plus the updated mask.
     */
    fun evaluate(currentMask: Int, input: MedalEvalInput): Pair<Int, List<SkillMedal>> {
        var nextMask = sanitize(currentMask)
        val newlyUnlocked = ArrayList<SkillMedal>()

        fun check(medal: SkillMedal, condition: Boolean) {
            if (condition && !has(nextMask, medal)) {
                nextMask = mark(nextMask, medal)
                newlyUnlocked.add(medal)
            }
        }

        check(SkillMedal.FIRST_STRIKE, input.isVictory && input.shotsThisLevel == 1)
        check(SkillMedal.ORBITAL_SURGEON, input.isVictory && input.grazeCount >= 3)
        check(
            SkillMedal.SURGICAL_WARP,
            input.isVictory && input.warpedPortal &&
                input.flightTimeSeconds.isFinite() && input.flightTimeSeconds <= 1.5f
        )
        check(SkillMedal.ANTIMATTER_ACE, input.isVictory && input.grazedRepulsor)
        check(SkillMedal.ZONE_CLEAR, input.zoneStars.any { it >= 15 })
        check(SkillMedal.GRAND_MASTER, input.totalCampaignStars >= 45)
        check(SkillMedal.DAILY_DEVOTEE, input.dailyStreak >= 3)
        check(SkillMedal.ARCHITECT, input.verifiedCustomCount >= 1)

        return nextMask to newlyUnlocked
    }
}
