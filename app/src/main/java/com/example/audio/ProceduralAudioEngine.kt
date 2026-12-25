package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-asset procedural PCM 16-bit mono audio synthesizer (22050 Hz).
 * Generates short MODE_STATIC AudioTrack buffers off the main thread with >=8 ms
 * fade-in/fade-out envelopes to eliminate clicks and pops.
 */
class ProceduralAudioEngine(
    initialMuted: Boolean = false
) {
    private val sampleRate = 22_050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val initialized = AtomicBoolean(false)
    private val released = AtomicBoolean(false)
    @Volatile private var muted: Boolean = initialMuted

    private var aimTickTrack: AudioTrack? = null
    private var launchTrack: AudioTrack? = null
    private var grazeTrack: AudioTrack? = null
    private var repulsorGrazeTrack: AudioTrack? = null
    private var portalWarpTrack: AudioTrack? = null
    private var ricochetTrack: AudioTrack? = null
    private var victoryHitTrack: AudioTrack? = null
    private var starTracks: Array<AudioTrack?> = arrayOfNulls(3)
    private var missTrack: AudioTrack? = null
    private var uiTapTrack: AudioTrack? = null

    private var lastAimTickMs: Long = 0L
    private var lastUiTapMs: Long = 0L

    init {
        scope.launch { buildAllTracks() }
    }

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
        if (isMuted) stopAllActive()
    }

    fun onPause() {
        stopAllActive()
    }

    fun playAimTick(powerFraction: Float) {
        if (muted || !initialized.get() || released.get()) return
        val now = System.currentTimeMillis()
        if (now - lastAimTickMs < 68L) return
        lastAimTickMs = now
        val rate = (sampleRate * (0.82f + powerFraction.coerceIn(0f, 1f) * 0.68f)).roundToInt()
        playTrack(aimTickTrack, rate)
    }

    fun playLaunch() {
        if (muted || !initialized.get() || released.get()) return
        playTrack(launchTrack, sampleRate)
    }

    fun playGraze(comboStep: Int) {
        if (muted || !initialized.get() || released.get()) return
        val pitchScale = 1f + (comboStep.coerceIn(0, 6) * 0.11f)
        playTrack(grazeTrack, (sampleRate * pitchScale).roundToInt())
    }

    fun playRepulsorGraze(comboStep: Int) {
        if (muted || !initialized.get() || released.get()) return
        val pitchScale = 1f + (comboStep.coerceIn(0, 6) * 0.09f)
        playTrack(repulsorGrazeTrack, (sampleRate * pitchScale).roundToInt())
    }

    fun playPortalWarp() {
        if (muted || !initialized.get() || released.get()) return
        playTrack(portalWarpTrack, sampleRate)
    }

    fun playRicochet() {
        if (muted || !initialized.get() || released.get()) return
        playTrack(ricochetTrack, sampleRate)
    }

    fun playVictoryHit() {
        if (muted || !initialized.get() || released.get()) return
        playTrack(victoryHitTrack, sampleRate)
    }

    fun playStarReveal(starIndex: Int) {
        if (muted || !initialized.get() || released.get()) return
        val idx = starIndex.coerceIn(0, 2)
        playTrack(starTracks[idx], sampleRate)
    }

    fun playMissThud() {
        if (muted || !initialized.get() || released.get()) return
        playTrack(missTrack, sampleRate)
    }

    fun playUiTap() {
        if (muted || !initialized.get() || released.get()) return
        val now = System.currentTimeMillis()
        if (now - lastUiTapMs < 45L) return
        lastUiTapMs = now
        playTrack(uiTapTrack, sampleRate)
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        scope.cancel()
        val tracks = mutableListOf(
            aimTickTrack,
            launchTrack,
            grazeTrack,
            repulsorGrazeTrack,
            portalWarpTrack,
            ricochetTrack,
            victoryHitTrack,
            missTrack,
            uiTapTrack
        )
        tracks.addAll(starTracks)
        for (track in tracks) {
            releaseTrackSafely(track)
        }
        aimTickTrack = null
        launchTrack = null
        grazeTrack = null
        repulsorGrazeTrack = null
        portalWarpTrack = null
        ricochetTrack = null
        victoryHitTrack = null
        starTracks = arrayOfNulls(3)
        missTrack = null
        uiTapTrack = null
    }

    private fun buildAllTracks() {
        if (released.get()) return
        runCatching {
            aimTickTrack = createStaticTrack(generateAimTickPcm())
            launchTrack = createStaticTrack(generateLaunchWhooshPcm())
            grazeTrack = createStaticTrack(generateGrazeHarmonicPcm())
            repulsorGrazeTrack = createStaticTrack(generateRepulsorGrazePcm())
            portalWarpTrack = createStaticTrack(generatePortalWarpPcm())
            ricochetTrack = createStaticTrack(generateRicochetPcm())
            victoryHitTrack = createStaticTrack(generateVictoryHitPcm())
            starTracks = arrayOf(
                createStaticTrack(generateStarNotePcm(523.25f)), // C5
                createStaticTrack(generateStarNotePcm(659.25f)), // E5
                createStaticTrack(generateStarNotePcm(783.99f))  // G5
            )
            missTrack = createStaticTrack(generateMissThudPcm())
            uiTapTrack = createStaticTrack(generateUiTapPcm())
            initialized.set(!released.get())
            if (released.get()) release()
        }
    }

    private fun stopAllActive() {
        val tracks = arrayOf(
            aimTickTrack,
            launchTrack,
            grazeTrack,
            repulsorGrazeTrack,
            portalWarpTrack,
            ricochetTrack,
            victoryHitTrack,
            starTracks.getOrNull(0),
            starTracks.getOrNull(1),
            starTracks.getOrNull(2),
            missTrack,
            uiTapTrack
        )
        for (t in tracks) {
            stopTrackSafely(t)
        }
    }

    private fun playTrack(track: AudioTrack?, playbackRateHz: Int) {
        if (track == null || track.state != AudioTrack.STATE_INITIALIZED) return
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
            track.setPlaybackHeadPosition(0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                track.playbackRate = playbackRateHz.coerceIn(8_000, 48_000)
            }
            track.play()
        }
    }

    private fun stopTrackSafely(track: AudioTrack?) {
        if (track == null || track.state != AudioTrack.STATE_INITIALIZED) return
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
                track.setPlaybackHeadPosition(0)
            }
        }
    }

    private fun releaseTrackSafely(track: AudioTrack?) {
        if (track == null) return
        runCatching {
            if (track.state == AudioTrack.STATE_INITIALIZED && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
            track.release()
        }
    }

    private fun createStaticTrack(pcm: ShortArray): AudioTrack? {
        val byteSize = pcm.size * 2
        if (byteSize <= 0) return null
        return runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(byteSize)
                .build()
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                return null
            }
            track.write(pcm, 0, pcm.size)
            track
        }.getOrNull()
    }

    // --- Pure Kotlin PCM waveform generators with >=8ms click-free envelopes ---

    private fun generateAimTickPcm(): ShortArray {
        val durationSec = 0.042f
        return synthesize(durationSec) { t, _ ->
            val env = exp(-t * 68f)
            sin(2.0 * PI * 740.0 * t).toFloat() * env * 0.28f
        }
    }

    private fun generateUiTapPcm(): ShortArray {
        val durationSec = 0.048f
        return synthesize(durationSec) { t, _ ->
            val env = exp(-t * 58f)
            (sin(2.0 * PI * 620.0 * t) * 0.7 + sin(2.0 * PI * 1240.0 * t) * 0.3).toFloat() * env * 0.24f
        }
    }

    private fun generateLaunchWhooshPcm(): ShortArray {
        val durationSec = 0.24f
        val rng = Random(404)
        var filteredNoise = 0f
        return synthesize(durationSec) { t, progress ->
            val freq = 140.0 + 420.0 * progress * progress
            val tone = sin(2.0 * PI * freq * t).toFloat()
            val rawNoise = rng.nextFloat() * 2f - 1f
            filteredNoise = filteredNoise * 0.84f + rawNoise * 0.16f
            val env = exp(-t * 9.5f)
            (tone * 0.42f + filteredNoise * 0.38f) * env
        }
    }

    private fun generateGrazeHarmonicPcm(): ShortArray {
        val durationSec = 0.22f
        return synthesize(durationSec) { t, progress ->
            val f1 = 440.0 * (1.0 + progress * 0.18)
            val env = exp(-t * 11f)
            val w = sin(2.0 * PI * f1 * t) * 0.55 +
                sin(2.0 * PI * f1 * 1.5 * t) * 0.28 +
                sin(2.0 * PI * f1 * 2.0 * t) * 0.17
            w.toFloat() * env * 0.48f
        }
    }

    private fun generateRepulsorGrazePcm(): ShortArray {
        val durationSec = 0.21f
        return synthesize(durationSec) { t, progress ->
            val f1 = 360.0 * (1.0 + progress * 0.28)
            val env = exp(-t * 12f)
            // Metallic dual-harmonic antimatter pulse with slight inharmonic shimmer
            val w = sin(2.0 * PI * f1 * t) * 0.48 +
                sin(2.0 * PI * f1 * 1.414 * t) * 0.30 +
                sin(2.0 * PI * f1 * 2.72 * t) * 0.22
            w.toFloat() * env * 0.46f
        }
    }

    private fun generatePortalWarpPcm(): ShortArray {
        val durationSec = 0.28f
        return synthesize(durationSec) { t, progress ->
            // Resonant sci-fi upward-then-downward frequency sweep
            val curve = sin(progress * PI)
            val freq = 220.0 + 780.0 * curve
            val sub = sin(2.0 * PI * (110.0 + 180.0 * progress) * t) * 0.32
            val sweep = sin(2.0 * PI * freq * t) * 0.44 +
                sin(2.0 * PI * (freq * 1.5) * t) * 0.24
            val env = exp(-t * 6.5f) * (0.45f + 0.55f * curve.toFloat())
            (sub + sweep).toFloat() * env * 0.54f
        }
    }

    private fun generateRicochetPcm(): ShortArray {
        val durationSec = 0.14f
        return synthesize(durationSec) { t, progress ->
            val freq = 980.0 - 460.0 * progress
            val env = exp(-t * 22f)
            (sin(2.0 * PI * freq * t) * 0.65 + sin(2.0 * PI * freq * 2.1 * t) * 0.35).toFloat() * env * 0.45f
        }
    }

    private fun generateVictoryHitPcm(): ShortArray {
        val durationSec = 0.42f
        return synthesize(durationSec) { t, _ ->
            // Sub-bass impact + crystalline chord shimmer
            val sub = sin(2.0 * PI * (105.0 - 42.0 * (t / durationSec)) * t) * exp(-t * 8.5)
            val c1 = sin(2.0 * PI * 523.25 * t) * exp(-t * 6.0)
            val c2 = sin(2.0 * PI * 783.99 * t) * exp(-t * 5.2)
            val c3 = sin(2.0 * PI * 1046.50 * t) * exp(-t * 7.0)
            (sub * 0.44 + c1 * 0.24 + c2 * 0.19 + c3 * 0.16).toFloat()
        }
    }

    private fun generateStarNotePcm(freqHz: Float): ShortArray {
        val durationSec = 0.26f
        return synthesize(durationSec) { t, _ ->
            val env = exp(-t * 9.5f)
            val w = sin(2.0 * PI * freqHz * t) * 0.62 +
                sin(2.0 * PI * freqHz * 2.0 * t) * 0.25 +
                sin(2.0 * PI * freqHz * 3.0 * t) * 0.13
            w.toFloat() * env * 0.42f
        }
    }

    private fun generateMissThudPcm(): ShortArray {
        val durationSec = 0.26f
        val rng = Random(909)
        var lp = 0f
        return synthesize(durationSec) { t, progress ->
            val freq = 135.0 - 80.0 * progress
            val body = sin(2.0 * PI * freq * t).toFloat()
            val noise = rng.nextFloat() * 2f - 1f
            lp = lp * 0.90f + noise * 0.10f
            val env = exp(-t * 14f)
            (body * 0.62f + lp * 0.38f) * env * 0.56f
        }
    }

    private fun synthesize(
        durationSec: Float,
        generator: (tSec: Float, progress: Float) -> Float
    ): ShortArray {
        val count = (sampleRate * durationSec).roundToInt().coerceAtLeast(1)
        val out = ShortArray(count)
        // >=8 ms fade-in/out ramps to guarantee zero clicks/pops
        val fadeSamples = (sampleRate * 0.008f).roundToInt().coerceIn(1, count / 2)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val progress = i.toFloat() / count.toFloat()
            val sample = generator(t, progress)
            val fadeIn = if (i < fadeSamples) i.toFloat() / fadeSamples else 1f
            val fadeOut = if (i > count - fadeSamples) (count - i).toFloat() / fadeSamples else 1f
            val env = minOf(fadeIn, fadeOut)
            val scaled = (sample * env * Short.MAX_VALUE.toFloat())
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = scaled.toShort()
        }
        return out
    }
}
