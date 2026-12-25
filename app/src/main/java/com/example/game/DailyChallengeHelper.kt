package com.example.game

import java.util.Calendar

data class DailyCompletionResult(
    val dateKey: Int,
    val streak: Int,
    val bestScore: Int
)

/**
 * Pure Kotlin offline Daily Challenge seed & consecutive-day streak calculator.
 * Uses [java.util.Calendar] (API 24+ safe) and pure integer epoch-day math to avoid
 * java.time desugaring requirements and DST/timezone edge cases.
 */
object DailyChallengeHelper {

    fun dateKey(year: Int, month1to12: Int, day: Int): Int =
        year * 10_000 + month1to12 * 100 + day

    fun todayKey(calendar: Calendar = Calendar.getInstance()): Int = dateKey(
        year = calendar.get(Calendar.YEAR),
        month1to12 = calendar.get(Calendar.MONTH) + 1,
        day = calendar.get(Calendar.DAY_OF_MONTH)
    )

    fun seedForDate(year: Int, month1to12: Int, day: Int): Int {
        val key = dateKey(year, month1to12, day)
        return hashDateKey(key)
    }

    fun seedForKey(dateKey: Int): Int = hashDateKey(dateKey)

    fun seedCodeForKey(dateKey: Int): String = SeedCodec.encode(seedForKey(dateKey))

    /**
     * Deterministic 24-bit unsigned hash (SplitMix-style finalizer) mapping yyyyMMdd -> 0..0xFFFFFF.
     */
    private fun hashDateKey(key: Int): Int {
        var z = (key.toLong() * 0x9E3779B97F4A7C15UL.toLong()) + 0x517CC1B727220A95L
        z = (z xor (z ushr 30)) * (-4658895280553007687L)
        z = (z xor (z ushr 27)) * (-7723592293110705685L)
        z = z xor (z ushr 31)
        return SeedCodec.mask24Bit((z xor (z ushr 24)).toInt())
    }

    fun parseDateKey(key: Int): Triple<Int, Int, Int>? {
        if (key < 1_9000101 || key > 9_9991231) return null
        val year = key / 10_000
        val month = (key / 100) % 100
        val day = key % 100
        if (month !in 1..12 || day !in 1..31) return null
        return Triple(year, month, day)
    }

    /**
     * Pure integer Gregorian date -> days since 1970-01-01 (Howard Hinnant's algorithm).
     * Immune to DST, leap seconds, and Java version differences.
     */
    fun toEpochDay(year: Int, month1to12: Int, day: Int): Long {
        val y = (if (month1to12 <= 2) year - 1 else year).toLong()
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val m = month1to12.toLong()
        val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146_097 + doe - 719_468
    }

    fun isConsecutiveDay(prevKey: Int, currentKey: Int): Boolean {
        val prev = parseDateKey(prevKey) ?: return false
        val curr = parseDateKey(currentKey) ?: return false
        return (toEpochDay(curr.first, curr.second, curr.third) -
            toEpochDay(prev.first, prev.second, prev.third)) == 1L
    }

    fun recordCompletion(
        prevDateKey: Int,
        prevStreak: Int,
        prevBestScore: Int,
        todayKey: Int,
        score: Int
    ): DailyCompletionResult {
        val safeScore = score.coerceAtLeast(0)
        return when {
            prevDateKey == todayKey -> DailyCompletionResult(
                dateKey = todayKey,
                streak = prevStreak.coerceAtLeast(1),
                bestScore = maxOf(prevBestScore.coerceAtLeast(0), safeScore)
            )
            prevDateKey > 0 && isConsecutiveDay(prevDateKey, todayKey) -> DailyCompletionResult(
                dateKey = todayKey,
                streak = prevStreak.coerceAtLeast(0) + 1,
                bestScore = safeScore
            )
            else -> DailyCompletionResult(
                dateKey = todayKey,
                streak = 1,
                bestScore = safeScore
            )
        }
    }

    fun displayStreak(lastCompletedKey: Int, storedStreak: Int, todayKey: Int): Int {
        if (storedStreak <= 0 || lastCompletedKey <= 0) return 0
        return if (lastCompletedKey == todayKey || isConsecutiveDay(lastCompletedKey, todayKey)) {
            storedStreak
        } else {
            0
        }
    }
}
