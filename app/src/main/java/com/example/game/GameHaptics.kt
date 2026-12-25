package com.example.game

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Safe, permission-aware haptic feedback controller supporting API 24–37+.
 */
class GameHaptics(context: Context) {

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(VibratorManager::class.java)
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    fun vibrateLaunch(enabled: Boolean) = pulse(enabled, durationMs = 18L, amplitude = 95)

    fun vibrateGraze(enabled: Boolean) = pulse(enabled, durationMs = 16L, amplitude = 130)

    fun vibrateBounce(enabled: Boolean) = pulse(enabled, durationMs = 22L, amplitude = 155)

    fun vibrateWin(enabled: Boolean) {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Ascending-amplitude lock-on waveform (hitstop -> flare -> harmonic peak)
                val pattern = longArrayOf(0, 22, 32, 30, 34, 58)
                val amplitudes = intArrayOf(0, 110, 0, 185, 0, 255)
                v.vibrate(VibrationEffect.createWaveform(pattern, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(longArrayOf(0, 24, 30, 32, 32, 54), -1)
            }
        }
    }

    fun vibrateCrash(enabled: Boolean) = pulse(enabled, durationMs = 70L, amplitude = 210)

    private fun pulse(enabled: Boolean, durationMs: Long, amplitude: Int) {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        }
    }
}
