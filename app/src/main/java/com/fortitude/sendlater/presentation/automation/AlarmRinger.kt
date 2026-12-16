package com.fortitude.sendlater.presentation.automation

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.fortitude.sendlater.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Plays the system alarm tone and vibrates when a scheduled message alert fires.
 * Automatically silences after [AUTO_SILENCE_MS] if unanswered.
 */
@Singleton
class AlarmRinger @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val lock = Any()
    private var activeMessageId: Long? = null
    private var ringtone: Ringtone? = null
    private var silenceJob: Job? = null

    fun start(messageId: Long) {
        synchronized(lock) {
            stopLocked()
            activeMessageId = messageId
            startToneLocked()
            startVibrationLocked()
            silenceJob = scope.launch {
                delay(AUTO_SILENCE_MS)
                stop(messageId)
            }
        }
    }

    fun stop(messageId: Long? = null) {
        synchronized(lock) {
            if (messageId == null || activeMessageId == messageId) {
                stopLocked()
            }
        }
    }

    private fun stopLocked() {
        silenceJob?.cancel()
        silenceJob = null
        activeMessageId = null
        try {
            ringtone?.stop()
        } catch (_: Exception) {
            // Ignore audio teardown edge cases.
        }
        ringtone = null
        try {
            vibrator()?.cancel()
        } catch (_: Exception) {
            // Ignore vibrator teardown edge cases.
        }
    }

    private fun startToneLocked() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return
        val tone = RingtoneManager.getRingtone(context, uri) ?: return
        tone.audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            tone.isLooping = true
        }
        try {
            tone.play()
            ringtone = tone
        } catch (_: Exception) {
            // Ignore if audio focus/playback is disallowed.
        }
    }

    private fun startVibrationLocked() {
        val v = vibrator() ?: return
        if (!v.hasVibrator()) return
        try {
            v.vibrate(VibrationEffect.createWaveform(VIBRATION_PATTERN, 0))
        } catch (_: Exception) {
            // Ignore if vibration is restricted.
        }
    }

    private fun vibrator(): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    private companion object {
        const val AUTO_SILENCE_MS = 30_000L
        val VIBRATION_PATTERN = longArrayOf(0L, 600L, 400L)
    }
}
