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
        TomoNotificationSound.SOFT_KALIMBA -> R.raw.tomo_sound_04_soft_kalimba
        TomoNotificationSound.BAMBOO_KNOCK -> R.raw.tomo_sound_05_bamboo_knock
        TomoNotificationSound.MORNING_BELL -> R.raw.tomo_sound_06_morning_bell
        TomoNotificationSound.QUIET_RHODES -> R.raw.tomo_sound_07_quiet_rhodes
        TomoNotificationSound.PAPER_CLICK -> R.raw.tomo_sound_08_paper_click
        TomoNotificationSound.DEEP_GONG -> R.raw.tomo_sound_09_deep_gong
        TomoNotificationSound.DOUBLE_PULSE -> R.raw.tomo_sound_10_double_pulse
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
                vibrator.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Haptic pulse skipped: ${t.message}")
        }
    }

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
                setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                    if (activePlayer === mp) activePlayer = null
                }
                setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    if (activePlayer === mp) activePlayer = null
                    true
                }
                prepare()
                start()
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
