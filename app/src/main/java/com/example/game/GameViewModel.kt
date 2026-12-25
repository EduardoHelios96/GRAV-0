package com.example.game

import android.app.Application
import android.content.Context
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.ProceduralAudioEngine
import com.example.engine.CustomDraftEntry
import com.example.engine.CustomLevelSpec
import com.example.engine.LevelCodeCodec
import com.example.engine.LevelDecodeError
import com.example.engine.LevelDecodeResult
import com.example.engine.MedalEvalInput
import com.example.engine.MedalsHelper
import com.example.engine.ParticleSnapshot
import com.example.engine.ParticleSystem
import com.example.engine.TrailStyle
import com.example.engine.validateCustomLevel
import com.example.physics.BodyType
import com.example.physics.FlightOutcome
import com.example.physics.ForceVectorSample
import com.example.physics.GravityPhysicsEngine
import com.example.physics.Projectile
import com.example.physics.ReplayEventTag
import com.example.physics.ReplayFrame
import com.example.physics.TrailPoint
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import com.example.sensor.ParallaxSensorController
import com.example.share.ShareCardPayload
import com.example.share.ShareCardRenderer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Coordinates immutable game states, orbital simulation, procedural PCM audio,
 * particle FX, Ghost Trail capture, sniper telemetry deltas, and local persistence.
 */
