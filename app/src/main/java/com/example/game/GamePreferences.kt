package com.example.game

import android.content.Context
import android.content.SharedPreferences
import com.example.engine.CustomDraftEntry
import com.example.engine.LevelCodeCodec
import com.example.engine.MedalsHelper
import com.example.engine.TrailStyle
import java.util.Locale

data class SavedProgress(
    val unlockedCampaignLevel: Int = 1,
    val campaignBestTotalScore: Int = 0,
    val levelBestScores: Map<Int, Int> = emptyMap(),
    val levelBestStars: Map<Int, Int> = emptyMap(),
    val seedBestScores: Map<String, Int> = emptyMap(),
    val infiniteBestScore: Int = 0,
    val infiniteBestStreak: Int = 0,
    val debugVectorsEnabled: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val audioMuted: Boolean = false,
    val parallaxEnabled: Boolean = true,
    val lastDailyKey: Int = 0,
    val dailyStreak: Int = 0,
    val dailyBestScore: Int = 0,
    val onboardingFlagsMask: Int = OnboardingFlags.FLAG_NONE,
    val selectedTrailId: String = TrailStyle.QUANTUM_CYAN.id,
    val medalsMask: Int = 0,
    val verifiedCustomCount: Int = 0,
    val customDrafts: List<CustomDraftEntry> = emptyList(),
    val language: GameLanguage = GameLanguage.ES
)

/**
 * Lightweight 100% offline local persistence using SharedPreferences.
 * Stores per-seed best scores as "HEX:SCORE;..." capped at 50 most recent entries.
 */
class GamePreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): SavedProgress {
        val levelScores = mutableMapOf<Int, Int>()
        val rawStoredStars = mutableMapOf<Int, Int>()
        val compactStars = SectorMasteryHelper.parseStarsCompact(
            prefs.getString(KEY_LEVEL_BEST_STARS_COMPACT, null)
        )
        val allIds = CampaignLevels.all.map { it.id }
        for (level in CampaignLevels.all) {
            val score = prefs.getInt(keyLevelScore(level.id), 0)
            val legacyStar = prefs.getInt(keyLevelStars(level.id), 0)
            val compactStar = compactStars[level.id] ?: 0
            val bestStar = maxOf(legacyStar, compactStar)
            if (score > 0) levelScores[level.id] = score
            if (bestStar > 0) rawStoredStars[level.id] = SectorMasteryHelper.clampStars(bestStar)
        }
        // Backward-compat: legacy bestScore > 0 without stored stars resolves to 1 star
        val levelStars = SectorMasteryHelper.resolveStarsMap(
            storedStars = rawStoredStars,
            bestScores = levelScores,
            sectorIds = allIds
        )
        val totalBest = levelScores.values.sum()
        val detectedLanguage = if (Locale.getDefault().language.lowercase(Locale.ROOT).startsWith("es")) {
            GameLanguage.ES
        } else {
            GameLanguage.EN
        }
        val storedLang = prefs.getString(KEY_LANGUAGE, null)
        val language = if (storedLang != null) GameLanguage.fromCode(storedLang) else detectedLanguage
        val safeOnboardingMask = OnboardingFlags.sanitize(
            runCatching { prefs.getInt(KEY_ONBOARDING_FLAGS_MASK, OnboardingFlags.FLAG_NONE) }
                .getOrDefault(OnboardingFlags.FLAG_NONE)
        )
        val safeMedalsMask = MedalsHelper.sanitize(
            runCatching { prefs.getInt(KEY_MEDALS_MASK, 0) }.getOrDefault(0)
        )
        val safeVerifiedCustom = runCatching { prefs.getInt(KEY_VERIFIED_CUSTOM_COUNT, 0) }
            .getOrDefault(0)
            .coerceAtLeast(0)
        val safeDailyStreak = prefs.getInt(KEY_DAILY_STREAK, 0).coerceAtLeast(0)
        val totalStars = SectorMasteryHelper.totalStars(levelStars)
        val storedTrail = TrailStyle.fromId(prefs.getString(KEY_SELECTED_TRAIL, TrailStyle.QUANTUM_CYAN.id))
        val safeTrail = TrailStyle.effectiveTrail(
            selected = storedTrail,
            totalStars = totalStars,
            dailyStreak = safeDailyStreak,
            verifiedCustomCount = safeVerifiedCustom
        )
        val drafts = LevelCodeCodec.parseDraftsCompact(prefs.getString(KEY_CUSTOM_DRAFTS, null))

