package com.tomo.habits.feature.reminders

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.annotation.RawRes
import com.tomo.habits.R
import com.tomo.habits.core.domain.TomoNotificationSound

object TomoNotificationSounds {
    private const val TAG = "TomoSounds"
    private var activePlayer: MediaPlayer? = null

    @RawRes
    fun rawResId(sound: TomoNotificationSound): Int = when (sound) {
        TomoNotificationSound.BRAUN_CHIME -> R.raw.tomo_sound_01_braun_chime
        TomoNotificationSound.WARM_MARIMBA -> R.raw.tomo_sound_02_warm_marimba
        TomoNotificationSound.GLASS_TAP -> R.raw.tomo_sound_03_glass_tap
        TomoNotificationSound.BAMBOO_KNOCK -> R.raw.tomo_sound_05_bamboo_knock
        TomoNotificationSound.DEEP_GONG -> R.raw.tomo_sound_09_deep_gong
    }

    fun soundUri(context: Context, sound: TomoNotificationSound): Uri =
        Uri.parse("android.resource://${context.packageName}/${rawResId(sound)}")

    fun soundUri(context: Context, soundId: String?): Uri =
        soundUri(context, TomoNotificationSound.fromId(soundId))

    fun triggerTomoHaptic(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(VibratorManager::class.java)
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                vibrator.vibrate(VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Haptic pulse skipped: ${t.message}")
        }
    }

    /**
     * Previews a signature sound asynchronously using prepareAsync() so the main thread never stalls.
     */
    fun previewSound(context: Context, sound: TomoNotificationSound, withHaptic: Boolean) {
        stopPreview()
        if (withHaptic) {
            triggerTomoHaptic(context)
        }
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context.applicationContext, soundUri(context, sound))
                setOnPreparedListener { mp ->
                    if (activePlayer === mp) {
                        runCatching { mp.start() }.onFailure { err ->
                            Log.w(TAG, "Failed to start prepared sound ${sound.id}: ${err.message}")
                            runCatching { mp.release() }
                            if (activePlayer === mp) activePlayer = null
                        }
                    } else {
                        runCatching { mp.release() }
                    }
                }
                setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                    if (activePlayer === mp) activePlayer = null
                }
                setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    if (activePlayer === mp) activePlayer = null
                    true
                }
                prepareAsync()
            }
            activePlayer = player
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to preview sound ${sound.id}: ${t.message}")
        }
    }

    fun stopPreview() {
        val current = activePlayer
        activePlayer = null
        if (current != null) {
            runCatching {
                if (current.isPlaying) current.stop()
                current.release()
            }
        }
    }
}
