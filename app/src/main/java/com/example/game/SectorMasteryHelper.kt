package com.example.game

/**
 * Pure Kotlin campaign mastery math for 3 zones x 5 sectors (0..45 total stars).
 * Includes safe backward-compatible fallback: legacy bestScore > 0 without stored stars -> 1 star.
 */
object SectorMasteryHelper {
    const val MAX_STARS_PER_SECTOR = 3
    const val SECTORS_PER_ZONE = 5
    const val ZONE_COUNT = 3
    const val TOTAL_CAMPAIGN_SECTORS = SECTORS_PER_ZONE * ZONE_COUNT
    const val MAX_ZONE_STARS = MAX_STARS_PER_SECTOR * SECTORS_PER_ZONE
    const val MAX_TOTAL_STARS = MAX_STARS_PER_SECTOR * TOTAL_CAMPAIGN_SECTORS

    fun clampStars(rawStars: Int): Int = rawStars.coerceIn(0, MAX_STARS_PER_SECTOR)

    fun effectiveStarsForSector(storedStars: Int?, bestScore: Int): Int {
        val clamped = clampStars(storedStars ?: 0)
        return if (bestScore > 0 && clamped < 1) 1 else clamped
    }

    fun resolveStarsMap(
        storedStars: Map<Int, Int>,
        bestScores: Map<Int, Int>,
        sectorIds: Iterable<Int>
    ): Map<Int, Int> {
        val resolved = LinkedHashMap<Int, Int>()
        for (id in sectorIds) {
            val stars = effectiveStarsForSector(storedStars[id], bestScores[id] ?: 0)
            if (stars > 0) {
                resolved[id] = stars
            }
        }
        return resolved
    }

    fun zoneSectorIds(zoneNumber: Int): List<Int> {
        val safeZone = zoneNumber.coerceIn(1, ZONE_COUNT)
        val startId = (safeZone - 1) * SECTORS_PER_ZONE + 1
        return (startId until startId + SECTORS_PER_ZONE).toList()
    }

    fun zoneStars(zoneNumber: Int, effectiveStars: Map<Int, Int>): Int {
        var total = 0
        for (id in zoneSectorIds(zoneNumber)) {
            total += clampStars(effectiveStars[id] ?: 0)
        }
        return total.coerceIn(0, MAX_ZONE_STARS)
    }

    fun totalStars(effectiveStars: Map<Int, Int>): Int {
        var total = 0
        for (id in 1..TOTAL_CAMPAIGN_SECTORS) {
            total += clampStars(effectiveStars[id] ?: 0)
        }
        return total.coerceIn(0, MAX_TOTAL_STARS)
    }

    fun isUnlocked(levelId: Int, unlockedCampaignLevel: Int): Boolean {
        val safeUnlocked = unlockedCampaignLevel.coerceIn(1, TOTAL_CAMPAIGN_SECTORS)
        return levelId in 1..safeUnlocked
    }

    fun parseStarsCompact(raw: String?): Map<Int, Int> {
        val result = LinkedHashMap<Int, Int>()
        if (raw.isNullOrBlank()) return result
        for (entry in raw.split(';')) {
            val sep = entry.indexOf(':')
            if (sep <= 0 || sep >= entry.lastIndex) continue
            val id = entry.substring(0, sep).trim().toIntOrNull() ?: continue
            val stars = entry.substring(sep + 1).trim().toIntOrNull() ?: continue
            if (id in 1..TOTAL_CAMPAIGN_SECTORS) {
                val clamped = clampStars(stars)
                if (clamped > 0) {
                    result[id] = maxOf(result[id] ?: 0, clamped)
                }
            }
        }
        return result
    }

    fun serializeStarsCompact(map: Map<Int, Int>): String {
        return map.entries
            .filter { it.key in 1..TOTAL_CAMPAIGN_SECTORS && it.value > 0 }
            .sortedBy { it.key }
            .joinToString(";") { "${it.key}:${clampStars(it.value)}" }
    }
}