        return SavedProgress(
            unlockedCampaignLevel = prefs.getInt(KEY_UNLOCKED_LEVEL, 1)
                .coerceIn(1, CampaignLevels.all.size),
            campaignBestTotalScore = maxOf(
                prefs.getInt(KEY_CAMPAIGN_BEST_TOTAL, 0),
                totalBest
            ),
            levelBestScores = levelScores,
            levelBestStars = levelStars,
            seedBestScores = parseSeedScores(prefs.getString(KEY_SEED_BEST_SCORES, null)),
            infiniteBestScore = prefs.getInt(KEY_INFINITE_BEST_SCORE, 0),
            infiniteBestStreak = prefs.getInt(KEY_INFINITE_BEST_STREAK, 0),
            debugVectorsEnabled = prefs.getBoolean(KEY_DEBUG_VECTORS, false),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            audioMuted = prefs.getBoolean(KEY_AUDIO_MUTED, false),
            parallaxEnabled = prefs.getBoolean(KEY_PARALLAX_ENABLED, true),
            lastDailyKey = prefs.getInt(KEY_LAST_DAILY_KEY, 0),
            dailyStreak = safeDailyStreak,
            dailyBestScore = prefs.getInt(KEY_DAILY_BEST_SCORE, 0),
            onboardingFlagsMask = safeOnboardingMask,
            selectedTrailId = safeTrail.id,
            medalsMask = safeMedalsMask,
            verifiedCustomCount = safeVerifiedCustom,
            customDrafts = drafts,
            language = language
        )
    }

    fun getSeedBestScore(seed: Int): Int {
        val hex = SeedCodec.toHex(seed)
        return parseSeedScores(prefs.getString(KEY_SEED_BEST_SCORES, null))[hex] ?: 0
    }

    fun recordSeedBestScore(seed: Int, score: Int): SavedProgress {
        val hex = SeedCodec.toHex(seed)
        val existing = parseSeedScores(prefs.getString(KEY_SEED_BEST_SCORES, null)).toMutableMap()
        val best = maxOf(existing[hex] ?: 0, score.coerceAtLeast(0))
        // Move entry to end (most recent) and cap strictly at 50 entries
        existing.remove(hex)
        existing[hex] = best
        while (existing.size > MAX_SEED_ENTRIES) {
            val oldestKey = existing.entries.first().key
            existing.remove(oldestKey)
        }
        prefs.edit().putString(KEY_SEED_BEST_SCORES, serializeSeedScores(existing)).apply()
        return load()
    }

    fun recordCampaignClear(levelId: Int, score: Int, stars: Int): SavedProgress {
        val current = load()
        val prevScore = current.levelBestScores[levelId] ?: 0
        val prevStars = current.levelBestStars[levelId] ?: 0
        val bestScore = maxOf(prevScore, score)
        val bestStars = maxOf(prevStars, stars.coerceIn(1, SectorMasteryHelper.MAX_STARS_PER_SECTOR))
        val nextUnlocked = maxOf(
            current.unlockedCampaignLevel,
            (levelId + 1).coerceAtMost(CampaignLevels.all.size)
        )
        val updatedScores = current.levelBestScores.toMutableMap().apply { put(levelId, bestScore) }
        val updatedStars = current.levelBestStars.toMutableMap().apply { put(levelId, bestStars) }
        val newTotalBest = maxOf(current.campaignBestTotalScore, updatedScores.values.sum())

        prefs.edit()
            .putInt(keyLevelScore(levelId), bestScore)
            .putInt(keyLevelStars(levelId), bestStars)
            .putString(KEY_LEVEL_BEST_STARS_COMPACT, SectorMasteryHelper.serializeStarsCompact(updatedStars))
            .putInt(KEY_UNLOCKED_LEVEL, nextUnlocked)
            .putInt(KEY_CAMPAIGN_BEST_TOTAL, newTotalBest)
            .apply()

        return load()
    }

    fun recordInfiniteProgress(score: Int, streak: Int): SavedProgress {
        val current = load()
        prefs.edit()
            .putInt(KEY_INFINITE_BEST_SCORE, maxOf(current.infiniteBestScore, score))
            .putInt(KEY_INFINITE_BEST_STREAK, maxOf(current.infiniteBestStreak, streak))
            .apply()
        return load()
    }

    fun setDebugVectorsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEBUG_VECTORS, enabled).apply()
    }

    fun setHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply()
    }

    fun setAudioMuted(muted: Boolean) {
        prefs.edit().putBoolean(KEY_AUDIO_MUTED, muted).apply()
    }

    fun setParallaxEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PARALLAX_ENABLED, enabled).apply()
    }

    fun recordDailyCompletion(todayKey: Int, score: Int): SavedProgress {
        val prevKey = prefs.getInt(KEY_LAST_DAILY_KEY, 0)
        val prevStreak = prefs.getInt(KEY_DAILY_STREAK, 0)
        val prevBest = prefs.getInt(KEY_DAILY_BEST_SCORE, 0)
        val result = DailyChallengeHelper.recordCompletion(
            prevDateKey = prevKey,
            prevStreak = prevStreak,
            prevBestScore = prevBest,
            todayKey = todayKey,
            score = score
        )
        prefs.edit()
            .putInt(KEY_LAST_DAILY_KEY, result.dateKey)
            .putInt(KEY_DAILY_STREAK, result.streak)
            .putInt(KEY_DAILY_BEST_SCORE, result.bestScore)
            .apply()
        return load()
    }

    fun setLanguage(language: GameLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    fun setOnboardingMask(mask: Int) {
        prefs.edit().putInt(KEY_ONBOARDING_FLAGS_MASK, OnboardingFlags.sanitize(mask)).apply()
    }

    fun setSelectedTrail(trail: TrailStyle) {
        prefs.edit().putString(KEY_SELECTED_TRAIL, trail.id).apply()
    }

    fun setMedalsMask(mask: Int) {
        prefs.edit().putInt(KEY_MEDALS_MASK, MedalsHelper.sanitize(mask)).apply()
    }

    fun incrementVerifiedCustomCount(): SavedProgress {
        val next = (prefs.getInt(KEY_VERIFIED_CUSTOM_COUNT, 0).coerceAtLeast(0)) + 1
        prefs.edit().putInt(KEY_VERIFIED_CUSTOM_COUNT, next).apply()
        return load()
    }

    fun saveCustomDrafts(drafts: List<CustomDraftEntry>): SavedProgress {
        prefs.edit()
            .putString(KEY_CUSTOM_DRAFTS, LevelCodeCodec.serializeDraftsCompact(drafts))
            .apply()
        return load()
    }

    /**
     * Clears scores, stars, unlocked sectors, daily streaks, seed records, onboarding cues,
     * medals, verified custom count, custom drafts, and resets trail to default QUANTUM_CYAN.
     * Intentionally preserves language, audio mute, haptics, parallax, and debug vector preferences.
     */
    fun resetProgress(): SavedProgress {
        val editor = prefs.edit()
        for (level in CampaignLevels.all) {
            editor.remove(keyLevelScore(level.id))
            editor.remove(keyLevelStars(level.id))
        }
        editor.remove(KEY_LEVEL_BEST_STARS_COMPACT)
        editor.remove(KEY_UNLOCKED_LEVEL)
        editor.remove(KEY_CAMPAIGN_BEST_TOTAL)
        editor.remove(KEY_SEED_BEST_SCORES)
        editor.remove(KEY_INFINITE_BEST_SCORE)
        editor.remove(KEY_INFINITE_BEST_STREAK)
        editor.remove(KEY_LAST_DAILY_KEY)
        editor.remove(KEY_DAILY_STREAK)
        editor.remove(KEY_DAILY_BEST_SCORE)
        editor.remove(KEY_ONBOARDING_FLAGS_MASK)
        editor.remove(KEY_MEDALS_MASK)
        editor.remove(KEY_VERIFIED_CUSTOM_COUNT)
        editor.remove(KEY_CUSTOM_DRAFTS)
        editor.remove(KEY_SELECTED_TRAIL)
        editor.apply()
        return load()
    }

    private fun keyLevelScore(levelId: Int) = "level_${levelId}_best_score"
    private fun keyLevelStars(levelId: Int) = "level_${levelId}_best_stars"

    companion object {
        private const val PREFS_NAME = "grav_zero_local_prefs"
        private const val KEY_UNLOCKED_LEVEL = "unlocked_campaign_level"
        private const val KEY_CAMPAIGN_BEST_TOTAL = "campaign_best_total"
        private const val KEY_LEVEL_BEST_STARS_COMPACT = "level_best_stars_v1"
        private const val KEY_SEED_BEST_SCORES = "seed_best_scores_v1"
        private const val KEY_INFINITE_BEST_SCORE = "infinite_best_score"
        private const val KEY_INFINITE_BEST_STREAK = "infinite_best_streak"
        private const val KEY_DEBUG_VECTORS = "debug_vectors_enabled"
        private const val KEY_HAPTICS = "haptics_enabled"
        private const val KEY_AUDIO_MUTED = "audio_muted"
        private const val KEY_PARALLAX_ENABLED = "parallax_enabled"
        private const val KEY_LAST_DAILY_KEY = "last_daily_key"
        private const val KEY_DAILY_STREAK = "daily_streak"
        private const val KEY_DAILY_BEST_SCORE = "daily_best_score"
        private const val KEY_ONBOARDING_FLAGS_MASK = "onboarding_flags_mask"
        private const val KEY_SELECTED_TRAIL = "selected_trail_id"
        private const val KEY_MEDALS_MASK = "medals_mask_v1"
        private const val KEY_VERIFIED_CUSTOM_COUNT = "verified_custom_count_v1"
        private const val KEY_CUSTOM_DRAFTS = "custom_drafts_v1"
        private const val KEY_LANGUAGE = "ui_language"
        const val MAX_SEED_ENTRIES = 50

        internal fun parseSeedScores(raw: String?): LinkedHashMap<String, Int> {
            val map = LinkedHashMap<String, Int>()
            if (raw.isNullOrBlank()) return map
            for (token in raw.split(';')) {
                val sep = token.indexOf(':')
                if (sep <= 0 || sep >= token.lastIndex) continue
                val hex = token.substring(0, sep).trim().uppercase(Locale.US)
                val score = token.substring(sep + 1).trim().toIntOrNull() ?: continue
                if (SeedCodec.decode(hex) != null && score >= 0) {
                    map.remove(hex)
                    map[hex] = score
                }
            }
            while (map.size > MAX_SEED_ENTRIES) {
                map.remove(map.entries.first().key)
            }
            return map
        }

        internal fun serializeSeedScores(map: Map<String, Int>): String =
            map.entries.joinToString(";") { "${it.key}:${it.value}" }
    }
}
