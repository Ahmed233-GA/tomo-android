package com.tomo.habits.feature.reminders

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import com.tomo.habits.core.domain.TomoNotificationSound

object NotificationChannels {
    const val GROUP_HABIT_REMINDERS = "tomo_group_reminders"
    const val GROUP_FOCUS = "tomo_group_focus"
    const val GROUP_UPDATES = "tomo_group_updates"

    /** Legacy default ID kept for compatibility; active reminders route to sound-bound channels. */
    const val CHANNEL_HABIT_REMINDERS = "tomo_habit_reminders"

    /** Silent low-importance channel for the ongoing native Chronometer Focus notification. */
    const val CHANNEL_FOCUS_ONGOING = "tomo_focus_timer_ongoing"

    /** Quiet notification channel alerting users when a new Tomo GitHub Release is published. */
    const val CHANNEL_UPDATES = "tomo_app_updates"

    fun reminderChannelId(soundId: String?, hapticsEnabled: Boolean): String {
        val sound = TomoNotificationSound.fromId(soundId)
        val vibTag = if (hapticsEnabled) "vib" else "novib"
        return "tomo_rem_${sound.id}_$vibTag"
    }

    fun focusCompleteChannelId(soundId: String?, hapticsEnabled: Boolean): String {
        val sound = TomoNotificationSound.fromId(soundId)
        val vibTag = if (hapticsEnabled) "vib" else "novib"
        return "tomo_focus_done_${sound.id}_$vibTag"
    }

    fun ensureCreated(context: Context) {
        ensureReminderChannel(context, TomoNotificationSound.BRAUN_CHIME.id, hapticsEnabled = true)
        ensureFocusOngoingChannel(context)
        ensureFocusCompleteChannel(context, TomoNotificationSound.DEEP_GONG.id, hapticsEnabled = true)
        ensureUpdatesChannel(context)
    }

    fun ensureUpdatesChannel(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return CHANNEL_UPDATES
        val manager = context.getSystemService(NotificationManager::class.java) ?: return CHANNEL_UPDATES
        manager.createNotificationChannelGroup(
            NotificationChannelGroup(GROUP_UPDATES, "App Updates")
        )
        if (manager.getNotificationChannel(CHANNEL_UPDATES) != null) return CHANNEL_UPDATES

        val channel = NotificationChannel(
            CHANNEL_UPDATES,
            "New Release Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            group = GROUP_UPDATES
            description = "Notifies when a new Tomo update or patch is published on GitHub Releases"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
        return CHANNEL_UPDATES
    }

    fun ensureReminderChannel(
        context: Context,
        soundId: String?,
        hapticsEnabled: Boolean
    ): String {
        val channelId = reminderChannelId(soundId, hapticsEnabled)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return channelId

        val manager = context.getSystemService(NotificationManager::class.java) ?: return channelId
        manager.createNotificationChannelGroup(
            NotificationChannelGroup(GROUP_HABIT_REMINDERS, "Habit Reminders (Tomo Only)")
        )

        if (manager.getNotificationChannel(channelId) != null) return channelId

        val sound = TomoNotificationSound.fromId(soundId)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val labelSuffix = if (hapticsEnabled) "" else " · Silent Vib"
        val channel = NotificationChannel(
            channelId,
            "Habit · ${sound.displayName}$labelSuffix",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            group = GROUP_HABIT_REMINDERS
            description = "Tomo habit reminders using ${sound.displayName} (never fired by Google Calendar)"
            setSound(TomoNotificationSounds.soundUri(context, sound), audioAttrs)
            enableVibration(hapticsEnabled)
            if (hapticsEnabled) {
                vibrationPattern = longArrayOf(0L, 60L, 70L, 90L)
            }
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
        return channelId
    }

    fun ensureFocusOngoingChannel(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return CHANNEL_FOCUS_ONGOING
        val manager = context.getSystemService(NotificationManager::class.java) ?: return CHANNEL_FOCUS_ONGOING
        manager.createNotificationChannelGroup(
            NotificationChannelGroup(GROUP_FOCUS, "Focus Sessions")
        )
        if (manager.getNotificationChannel(CHANNEL_FOCUS_ONGOING) != null) return CHANNEL_FOCUS_ONGOING

        val channel = NotificationChannel(
            CHANNEL_FOCUS_ONGOING,
            "Active Focus Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            group = GROUP_FOCUS
            description = "Live countdown timer while a Focus or Break session is running"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
        return CHANNEL_FOCUS_ONGOING
    }

    fun ensureFocusCompleteChannel(
        context: Context,
        soundId: String?,
        hapticsEnabled: Boolean
    ): String {
        val channelId = focusCompleteChannelId(soundId, hapticsEnabled)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return channelId
        val manager = context.getSystemService(NotificationManager::class.java) ?: return channelId
        manager.createNotificationChannelGroup(
            NotificationChannelGroup(GROUP_FOCUS, "Focus Sessions")
        )
        if (manager.getNotificationChannel(channelId) != null) return channelId

        val sound = TomoNotificationSound.fromId(soundId)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            channelId,
            "Focus Complete · ${sound.displayName}",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            group = GROUP_FOCUS
            description = "Alerts when a Focus block or Break finishes"
            setSound(TomoNotificationSounds.soundUri(context, sound), audioAttrs)
            enableVibration(hapticsEnabled)
            if (hapticsEnabled) {
                vibrationPattern = longArrayOf(0L, 90L, 80L, 120L)
            }
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
        return channelId
    }
}