class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = GamePreferences(application)
    private val haptics = GameHaptics(application)
    private val initialProgress = preferences.load()
    private val audio = ProceduralAudioEngine(initialMuted = initialProgress.audioMuted)
    private val parallaxSensor = ParallaxSensorController(
        context = application,
        initialEnabled = initialProgress.parallaxEnabled
    )
    val parallaxOffset: StateFlow<Vec2> = parallaxSensor.offset
    private val particleSystem = ParticleSystem()

    private val initialDailyKey = DailyChallengeHelper.todayKey()
    private val _state = MutableStateFlow(
        GameState(
            progress = initialProgress,
            level = CampaignLevels.all.first(),
            lastTargetPosition = CampaignLevels.all.first().target.basePosition,
            dailyDateKey = initialDailyKey,
            dailySeedCode = DailyChallengeHelper.seedCodeForKey(initialDailyKey),
            dailyCompletedToday = initialProgress.lastDailyKey == initialDailyKey,
            dailyCurrentStreak = DailyChallengeHelper.displayStreak(
                lastCompletedKey = initialProgress.lastDailyKey,
                storedStreak = initialProgress.dailyStreak,
                todayKey = initialDailyKey
            )
        )
    )
    val state: StateFlow<GameState> = _state.asStateFlow()

    private var physicsAccumulator = 0f
    private var hitstopRemaining = 0f
    private var pendingPostHitPhase: PlayPhase? = null
    private var previewRebuildAccumulator = 0f
    private var trailWakeAccumulator = 0f
    private var lastTickPowerPct = -1

    // Active flight ghost capture buffer (committed on miss, cleared on win/level change)
    private val activeGhostBuffer = ArrayList<TrailPoint>(OrbitalTelemetryMath.GHOST_MAX_POINTS)
    private var activeLaunchAngleDeg = 0f
    private var activeLaunchPowerPct = 0
    private var activeLaunchDir = Vec2.ZERO

    // Active flight slow-mo replay capture buffer (strictly capped at MAX_REPLAY_FRAMES = 600)
    private val activeReplayBuffer = ArrayList<ReplayFrame>(WorldConfig.MAX_REPLAY_FRAMES)
    private var replayStepToggle = 0
    private var replayStartWorldTime = 0f
    private var replayCursor = 0f
    private var lastTriggeredReplayIdx = -1
    private var replayGrazeCount = 0
    private var replayEndHoldRemaining = 0f
    private var shotWarpedPortal = false
    private var shotGrazedRepulsor = false
    private var shotFlightElapsed = 0f

    // Reusable buffers for time-dependent body positions (zero per-step allocations at 120 FPS)
    private var bodyPosBuf0: Array<Vec2> = emptyArray()
    private var bodyPosBuf1: Array<Vec2> = emptyArray()

    fun onAppResume() {
        parallaxSensor.start()
        refreshDailyBadge()
    }

    fun onAppPause() {
        audio.onPause()
        parallaxSensor.stop()
    }

    override fun onCleared() {
        parallaxSensor.stop()
        audio.release()
        super.onCleared()
    }

    private fun ensureBodyBuffers(count: Int) {
        if (bodyPosBuf0.size != count) {
            bodyPosBuf0 = Array(count) { Vec2.ZERO }
            bodyPosBuf1 = Array(count) { Vec2.ZERO }
        }
    }

    private fun refreshDailyBadge(progress: SavedProgress = _state.value.progress) {
        val today = DailyChallengeHelper.todayKey()
        _state.update {
            it.copy(
                dailyDateKey = today,
                dailySeedCode = DailyChallengeHelper.seedCodeForKey(today),
                dailyCompletedToday = progress.lastDailyKey == today,
                dailyCurrentStreak = DailyChallengeHelper.displayStreak(
                    lastCompletedKey = progress.lastDailyKey,
                    storedStreak = progress.dailyStreak,
                    todayKey = today
                )
            )
        }
    }

    fun playUiTap() {
        audio.playUiTap()
    }

    fun onStarReveal(starIndex: Int) {
        audio.playStarReveal(starIndex)
    }

    fun openCampaignSelect() {
        audio.playUiTap()
        _state.update { it.copy(screen = GameScreen.CAMPAIGN_SELECT) }
    }

    fun navigateHome() {
        audio.playUiTap()
        resetTimingBuffers()
        activeGhostBuffer.clear()
        clearReplayState()
        particleSystem.clear()
        _state.update {
            it.copy(
                screen = GameScreen.HOME,
                phase = PlayPhase.AIMING,
                aimDragVector = null,
                aimTelemetry = null,
                previewPoints = emptyList(),
                ghostTrail = null,
                fx = ParticleSnapshot(),
                roundScore = null,
                isCampaignComplete = false,
                currentSeed = null,
                currentSeedCode = null,
                currentSeedBestScore = 0,
                showSeedDialog = false,
                seedInputError = false,
                replayFrames = emptyList(),
                replayProgress = 0f,
                replayPosition = null,
                replayVelocity = Vec2.ZERO,
                replayTrail = emptyList(),
                replaySimTime = 0f,
                isDailyChallenge = false,
                newlyUnlockedMedals = emptyList(),
                newlyUnlockedTrails = emptyList()
            )
        }
        refreshDailyBadge()
    }

    fun openHangar() {
        audio.playUiTap()
        _state.update { it.copy(screen = GameScreen.HANGAR) }
    }

    fun openSandbox() {
        audio.playUiTap()
        resetTimingBuffers()
        activeGhostBuffer.clear()
        clearReplayState()
        _state.update {
            it.copy(
                screen = GameScreen.SANDBOX,
                phase = PlayPhase.AIMING,
                aimDragVector = null,
                aimTelemetry = null,
                previewPoints = emptyList(),
                showImportCodeDialog = false,
                importCodeError = null,
                newlyUnlockedMedals = emptyList(),
                newlyUnlockedTrails = emptyList()
            )
        }
    }

    fun selectTrail(trail: TrailStyle) {
        val current = _state.value
        val unlocked = TrailStyle.isUnlocked(
            style = trail,
            totalStars = current.totalStarsEarned,
            dailyStreak = current.dailyCurrentStreak,
            verifiedCustomCount = current.progress.verifiedCustomCount
        )
        if (!unlocked) return
        audio.playUiTap()
        preferences.setSelectedTrail(trail)
        _state.update {
            it.copy(progress = it.progress.copy(selectedTrailId = trail.id))
        }
    }

    fun updateEditingSpec(newSpec: CustomLevelSpec) {
        val quantized = newSpec.quantized()
        _state.update { cur ->
            val nextRev = cur.editingRevision + 1
            cur.copy(
                editingSpec = quantized,
                editingRevision = nextRev,
                verifiedRevision = null,
                verifiedCustomCode = null
            )
        }
    }

    fun startNewSandboxDraft() {
        audio.playUiTap()
        _state.update { cur ->
            cur.copy(
                editingSpec = CustomLevelSpec.defaultStarter(),
                activeDraftId = null,
                editingRevision = cur.editingRevision + 1,
                verifiedRevision = null,
                verifiedCustomCode = null
            )
        }
    }

    fun loadSandboxDraft(draft: CustomDraftEntry) {
        val decoded = LevelCodeCodec.decode(draft.code)
        if (decoded is LevelDecodeResult.Success) {
            audio.playUiTap()
            _state.update { cur ->
                val nextRev = cur.editingRevision + 1
                cur.copy(
                    editingSpec = decoded.spec,
                    activeDraftId = draft.id,
                    editingRevision = nextRev,
                    verifiedRevision = if (draft.isVerified) nextRev else null,
                    verifiedCustomCode = if (draft.isVerified) decoded.normalizedCode else null
                )
            }
        }
    }

    fun deleteSandboxDraft(draftId: Int) {
        audio.playUiTap()
        val current = _state.value
        val updatedDrafts = current.progress.customDrafts.filterNot { it.id == draftId }
        val updatedProgress = preferences.saveCustomDrafts(updatedDrafts)
        _state.update { cur ->
            cur.copy(
                progress = updatedProgress,
                activeDraftId = if (cur.activeDraftId == draftId) null else cur.activeDraftId
            )
        }
    }

    fun openImportCodeDialog() {
        audio.playUiTap()
        _state.update { it.copy(showImportCodeDialog = true, importCodeError = null) }
    }

    fun dismissImportCodeDialog() {
        audio.playUiTap()
        _state.update { it.copy(showImportCodeDialog = false, importCodeError = null) }
    }

    fun clearImportCodeError() {
        if (_state.value.importCodeError != null) {
            _state.update { it.copy(importCodeError = null) }
        }
    }

    fun submitImportCode(raw: String): Boolean {
        return when (val result = LevelCodeCodec.decode(raw)) {
            is LevelDecodeResult.Success -> {
                audio.playUiTap()
                val cur = _state.value
                val nextRev = cur.editingRevision + 1
                val updatedDrafts = upsertDraft(cur.progress.customDrafts, cur.activeDraftId, result.normalizedCode, false)
                val updatedProgress = preferences.saveCustomDrafts(updatedDrafts.first)
                _state.update {
                    it.copy(
                        progress = updatedProgress,
                        editingSpec = result.spec,
                        activeDraftId = updatedDrafts.second,
                        editingRevision = nextRev,
                        verifiedRevision = null,
                        verifiedCustomCode = null,
                        showImportCodeDialog = false,
                        importCodeError = null
                    )
                }
                true
            }
            is LevelDecodeResult.Failure -> {
                _state.update { it.copy(importCodeError = result.error) }
                false
            }
        }
    }

    fun startSandboxClearCheck(): Boolean {
        val current = _state.value
        val spec = current.editingSpec.quantized()
        if (validateCustomLevel(spec) != null) return false
        audio.playUiTap()
        val encoded = LevelCodeCodec.encode(spec)
        val level = spec.toLevelDefinition(codeTag = "CUSTOM")
        resetTimingBuffers()
        activeGhostBuffer.clear()
        clearReplayState()
        ensureBodyBuffers(level.bodies.size)
        particleSystem.seedAmbientDust(level.bodies)
        _state.update {
            it.copy(
                screen = GameScreen.PLAYING,
                mode = GameMode.SANDBOX_TEST,
                level = level,
                phase = PlayPhase.AIMING,
                worldTimeSeconds = 0f,
                shotsThisLevel = 0,
                currentMultiplier = 1f,
                lastOutcome = FlightOutcome.FLYING,
                hitBodyTypeIsBlackHole = false,
                projectile = Projectile(position = level.launchPosition, velocity = Vec2.ZERO),
                trail = emptyList(),
                ghostTrail = null,
                aimDragVector = null,
                aimTelemetry = null,
                previewPoints = emptyList(),
                lastTargetPosition = level.target.positionAt(0f),
                lastAcceleration = Vec2.ZERO,
                lastForceSamples = emptyList(),
                fx = particleSystem.snapshot(),
                roundScore = null,
                screenShakeMagnitude = 0f,
                isCampaignComplete = false,
                nextSectorSubtitle = "",
                currentSeed = null,
                currentSeedCode = encoded,
                currentSeedBestScore = 0,
                replayFrames = emptyList(),
                replayProgress = 0f,
                replayPosition = null,
                replayVelocity = Vec2.ZERO,
                replayTrail = emptyList(),
                replaySimTime = 0f,
                isDailyChallenge = false,
                isSharingCard = false,
                activeOnboardingCueFlag = OnboardingFlags.FLAG_NONE,
                newlyUnlockedMedals = emptyList(),
                newlyUnlockedTrails = emptyList()
            )
        }
        return true
    }

    private fun upsertDraft(
        existing: List<CustomDraftEntry>,
        activeId: Int?,
        code: String,
        verified: Boolean
    ): Pair<List<CustomDraftEntry>, Int> {
        val list = existing.toMutableList()
        if (activeId != null) {
            val idx = list.indexOfFirst { it.id == activeId }
            if (idx >= 0) {
                list[idx] = CustomDraftEntry(id = activeId, code = code, isVerified = verified)
                return list.take(LevelCodeCodec.MAX_SAVED_DRAFTS) to activeId
            }
        }
        val nextId = ((list.maxOfOrNull { it.id } ?: 0) + 1).coerceAtLeast(1)
        list.add(0, CustomDraftEntry(id = nextId, code = code, isVerified = verified))
        return list.take(LevelCodeCodec.MAX_SAVED_DRAFTS) to nextId
    }

    fun startCampaignLevel(levelId: Int) {
        audio.playUiTap()
        val level = CampaignLevels.byId(levelId)
        val lang = _state.value.progress.language
        resetTimingBuffers()
        activeGhostBuffer.clear()
        clearReplayState()
        ensureBodyBuffers(level.bodies.size)
        particleSystem.seedAmbientDust(level.bodies)
        val cueFlag = OnboardingFlags.flagForSector(level.id)
        val shouldShowCue = cueFlag != OnboardingFlags.FLAG_NONE &&
            !OnboardingFlags.hasSeen(_state.value.progress.onboardingFlagsMask, cueFlag)
        _state.update {
            it.copy(
                screen = GameScreen.PLAYING,
                mode = GameMode.CAMPAIGN,
                level = level,
                phase = PlayPhase.AIMING,
                worldTimeSeconds = 0f,
                shotsThisLevel = 0,
                currentMultiplier = 1f,
                lastOutcome = FlightOutcome.FLYING,
                hitBodyTypeIsBlackHole = false,
                projectile = Projectile(position = level.launchPosition, velocity = Vec2.ZERO),
                trail = emptyList(),
                ghostTrail = null, // auto-clear on level change
                aimDragVector = null,
                aimTelemetry = null,
                previewPoints = emptyList(),
                lastTargetPosition = level.target.positionAt(0f),
                lastAcceleration = Vec2.ZERO,
                lastForceSamples = emptyList(),
                fx = particleSystem.snapshot(),
                roundScore = null,
                screenShakeMagnitude = 0f,
                isCampaignComplete = false,
                nextSectorSubtitle = buildNextSectorSubtitle(GameMode.CAMPAIGN, level.id, 0, lang),
                currentSeed = null,
                currentSeedCode = null,
                currentSeedBestScore = 0,
                showSeedDialog = false,
                seedInputError = false,
                replayFrames = emptyList(),
                replayProgress = 0f,
                replayPosition = null,
                replayVelocity = Vec2.ZERO,
                replayTrail = emptyList(),
                replaySimTime = 0f,
                isDailyChallenge = false,
                isSharingCard = false,
                activeOnboardingCueFlag = if (shouldShowCue) cueFlag else OnboardingFlags.FLAG_NONE,
                newlyUnlockedMedals = emptyList(),
                newlyUnlockedTrails = emptyList()
            )
        }
    }

    fun openSeedDialog() {
        audio.playUiTap()
        _state.update { it.copy(showSeedDialog = true, seedInputError = false) }
    }

    fun dismissSeedDialog() {
        audio.playUiTap()
        _state.update { it.copy(showSeedDialog = false, seedInputError = false) }
    }

    fun clearSeedInputError() {
        if (_state.value.seedInputError) {
            _state.update { it.copy(seedInputError = false) }
        }
    }

    fun submitSeedCode(raw: String): Boolean {
        val decoded = SeedCodec.decode(raw)
        if (decoded == null) {
            _state.update { it.copy(seedInputError = true) }
            return false
        }
        startInfiniteMode(explicitSeed = decoded)
        return true
    }

    fun startDailyChallenge() {
        val today = DailyChallengeHelper.todayKey()
        val dailySeed = DailyChallengeHelper.seedForKey(today)
        startInfiniteMode(explicitSeed = dailySeed, dailyKey = today)
    }

    fun startInfiniteMode(explicitSeed: Int? = null, dailyKey: Int? = null) {
        audio.playUiTap()
        val rootSeed = SeedCodec.mask24Bit(explicitSeed ?: SeedCodec.randomSeed())
        val seedCode = SeedCodec.encode(rootSeed)
        val bestForSeed = preferences.getSeedBestScore(rootSeed)
        val level = ProceduralLevelGenerator.generate(sectorNumber = 1, seed = rootSeed)
        val lang = _state.value.progress.language
        resetTimingBuffers()
        activeGhostBuffer.clear()
        clearReplayState()
        ensureBodyBuffers(level.bodies.size)
        particleSystem.seedAmbientDust(level.bodies)
        _state.update {
            it.copy(
                screen = GameScreen.PLAYING,
                mode = GameMode.INFINITE,
                level = level,
                phase = PlayPhase.AIMING,
                worldTimeSeconds = 0f,
                shotsThisLevel = 0,
                currentMultiplier = 1f,
                infiniteStreak = 0,
                infiniteRunScore = 0,
                lastOutcome = FlightOutcome.FLYING,
                hitBodyTypeIsBlackHole = false,
                projectile = Projectile(position = level.launchPosition, velocity = Vec2.ZERO),
                trail = emptyList(),
                ghostTrail = null,
                aimDragVector = null,
                aimTelemetry = null,
                previewPoints = emptyList(),
                lastTargetPosition = level.target.positionAt(0f),
                lastAcceleration = Vec2.ZERO,
                lastForceSamples = emptyList(),
                fx = particleSystem.snapshot(),
                roundScore = null,
                screenShakeMagnitude = 0f,
                isCampaignComplete = false,
                nextSectorSubtitle = buildNextSectorSubtitle(GameMode.INFINITE, level.id, 1, lang),
                currentSeed = rootSeed,
                currentSeedCode = seedCode,
                currentSeedBestScore = bestForSeed,
                showSeedDialog = false,
                seedInputError = false,
                replayFrames = emptyList(),
                replayProgress = 0f,
                replayPosition = null,
                replayVelocity = Vec2.ZERO,
                replayTrail = emptyList(),
                replaySimTime = 0f,
                isDailyChallenge = dailyKey != null,
                dailyDateKey = dailyKey ?: it.dailyDateKey,
                isSharingCard = false,
                activeOnboardingCueFlag = OnboardingFlags.FLAG_NONE,
                newlyUnlockedMedals = emptyList(),
                newlyUnlockedTrails = emptyList()
            )
        }
    }

    fun retryCurrentLevel() {
        audio.playUiTap()
        val current = _state.value
        resetTimingBuffers()
        activeGhostBuffer.clear()
        clearReplayState()
        particleSystem.seedAmbientDust(current.level.bodies)
        _state.update {
            it.copy(
                phase = PlayPhase.AIMING,
                lastOutcome = FlightOutcome.FLYING,
                hitBodyTypeIsBlackHole = false,
                projectile = Projectile(position = current.level.launchPosition, velocity = Vec2.ZERO),
                trail = emptyList(),
                // Preserve ghostTrail so player sees their previous failed shot when retrying!
                aimDragVector = null,
                aimTelemetry = null,
                previewPoints = emptyList(),
                lastTargetPosition = current.level.target.positionAt(it.worldTimeSeconds),
                lastAcceleration = Vec2.ZERO,
                lastForceSamples = emptyList(),
                fx = particleSystem.snapshot(),
                roundScore = null,
                currentMultiplier = 1f,
                screenShakeMagnitude = 0f,
                replayFrames = emptyList(),
                replayProgress = 0f,
                replayPosition = null,
                replayVelocity = Vec2.ZERO,
                replayTrail = emptyList(),
                newlyUnlockedMedals = emptyList(),
                newlyUnlockedTrails = emptyList()
            )
        }
    }

    fun startWinningReplay() {
        val current = _state.value
        val frames = current.replayFrames
        if (current.phase != PlayPhase.VICTORY_SCREEN || frames.size < 2) return
        audio.playUiTap()
        replayCursor = 0f
        lastTriggeredReplayIdx = -1
        replayGrazeCount = 0
        replayEndHoldRemaining = REPLAY_END_HOLD_SECONDS
        particleSystem.seedAmbientDust(current.level.bodies)
        val first = frames.first()
        _state.update {
            it.copy(
                phase = PlayPhase.REPLAYING,
                replayProgress = 0f,
                replayPosition = first.position,
                replayVelocity = first.velocity,
                replayTrail = listOf(TrailPoint(first.position, isJumpBreak = false)),
                replaySimTime = first.simTime,
                lastTargetPosition = it.level.target.positionAt(first.simTime),
                fx = particleSystem.snapshot(),
                screenShakeMagnitude = 0f
            )
        }
    }

    fun skipReplay() {
        val current = _state.value
        if (current.phase != PlayPhase.REPLAYING) return
        audio.onPause()
        audio.playUiTap()
        replayCursor = 0f
        lastTriggeredReplayIdx = -1
        replayEndHoldRemaining = 0f
        _state.update {
            it.copy(
                phase = PlayPhase.VICTORY_SCREEN,
                replayProgress = 1f,
                replayPosition = null,
                replayVelocity = Vec2.ZERO,
                replayTrail = emptyList()
            )
        }
    }

    fun nextLevel() {
        audio.playUiTap()
        val current = _state.value
        when (current.mode) {
            GameMode.CAMPAIGN -> {
                val nextId = current.level.id + 1
                if (nextId <= CampaignLevels.all.size) {
                    startCampaignLevel(nextId)
                } else {
                    _state.update { it.copy(isCampaignComplete = true, ghostTrail = null) }
                }
            }
            GameMode.INFINITE -> {
                val nextNumber = current.infiniteStreak + 1
                val rootSeed = current.currentSeed ?: SeedCodec.randomSeed()
                val waveSeed = SeedCodec.deriveWaveSeed(rootSeed, nextNumber)
                val nextLevel = ProceduralLevelGenerator.generate(sectorNumber = nextNumber, seed = waveSeed)
                resetTimingBuffers()
                activeGhostBuffer.clear()
                clearReplayState()
                particleSystem.seedAmbientDust(nextLevel.bodies)
                _state.update {
                    it.copy(
                        level = nextLevel,
                        phase = PlayPhase.AIMING,
                        worldTimeSeconds = 0f,
                        shotsThisLevel = 0,
                        currentMultiplier = 1f,
                        lastOutcome = FlightOutcome.FLYING,
                        hitBodyTypeIsBlackHole = false,
                        projectile = Projectile(position = nextLevel.launchPosition, velocity = Vec2.ZERO),
                        trail = emptyList(),
                        ghostTrail = null,
                        aimDragVector = null,
                        aimTelemetry = null,
                        previewPoints = emptyList(),
                        lastTargetPosition = nextLevel.target.positionAt(0f),
                        lastAcceleration = Vec2.ZERO,
                        lastForceSamples = emptyList(),
                        fx = particleSystem.snapshot(),
                        roundScore = null,
                        screenShakeMagnitude = 0f,
                        nextSectorSubtitle = buildNextSectorSubtitle(
                            GameMode.INFINITE,
                            nextLevel.id,
                            nextNumber,
                            it.progress.language
                        ),
                        replayFrames = emptyList(),
                        replayProgress = 0f,
                        replayPosition = null,
                        replayVelocity = Vec2.ZERO,
                        replayTrail = emptyList(),
                        newlyUnlockedMedals = emptyList(),
                        newlyUnlockedTrails = emptyList()
                    )
                }
            }
            GameMode.SANDBOX_TEST -> {
                openSandbox()
            }
        }
    }

    fun toggleDebugVectors() {
        audio.playUiTap()
        val nextValue = !_state.value.progress.debugVectorsEnabled
        preferences.setDebugVectorsEnabled(nextValue)
        _state.update {
            it.copy(progress = it.progress.copy(debugVectorsEnabled = nextValue))
        }
    }

    fun toggleHaptics() {
        audio.playUiTap()
        val nextValue = !_state.value.progress.hapticsEnabled
        preferences.setHapticsEnabled(nextValue)
        _state.update {
            it.copy(progress = it.progress.copy(hapticsEnabled = nextValue))
        }
    }

    fun toggleParallax() {
        audio.playUiTap()
        val nextValue = !_state.value.progress.parallaxEnabled
        preferences.setParallaxEnabled(nextValue)
        parallaxSensor.setEnabled(nextValue)
        _state.update {
            it.copy(progress = it.progress.copy(parallaxEnabled = nextValue))
        }
    }

    fun toggleMute() {
        val nextMuted = !_state.value.progress.audioMuted
        preferences.setAudioMuted(nextMuted)
        audio.setMuted(nextMuted)
        if (!nextMuted) audio.playUiTap()
        _state.update {
            it.copy(progress = it.progress.copy(audioMuted = nextMuted))
        }
    }

    fun toggleLanguage() {
        audio.playUiTap()
        val nextLang = if (_state.value.progress.language == GameLanguage.ES) {
            GameLanguage.EN
        } else {
            GameLanguage.ES
        }
        preferences.setLanguage(nextLang)
        _state.update {
            it.copy(
                progress = it.progress.copy(language = nextLang),
                nextSectorSubtitle = buildNextSectorSubtitle(
                    it.mode,
                    it.level.id,
                    it.infiniteStreak,
                    nextLang
                )
            )
        }
    }

    fun resetAllProgress() {
        audio.playUiTap()
        val cleared = preferences.resetProgress()
        val today = DailyChallengeHelper.todayKey()
        activeGhostBuffer.clear()
        clearReplayState()
        _state.update {
            it.copy(
                progress = cleared,
                ghostTrail = null,
                currentSeedBestScore = 0,
                dailyDateKey = today,
                dailySeedCode = DailyChallengeHelper.seedCodeForKey(today),
                dailyCompletedToday = false,
                dailyCurrentStreak = 0,
                isSharingCard = false,
                activeOnboardingCueFlag = OnboardingFlags.FLAG_NONE,
                editingSpec = CustomLevelSpec.defaultStarter(),
                activeDraftId = null,
                editingRevision = it.editingRevision + 1,
                verifiedRevision = null,
                verifiedCustomCode = null,
                newlyUnlockedMedals = emptyList(),
                newlyUnlockedTrails = emptyList()
            )
        }
    }

    fun shareSandboxCard(activityContext: Context) {
        val current = _state.value
        val code = current.verifiedCustomCode ?: return
        if (!current.isSandboxVerified || current.isSharingCard) return
        val copy = GameStrings.of(current.progress.language)
        val level = current.editingSpec.toLevelDefinition(codeTag = "CUSTOM")
        val badge = "${copy.sandboxCustomShareTag} · $code"
        val trailStyle = current.activeTrailStyle
        val winningPath = if (current.replayFrames.size >= 2) {
            current.replayFrames.map { TrailPoint(it.position, isJumpBreak = it.isJumpBreak) }
        } else {
            emptyList()
        }
        val payload = ShareCardPayload(
            level = level,
            modeBadge = badge,
            score = current.roundScore?.totalPoints ?: 0,
            stars = current.roundScore?.stars ?: 3,
            grazeCount = current.roundScore?.grazeCount ?: 0,
            bounceCount = current.roundScore?.bounceCount ?: 0,
            multiplier = current.roundScore?.multiplier ?: 1f,
            winningPath = winningPath,
            simTimeAtEnd = 0f,
            targetPositionAtEnd = level.target.basePosition,
            scoreLabel = copy.scoreLabel,
            comboLabel = copy.comboLabel,
            grazeLabel = copy.grazeBonus,
            bounceLabel = copy.bounceBonus,
            footerText = copy.shareCardFooter,
            shareSubject = "GRAV-0 — $badge",
            shareText = "GRAV-0 $badge",
            chooserTitle = copy.shareCardChooser,
            trailPrimaryArgb = trailStyle.primaryHex.toInt(),
            trailGlowArgb = trailStyle.glowHex.toInt(),
            trailCoreArgb = trailStyle.coreHex.toInt()
        )
        launchShareCardRender(activityContext, payload, copy.shareCardError)
    }

    fun shareVictoryCard(activityContext: Context) {
        val current = _state.value
        val breakdown = current.roundScore ?: return
        if (current.isSharingCard) return

        audio.playUiTap()
        val copy = GameStrings.of(current.progress.language)
        val lang = current.progress.language
        val title = if (lang == GameLanguage.ES) current.level.titleEs else current.level.titleEn
        val modeBadge = when {
            current.mode == GameMode.SANDBOX_TEST -> {
                val c = current.verifiedCustomCode ?: current.currentSeedCode ?: "G0L"
                "${copy.sandboxCustomShareTag} · $c"
            }
            current.isDailyChallenge -> "${copy.shareCardDailyBadge} · ${current.currentSeedCode ?: current.dailySeedCode}"
            current.mode == GameMode.INFINITE && current.currentSeedCode != null -> current.currentSeedCode
            else -> "${current.level.code} · $title"
        }
        val winningPath = if (current.replayFrames.size >= 2) {
            current.replayFrames.map { TrailPoint(it.position, isJumpBreak = it.isJumpBreak) }
        } else {
            current.trail
        }
        val simTimeAtEnd = current.replayFrames.lastOrNull()?.simTime ?: current.worldTimeSeconds
        val shareText = when {
            current.mode == GameMode.SANDBOX_TEST -> "GRAV-0 $modeBadge — ${breakdown.totalPoints} pts"
            current.isDailyChallenge -> "GRAV-0 ${copy.shareCardDailyBadge} ${current.currentSeedCode ?: current.dailySeedCode} — ${breakdown.totalPoints} pts"
            current.mode == GameMode.INFINITE && current.currentSeedCode != null -> "GRAV-0 ${current.currentSeedCode} — ${breakdown.totalPoints} pts"
            else -> "GRAV-0 ${current.level.code} ($title) — ${breakdown.totalPoints} pts"
        }
        val trailStyle = current.activeTrailStyle

        val payload = ShareCardPayload(
            level = current.level,
            modeBadge = modeBadge,
            score = breakdown.totalPoints,
            stars = breakdown.stars,
            grazeCount = breakdown.grazeCount,
            bounceCount = breakdown.bounceCount,
            multiplier = breakdown.multiplier,
            winningPath = winningPath,
            simTimeAtEnd = simTimeAtEnd,
            targetPositionAtEnd = current.lastTargetPosition,
            scoreLabel = copy.scoreLabel,
            comboLabel = copy.comboLabel,
            grazeLabel = copy.grazeBonus,
            bounceLabel = copy.bounceBonus,
            footerText = copy.shareCardFooter,
            shareSubject = "GRAV-0 — $modeBadge",
            shareText = shareText,
            chooserTitle = copy.shareCardChooser,
            trailPrimaryArgb = trailStyle.primaryHex.toInt(),
            trailGlowArgb = trailStyle.glowHex.toInt(),
            trailCoreArgb = trailStyle.coreHex.toInt()
        )
        launchShareCardRender(activityContext, payload, copy.shareCardError)
    }

    private fun launchShareCardRender(
        activityContext: Context,
        payload: ShareCardPayload,
        errorMessage: String
    ) {
        _state.update { it.copy(isSharingCard = true) }
        val appContext = getApplication<Application>()
        viewModelScope.launch {
            try {
                val pngFile = ShareCardRenderer.renderAndSave(appContext, payload)
                val launched = ShareCardRenderer.launchShareIntent(activityContext, pngFile, payload)
                if (!launched) {
                    Toast.makeText(appContext, errorMessage, Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(appContext, errorMessage, Toast.LENGTH_SHORT).show()
            } finally {
                _state.update { it.copy(isSharingCard = false) }
            }
        }
    }

    private fun dismissActiveOnboardingCueIfNeeded() {
        val current = _state.value
        val activeFlag = current.activeOnboardingCueFlag
        if (activeFlag == OnboardingFlags.FLAG_NONE) return
        val nextMask = OnboardingFlags.markSeen(current.progress.onboardingFlagsMask, activeFlag)
        preferences.setOnboardingMask(nextMask)
        _state.update {
            it.copy(
                progress = it.progress.copy(onboardingFlagsMask = nextMask),
                activeOnboardingCueFlag = OnboardingFlags.FLAG_NONE
            )
        }
    }

    fun updateAim(pointerWorldPos: Vec2) {
        val current = _state.value
        if (current.screen != GameScreen.PLAYING || current.phase != PlayPhase.AIMING) return
        if (current.activeOnboardingCueFlag != OnboardingFlags.FLAG_NONE) {
            dismissActiveOnboardingCueIfNeeded()
        }

        val drag = (pointerWorldPos - current.level.launchPosition)
            .clampMagnitude(WorldConfig.MAX_DRAG_DISTANCE)
        val telemetry = OrbitalTelemetryMath.computeTelemetry(
            dragFromAnchor = drag,
            launchPosition = current.level.launchPosition,
            ghost = current.ghostTrail
        )
        val velocity = if (telemetry.isBelowThreshold) null else GravityPhysicsEngine.computeLaunchVelocity(drag)
        val preview = if (velocity != null) {
            GravityPhysicsEngine.predictTrajectoryPoints(
                initialVelocity = velocity,
                level = current.level,
                worldTimeSeconds = current.worldTimeSeconds
            )
        } else {
            emptyList()
        }
        val (accel, forceSamples) = GravityPhysicsEngine.computeGravity(
            position = current.level.launchPosition,
            bodies = current.level.bodies,
            simTime = current.worldTimeSeconds
        )

        if (!telemetry.isBelowThreshold && abs(telemetry.powerPct - lastTickPowerPct) >= 5) {
            lastTickPowerPct = telemetry.powerPct
            audio.playAimTick(telemetry.powerPct / 100f)
        }

        _state.update {
            it.copy(
                aimDragVector = drag,
                aimTelemetry = telemetry,
                previewPoints = preview,
                lastAcceleration = accel,
                lastForceSamples = forceSamples
            )
        }
    }

    fun cancelAim() {
        lastTickPowerPct = -1
        _state.update { it.copy(aimDragVector = null, aimTelemetry = null, previewPoints = emptyList()) }
    }

    fun releaseShot() {
        val current = _state.value
        if (current.screen != GameScreen.PLAYING || current.phase != PlayPhase.AIMING) return
        val drag = current.aimDragVector ?: return
        val telemetry = current.aimTelemetry ?: OrbitalTelemetryMath.computeTelemetry(
            drag,
            current.level.launchPosition,
            current.ghostTrail
        )
        if (telemetry.isBelowThreshold) {
            cancelAim()
            return
        }
        val velocity = GravityPhysicsEngine.computeLaunchVelocity(drag) ?: run {
            cancelAim()
            return
        }

        // Start recording new ghost trail and slow-mo replay candidates for this flight
        activeGhostBuffer.clear()
        OrbitalTelemetryMath.appendGhostSample(
            activeGhostBuffer,
            TrailPoint(current.level.launchPosition, isJumpBreak = false)
        )
        clearReplayState()
        // Lock launchSimTime so live flight & trajectory preview stay bit-for-bit synced
        val launchSimTime = current.worldTimeSeconds
        replayStartWorldTime = launchSimTime
        OrbitalTelemetryMath.appendReplayFrame(
            activeReplayBuffer,
            ReplayFrame(
                position = current.level.launchPosition,
                velocity = velocity,
                isJumpBreak = false,
                eventTag = ReplayEventTag.NONE,
                simTime = launchSimTime
            )
        )
        activeLaunchAngleDeg = telemetry.angleDeg
        activeLaunchPowerPct = telemetry.powerPct
        activeLaunchDir = (-drag).normalized()

        physicsAccumulator = 0f
        trailWakeAccumulator = 0f
        lastTickPowerPct = -1
        shotWarpedPortal = false
        shotGrazedRepulsor = false
        shotFlightElapsed = 0f
        haptics.vibrateLaunch(current.progress.hapticsEnabled)
        audio.playLaunch()
        particleSystem.emitLaunchBurst(current.level.launchPosition)

        _state.update {
            it.copy(
                phase = PlayPhase.FLYING,
                shotsThisLevel = it.shotsThisLevel + 1,
                aimDragVector = null,
                aimTelemetry = null,
                previewPoints = emptyList(),
                projectile = Projectile(
                    position = it.level.launchPosition,
                    velocity = velocity,
                    elapsedTime = 0f
                ),
                trail = listOf(TrailPoint(it.level.launchPosition, isJumpBreak = false)),
                fx = particleSystem.snapshot(),
                screenShakeMagnitude = 4.5f,
                replayFrames = emptyList(),
                replayProgress = 0f,
                replayPosition = null,
                replayVelocity = Vec2.ZERO,
                replayTrail = emptyList()
            )
        }
    }

    fun onFrame(rawDtSeconds: Float) {
        val dt = rawDtSeconds.coerceIn(0f, WorldConfig.MAX_FRAME_DT)
        if (dt <= 0f) return

        val current = _state.value
        if (current.screen != GameScreen.PLAYING) return

        val nextShake = (current.screenShakeMagnitude - dt * 38f).coerceAtLeast(0f)
        particleSystem.step(dt, current.level.bodies)

        when (current.phase) {
            PlayPhase.AIMING -> {
                val nextWorldTime = current.worldTimeSeconds + dt
                val targetPos = current.level.target.positionAt(nextWorldTime)
                previewRebuildAccumulator += dt
                val hasDynamicMotion = current.level.target.moveAmplitude > 0f ||
                    current.level.bodies.any { it.orbit != null }
                val updatedPreview = if (
                    current.aimDragVector != null &&
                    hasDynamicMotion &&
                    previewRebuildAccumulator >= 0.033f
                ) {
                    previewRebuildAccumulator = 0f
                    val vel = GravityPhysicsEngine.computeLaunchVelocity(current.aimDragVector)
                    if (vel != null) {
                        GravityPhysicsEngine.predictTrajectoryPoints(
                            initialVelocity = vel,
                            level = current.level,
                            worldTimeSeconds = nextWorldTime
                        )
                    } else current.previewPoints
                } else {
                    current.previewPoints
                }
                _state.update {
                    it.copy(
                        worldTimeSeconds = nextWorldTime,
                        lastTargetPosition = targetPos,
                        previewPoints = updatedPreview,
                        fx = particleSystem.snapshot(),
                        screenShakeMagnitude = nextShake
                    )
                }
            }

            PlayPhase.CELESTIAL_HIT -> {
                hitstopRemaining -= dt
                if (hitstopRemaining <= 0f) {
                    val destination = pendingPostHitPhase ?: PlayPhase.DEFEAT
                    pendingPostHitPhase = null
                    _state.update {
                        it.copy(
                            phase = destination,
                            fx = particleSystem.snapshot(),
                            screenShakeMagnitude = nextShake
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            fx = particleSystem.snapshot(),
                            screenShakeMagnitude = nextShake
                        )
                    }
                }
            }

            PlayPhase.VICTORY_SCREEN, PlayPhase.DEFEAT -> {
                _state.update {
                    it.copy(
                        worldTimeSeconds = it.worldTimeSeconds + dt,
                        lastTargetPosition = it.level.target.positionAt(it.worldTimeSeconds + dt),
                        fx = particleSystem.snapshot(),
                        screenShakeMagnitude = nextShake
                    )
                }
            }

            PlayPhase.REPLAYING -> stepReplayPlayback(current, dt, nextShake)

            PlayPhase.FLYING -> stepFlyingSimulation(current, dt, nextShake)
        }
    }

    private fun stepReplayPlayback(
        current: GameState,
        dt: Float,
        shake: Float
    ) {
        val frames = current.replayFrames
        if (frames.size < 2) {
            skipReplay()
            return
        }

        val lastIndex = frames.size - 1
        replayCursor = (replayCursor + dt * REPLAY_SAMPLE_RATE_HZ * REPLAY_SPEED_SCALE)
            .coerceAtMost(lastIndex.toFloat())
        val baseIdx = replayCursor.toInt().coerceIn(0, lastIndex)
        val frac = (replayCursor - baseIdx).coerceIn(0f, 1f)
        var nextShake = shake

        // Fire audio cues strictly once per crossed frame
        for (i in (lastTriggeredReplayIdx + 1)..baseIdx) {
            val frame = frames[i]
            when (frame.eventTag) {
                ReplayEventTag.GRAZE -> {
                    replayGrazeCount += 1
                    val nearRepulsor = current.level.bodies.any { body ->
                        body.type == BodyType.REPULSOR &&
                            GravityPhysicsEngine.bodyPositionAt(body, frame.simTime)
                                .distanceTo(frame.position) <= body.slingshotBonusRadius + 24f
                    }
                    if (nearRepulsor) {
                        audio.playRepulsorGraze(replayGrazeCount)
                    } else {
                        audio.playGraze(replayGrazeCount)
                    }
                    nextShake = maxOf(nextShake, 4.5f)
                }
                ReplayEventTag.WARP -> {
                    audio.playPortalWarp()
                    nextShake = maxOf(nextShake, 5.5f)
                }
                ReplayEventTag.HIT -> {
                    audio.playVictoryHit()
                    particleSystem.emitTargetHitBurst(frame.position)
                    nextShake = maxOf(nextShake, 12f)
                }
                ReplayEventTag.NONE -> Unit
            }
        }
        lastTriggeredReplayIdx = baseIdx

        // Linear interpolation for pos, vel, and simTime — snapping cleanly across jump-break warps
        val currFrame = frames[baseIdx]
        val nextFrame = frames[(baseIdx + 1).coerceAtMost(lastIndex)]
        val interpPos: Vec2
        val interpVel: Vec2
        val interpSimTime: Float
        val tipIsBreak: Boolean
        if (baseIdx < lastIndex && nextFrame.isJumpBreak) {
            interpPos = currFrame.position
            interpVel = currFrame.velocity
            interpSimTime = currFrame.simTime
            tipIsBreak = false
        } else if (baseIdx < lastIndex) {
            interpPos = currFrame.position + (nextFrame.position - currFrame.position) * frac
            interpVel = currFrame.velocity + (nextFrame.velocity - currFrame.velocity) * frac
            interpSimTime = currFrame.simTime + (nextFrame.simTime - currFrame.simTime) * frac
            tipIsBreak = false
        } else {
            interpPos = currFrame.position
            interpVel = currFrame.velocity
            interpSimTime = currFrame.simTime
            tipIsBreak = currFrame.isJumpBreak
        }

        val visibleTrail = ArrayList<TrailPoint>(baseIdx + 2)
        for (i in 0..baseIdx) {
            val f = frames[i]
            visibleTrail.add(TrailPoint(f.position, isJumpBreak = f.isJumpBreak))
        }
        if (baseIdx < lastIndex) {
            visibleTrail.add(TrailPoint(interpPos, isJumpBreak = tipIsBreak))
        }

        val targetPos = current.level.target.positionAt(interpSimTime)

        if (replayCursor >= lastIndex.toFloat()) {
            replayEndHoldRemaining -= dt
            if (replayEndHoldRemaining <= 0f) {
                _state.update {
                    it.copy(
                        phase = PlayPhase.VICTORY_SCREEN,
                        replayProgress = 1f,
                        replayPosition = null,
                        replayVelocity = Vec2.ZERO,
                        replayTrail = emptyList(),
                        lastTargetPosition = targetPos,
                        fx = particleSystem.snapshot(),
                        screenShakeMagnitude = nextShake
                    )
                }
                return
            }
        }

        _state.update {
            it.copy(
                worldTimeSeconds = it.worldTimeSeconds + dt * REPLAY_SPEED_SCALE,
                replayProgress = (replayCursor / lastIndex.toFloat()).coerceIn(0f, 1f),
                replayPosition = interpPos,
                replayVelocity = interpVel,
                replayTrail = visibleTrail,
                replaySimTime = interpSimTime,
                lastTargetPosition = targetPos,
                fx = particleSystem.snapshot(),
                screenShakeMagnitude = nextShake
            )
        }
    }

    private fun stepFlyingSimulation(
        current: GameState,
        dt: Float,
        shake: Float
    ) {
        physicsAccumulator = (physicsAccumulator + dt).coerceAtMost(WorldConfig.MAX_FRAME_DT * 2f)
        trailWakeAccumulator += dt

        var projectile = current.projectile
        var worldTime = current.worldTimeSeconds
        var multiplier = current.currentMultiplier
        var targetPos = current.lastTargetPosition
        var lastAccel = current.lastAcceleration
        var lastSamples = current.lastForceSamples
        var nextShake = shake
        val trail = current.trail.toMutableList()
        val copy = GameStrings.of(current.progress.language)

        ensureBodyBuffers(current.level.bodies.size)
        while (physicsAccumulator >= WorldConfig.FIXED_DT) {
            physicsAccumulator -= WorldConfig.FIXED_DT
            val result = GravityPhysicsEngine.step(
                projectile = projectile,
                level = current.level,
                dt = WorldConfig.FIXED_DT,
                worldTimeSeconds = worldTime,
                posBuffer0 = bodyPosBuf0,
                posBuffer1 = bodyPosBuf1
            )
            projectile = result.projectile
            worldTime += WorldConfig.FIXED_DT
            shotFlightElapsed += WorldConfig.FIXED_DT
            targetPos = result.targetPosition
            lastAccel = result.resultantAcceleration
            lastSamples = result.forceSamples

            val pointBreak = result.isJumpBreak
            if (trail.isEmpty() || pointBreak || trail.last().position.distanceSquaredTo(projectile.position) >= 32f) {
                trail.add(TrailPoint(projectile.position, isJumpBreak = pointBreak))
                if (trail.size > MAX_TRAIL_POINTS) trail.removeAt(0)
            }
            OrbitalTelemetryMath.appendGhostSample(
                activeGhostBuffer,
                TrailPoint(projectile.position, isJumpBreak = pointBreak)
            )

            var stepEventTag = ReplayEventTag.NONE
            if (result.warpedPortal != null) {
                shotWarpedPortal = true
                stepEventTag = ReplayEventTag.WARP
                nextShake = maxOf(nextShake, 6.5f)
                haptics.vibrateGraze(current.progress.hapticsEnabled)
                audio.playPortalWarp()
            }

            for (grazed in result.newGrazedBodies) {
                multiplier += 0.5f
                nextShake = maxOf(nextShake, 5.5f)
                haptics.vibrateGraze(current.progress.hapticsEnabled)
                if (grazed.type == BodyType.REPULSOR) {
                    shotGrazedRepulsor = true
                    audio.playRepulsorGraze(projectile.grazedBodyIds.size)
                } else {
                    audio.playGraze(projectile.grazedBodyIds.size)
                }
                if (stepEventTag == ReplayEventTag.NONE) stepEventTag = ReplayEventTag.GRAZE
                particleSystem.emitOrbitalGraze(
                    origin = projectile.position,
                    body = grazed,
                    calloutText = "${copy.grazeBonus} +250"
                )
            }

            if (result.bouncedWall != null) {
                multiplier += 0.25f
                nextShake = maxOf(nextShake, 9.5f)
                haptics.vibrateBounce(current.progress.hapticsEnabled)
                audio.playRicochet()
                particleSystem.emitRicochet(
                    origin = projectile.position,
                    calloutText = "${copy.bounceBonus} +200"
                )
            }

            replayStepToggle = (replayStepToggle + 1) % 2
            val isTerminal = result.outcome != FlightOutcome.FLYING
            val forceReplaySample = isTerminal || pointBreak || stepEventTag != ReplayEventTag.NONE
            if (forceReplaySample || replayStepToggle == 0) {
                val tag = if (result.outcome == FlightOutcome.HIT_TARGET) ReplayEventTag.HIT else stepEventTag
                val frame = ReplayFrame(
                    position = if (isTerminal) (result.hitPosition ?: projectile.position) else projectile.position,
                    velocity = projectile.velocity,
                    isJumpBreak = pointBreak,
                    eventTag = tag,
                    simTime = worldTime
                )
                if (activeReplayBuffer.size >= WorldConfig.MAX_REPLAY_FRAMES && result.outcome == FlightOutcome.HIT_TARGET) {
                    activeReplayBuffer[activeReplayBuffer.lastIndex] = frame
                } else {
                    OrbitalTelemetryMath.appendReplayFrame(activeReplayBuffer, frame)
                }
            }

            if (isTerminal) {
                handleTerminalOutcome(
                    current = current,
                    outcome = result.outcome,
                    hitPosition = result.hitPosition ?: projectile.position,
                    hitBodyType = result.hitBody?.type,
                    projectile = projectile,
                    worldTime = worldTime,
                    targetPos = targetPos,
                    multiplier = multiplier,
                    lastAccel = lastAccel,
                    lastSamples = lastSamples,
                    trail = trail
                )
                return
            }
        }

        if (trailWakeAccumulator >= 0.024f) {
            trailWakeAccumulator = 0f
            particleSystem.emitTrailWake(projectile.position, projectile.velocity)
        }

        _state.update {
            it.copy(
                worldTimeSeconds = worldTime,
                projectile = projectile,
                currentMultiplier = multiplier,
                trail = trail,
                lastTargetPosition = targetPos,
                lastAcceleration = lastAccel,
                lastForceSamples = lastSamples,
                fx = particleSystem.snapshot(),
                screenShakeMagnitude = nextShake
            )
        }
    }

    private fun handleTerminalOutcome(
        current: GameState,
        outcome: FlightOutcome,
        hitPosition: Vec2,
        hitBodyType: BodyType?,
        projectile: Projectile,
        worldTime: Float,
        targetPos: Vec2,
        multiplier: Float,
        lastAccel: Vec2,
        lastSamples: List<ForceVectorSample>,
        trail: List<TrailPoint>
    ) {
        physicsAccumulator = 0f

        if (outcome == FlightOutcome.HIT_TARGET) {
            haptics.vibrateWin(current.progress.hapticsEnabled)
            audio.playVictoryHit()
            activeGhostBuffer.clear()

            val basePoints = 500
            val grazeCount = projectile.grazedBodyIds.size
            val grazePoints = grazeCount * 250
            val bounceCount = projectile.bounces
            val bouncePoints = bounceCount * 200
            val firstTryBonus = if (current.shotsThisLevel == 1) 300 else 0
            val rawTotal = basePoints + grazePoints + bouncePoints + firstTryBonus
            val finalPoints = kotlin.math.round(rawTotal * multiplier).toInt()

            val stars = when {
                current.shotsThisLevel == 1 && (grazeCount >= 1 || bounceCount >= 1) -> 3
                current.shotsThisLevel == 1 -> 2
                else -> 1
            }

            var updatedProgress = current.progress
            var nextStreak = current.infiniteStreak
            var nextRunScore = current.infiniteRunScore
            var isNewRecord = false
            var campaignCleared = false

            var updatedSeedBest = current.currentSeedBestScore
            var nextVerifiedRevision = current.verifiedRevision
            var nextVerifiedCode = current.verifiedCustomCode
            var nextDraftId = current.activeDraftId
            val prevTotalStars = SectorMasteryHelper.totalStars(current.progress.levelBestStars)
            val prevTrails = TrailStyle.unlockedSet(
                totalStars = prevTotalStars,
                dailyStreak = current.dailyCurrentStreak,
                verifiedCustomCount = current.progress.verifiedCustomCount
            )
            when (current.mode) {
                GameMode.CAMPAIGN -> {
                    val prevBest = current.progress.levelBestScores[current.level.id] ?: 0
                    isNewRecord = finalPoints > prevBest
                    updatedProgress = preferences.recordCampaignClear(current.level.id, finalPoints, stars)
                    campaignCleared = current.level.id == CampaignLevels.all.size
                }
                GameMode.INFINITE -> {
                    nextStreak += 1
                    nextRunScore += finalPoints
                    isNewRecord = nextRunScore > current.progress.infiniteBestScore
                    updatedProgress = preferences.recordInfiniteProgress(nextRunScore, nextStreak)
                    current.currentSeed?.let { seed ->
                        updatedProgress = preferences.recordSeedBestScore(seed, nextRunScore)
                        updatedSeedBest = maxOf(updatedSeedBest, nextRunScore)
                    }
                    if (current.isDailyChallenge) {
                        val dailyKey = current.dailyDateKey ?: DailyChallengeHelper.todayKey()
                        updatedProgress = preferences.recordDailyCompletion(dailyKey, finalPoints)
                    }
                }
                GameMode.SANDBOX_TEST -> {
                    val encoded = LevelCodeCodec.encode(current.editingSpec)
                    nextVerifiedRevision = current.editingRevision
                    nextVerifiedCode = encoded
                    val (updatedDrafts, draftId) = upsertDraft(
                        existing = updatedProgress.customDrafts,
                        activeId = current.activeDraftId,
                        code = encoded,
                        verified = true
                    )
                    nextDraftId = draftId
                    preferences.saveCustomDrafts(updatedDrafts)
                    updatedProgress = preferences.incrementVerifiedCustomCount()
                }
            }

            val todayKey = DailyChallengeHelper.todayKey()
            val newDisplayStreak = DailyChallengeHelper.displayStreak(
                lastCompletedKey = updatedProgress.lastDailyKey,
                storedStreak = updatedProgress.dailyStreak,
                todayKey = todayKey
            )
            val newTotalStars = SectorMasteryHelper.totalStars(updatedProgress.levelBestStars)
            val zoneStarsList = (1..SectorMasteryHelper.ZONE_COUNT).map { zone ->
                SectorMasteryHelper.zoneStars(zone, updatedProgress.levelBestStars)
            }
            val (nextMedalsMask, newMedals) = MedalsHelper.evaluate(
                currentMask = updatedProgress.medalsMask,
                input = MedalEvalInput(
                    shotsThisLevel = current.shotsThisLevel,
                    grazeCount = grazeCount,
                    warpedPortal = shotWarpedPortal,
                    flightTimeSeconds = shotFlightElapsed,
                    grazedRepulsor = shotGrazedRepulsor,
                    zoneStars = zoneStarsList,
                    totalCampaignStars = newTotalStars,
                    dailyStreak = newDisplayStreak,
                    verifiedCustomCount = updatedProgress.verifiedCustomCount,
                    isVictory = true
                )
            )
            if (nextMedalsMask != updatedProgress.medalsMask) {
                preferences.setMedalsMask(nextMedalsMask)
                updatedProgress = updatedProgress.copy(medalsMask = nextMedalsMask)
            }
            val newTrails = TrailStyle.unlockedSet(
                totalStars = newTotalStars,
                dailyStreak = newDisplayStreak,
                verifiedCustomCount = updatedProgress.verifiedCustomCount
            ).filterNot { it in prevTrails }

            val breakdown = RoundScoreBreakdown(
                basePoints = basePoints,
                grazeCount = grazeCount,
                grazePoints = grazePoints,
                bounceCount = bounceCount,
                bouncePoints = bouncePoints,
                firstTryBonus = firstTryBonus,
                multiplier = multiplier,
                totalPoints = finalPoints,
                stars = stars,
                isNewRecord = isNewRecord
            )

            val committedReplay = activeReplayBuffer.toList()
            particleSystem.emitTargetHitBurst(targetPos)
            hitstopRemaining = 0.115f
            pendingPostHitPhase = PlayPhase.VICTORY_SCREEN

            _state.update {
                it.copy(
                    phase = PlayPhase.CELESTIAL_HIT,
                    worldTimeSeconds = worldTime,
                    projectile = projectile,
                    trail = trail,
                    ghostTrail = null, // auto-clear on victory
                    lastOutcome = outcome,
                    hitBodyTypeIsBlackHole = false,
                    lastTargetPosition = targetPos,
                    lastAcceleration = lastAccel,
                    lastForceSamples = lastSamples,
                    fx = particleSystem.snapshot(),
                    roundScore = breakdown,
                    currentMultiplier = multiplier,
                    infiniteStreak = nextStreak,
                    infiniteRunScore = nextRunScore,
                    progress = updatedProgress,
                    currentSeedBestScore = updatedSeedBest,
                    screenShakeMagnitude = 17f,
                    isCampaignComplete = campaignCleared,
                    nextSectorSubtitle = buildNextSectorSubtitle(
                        current.mode,
                        current.level.id,
                        nextStreak,
                        current.progress.language
                    ),
                    replayFrames = committedReplay,
                    replayProgress = 0f,
                    replayPosition = null,
                    replayTrail = emptyList(),
                    dailyCompletedToday = updatedProgress.lastDailyKey == todayKey,
                    dailyCurrentStreak = newDisplayStreak,
                    verifiedRevision = nextVerifiedRevision,
                    verifiedCustomCode = nextVerifiedCode,
                    activeDraftId = nextDraftId,
                    newlyUnlockedMedals = newMedals,
                    newlyUnlockedTrails = newTrails
                )
            }
        } else {
            haptics.vibrateCrash(current.progress.hapticsEnabled)
            audio.playMissThud()
            val isBlackHole = hitBodyType == BodyType.BLACK_HOLE
            particleSystem.emitCrashBurst(hitPosition, isBlackHole)

            // Commit failed shot as the new Ghost Trail for this sector
            val committedGhost = if (activeGhostBuffer.size >= 2) {
                GhostTrail(
                    points = activeGhostBuffer.toList(),
                    angleDeg = activeLaunchAngleDeg,
                    powerPct = activeLaunchPowerPct,
                    launchDir = activeLaunchDir
                )
            } else {
                current.ghostTrail
            }
            activeGhostBuffer.clear()
            clearReplayState()

            hitstopRemaining = if (outcome == FlightOutcome.OUT_OF_BOUNDS || outcome == FlightOutcome.TIMEOUT) {
                0.045f
            } else {
                0.105f
            }
            pendingPostHitPhase = PlayPhase.DEFEAT

            _state.update {
                it.copy(
                    phase = PlayPhase.CELESTIAL_HIT,
                    worldTimeSeconds = worldTime,
                    projectile = projectile,
                    trail = trail,
                    ghostTrail = committedGhost,
                    lastOutcome = outcome,
                    hitBodyTypeIsBlackHole = isBlackHole,
                    lastTargetPosition = targetPos,
                    lastAcceleration = lastAccel,
                    lastForceSamples = lastSamples,
                    fx = particleSystem.snapshot(),
                    roundScore = null,
                    screenShakeMagnitude = if (outcome == FlightOutcome.OUT_OF_BOUNDS) 4.5f else 14f,
                    replayFrames = emptyList(),
                    replayProgress = 0f,
                    replayPosition = null,
                    replayTrail = emptyList()
                )
            }
        }
    }

    private fun buildNextSectorSubtitle(
        mode: GameMode,
        currentLevelId: Int,
        currentStreak: Int,
        language: GameLanguage
    ): String {
        return when (mode) {
            GameMode.CAMPAIGN -> {
                val next = CampaignLevels.all.firstOrNull { it.id == currentLevelId + 1 }
                if (next != null) {
                    val title = if (language == GameLanguage.ES) next.titleEs else next.titleEn
                    "Sector ${next.id.toString().padStart(2, '0')}: $title"
                } else ""
            }
            GameMode.INFINITE -> {
                val nextWave = currentStreak + 1
                val padded = nextWave.toString().padStart(2, '0')
                if (language == GameLanguage.ES) "Sector Infinito $padded" else "Infinite Sector $padded"
            }
            GameMode.SANDBOX_TEST -> ""
        }
    }

    private fun clearReplayState() {
        activeReplayBuffer.clear()
        replayStepToggle = 0
        replayCursor = 0f
        lastTriggeredReplayIdx = -1
        replayGrazeCount = 0
        replayEndHoldRemaining = 0f
    }

    private fun resetTimingBuffers() {
        physicsAccumulator = 0f
        hitstopRemaining = 0f
        pendingPostHitPhase = null
        previewRebuildAccumulator = 0f
        trailWakeAccumulator = 0f
        lastTickPowerPct = -1
    }

    companion object {
        private const val MAX_TRAIL_POINTS = 76
        private const val REPLAY_SAMPLE_RATE_HZ = 60f
        private const val REPLAY_SPEED_SCALE = 0.35f
        private const val REPLAY_END_HOLD_SECONDS = 0.55f
    }
}
