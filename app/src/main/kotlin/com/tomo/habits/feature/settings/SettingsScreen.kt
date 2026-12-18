package com.tomo.habits.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.core.cloud.CloudAccountSession
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.ClockFormat
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ScheduleEvaluator
import com.tomo.habits.core.domain.ThemeMode
import com.tomo.habits.core.domain.TomoNotificationSound
import com.tomo.habits.core.ui.components.HabitIconView
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoIcon4Emblem
import com.tomo.habits.core.ui.components.TomoOutlinePillButton
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.components.TomoSectionHeader
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoSansFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import com.tomo.habits.feature.reminders.NotificationChannels
import com.tomo.habits.feature.reminders.TomoNotificationSounds
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val TOMO_REMOTE_MCP_URL = "https://tomo-mcp.tomo-habits.workers.dev/mcp"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    cloudSession: CloudAccountSession,
    hasCalendarPermission: Boolean,
    canExactAlarm: Boolean,
    onSelectNotificationMode: (NotificationMode) -> Unit,
    onToggleSmartGapDelay: (Boolean) -> Unit,
    onTestNotification: (NotificationMode) -> Unit,
    onConnectCalendar: () -> Unit,
    onToggleMirrorHabits: (Boolean) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectClockFormat: (ClockFormat) -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onImportJson: () -> Unit,
    onCloudUpload: () -> Unit,
    onCloudDownload: () -> Unit,
    onOpenSignIn: () -> Unit,
    onSignOutCloud: () -> Unit,
    onCheckUpdates: () -> Unit,
    statusMessage: String?,
    onSelectNotificationSound: (String) -> Unit = {},
    onToggleHaptics: (Boolean) -> Unit = {},
    archivedHabits: List<Habit> = emptyList(),
    onUnarchiveHabit: (Long) -> Unit = {},
    onDeleteArchivedHabit: (Long) -> Unit = {},
    onPreviewMode: ((NotificationMode, String, Boolean) -> Unit)? = null
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current
    val installedVersion = remember(context) { AppUpdateManager.getInstalledVersionName(context) }
    val selectedSound = remember(settings.notificationSoundId) {
        TomoNotificationSound.fromId(settings.notificationSoundId)
    }

    var showSoundPickerSheet by remember { mutableStateOf(false) }
    var showArchivedHabitsSheet by remember { mutableStateOf(false) }
    var mcpLinkCopied by remember { mutableStateOf(false) }

    LaunchedEffect(mcpLinkCopied) {
        if (mcpLinkCopied) {
            delay(2_200L)
            mcpLinkCopied = false
        }
    }

    val handleToggleHaptics: (Boolean) -> Unit = { enabled ->
        onToggleHaptics(enabled)
        NotificationChannels.ensureReminderChannel(
            context = context,
            soundId = settings.notificationSoundId,
            hapticsEnabled = enabled
        )
        if (enabled) {
            TomoNotificationSounds.triggerTomoHaptic(context)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Screen Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TomoIcon4Emblem(size = 34.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Settings",
                    color = c.inkPrimary,
                    fontFamily = TomoSansFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = "Tomo · v$installedVersion",
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp
                )
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            TomoCard(
                recessed = true,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(c.accent)
                    )
                    Text(
                        text = statusMessage,
                        color = c.inkPrimary,
                        fontFamily = TomoMonoFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // Section 1 — NOTIFICATION MODE
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TomoSectionHeader(title = "Notification Mode")
            TomoCard(contentPadding = PaddingValues(0.dp)) {
                NotificationModeRadioRow(
                    title = "Top Shade Inline",
                    subtitle = "Log directly from Android notification shade",
                    badge = null,
                    selected = settings.notificationMode == NotificationMode.TOP_SHADE_INLINE,
                    onClick = { onSelectNotificationMode(NotificationMode.TOP_SHADE_INLINE) }
                )
                HorizontalDivider(thickness = 1.dp, color = c.hairline)
                NotificationModeRadioRow(
                    title = "Bottom Quick-Log Sheet",
                    subtitle = "Lightweight pop-up over your current app",
                    badge = "Default",
                    selected = settings.notificationMode == NotificationMode.BOTTOM_QUICK_LOG_SHEET,
                    onClick = { onSelectNotificationMode(NotificationMode.BOTTOM_QUICK_LOG_SHEET) }
                )
                HorizontalDivider(thickness = 1.dp, color = c.hairline)
                NotificationModeRadioRow(
                    title = "Full-Screen Focus Card",
                    subtitle = "Calm full-screen prompt with 7-day rhythm & slide-to-done",
                    badge = null,
                    selected = settings.notificationMode == NotificationMode.FULL_SCREEN_FOCUS_CARD,
                    onClick = { onSelectNotificationMode(NotificationMode.FULL_SCREEN_FOCUS_CARD) }
                )
                HorizontalDivider(thickness = 1.dp, color = c.hairline)

                SettingsToggleRow(
                    title = "Calendar-Aware Smart Delay",
                    subtitle = "Defers reminders until busy calendar blocks end",
                    checked = settings.smartGapDelayEnabled,
                    onCheckedChange = onToggleSmartGapDelay
                )

                HorizontalDivider(thickness = 1.dp, color = c.hairline)

                // Notification Sound Picker row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clickable { showSoundPickerSheet = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Notification Sound",
                            color = c.inkPrimary,
                            fontFamily = TomoSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = selectedSound.displayName,
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TomoMonoBadge(text = "10 Tomo sounds →", highlighted = false)
                }

                HorizontalDivider(thickness = 1.dp, color = c.hairline)

                // Tomo Haptics (Vibration) toggle
                SettingsToggleRow(
                    title = "Tomo Haptics (Vibration)",
                    subtitle = "Tactile vibration pulse for reminders and check-ins",
                    checked = settings.hapticsEnabled,
                    onCheckedChange = handleToggleHaptics
                )

                HorizontalDivider(thickness = 1.dp, color = c.hairline)

                // Exact alarm health + Preview Active Mode button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (canExactAlarm) {
                                "Exact alarms · Ready"
                            } else {
                                "Exact alarms · Battery fallback"
                            },
                            color = if (canExactAlarm) c.inkMuted else c.accent,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                        if (!canExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Text(
                                text = "Tap to allow exact alarm scheduling",
                                color = c.inkMuted,
                                fontFamily = TomoSansFamily,
                                fontSize = 11.sp,
                                modifier = Modifier.clickable {
                                    val intent = Intent(
                                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:${context.packageName}")
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    runCatching { context.startActivity(intent) }
                                }
                            )
                        }
                    }
                    TomoOutlinePillButton(
                        text = "Preview Active Mode",
                        onClick = {
                            NotificationChannels.ensureReminderChannel(
                                context = context,
                                soundId = settings.notificationSoundId,
                                hapticsEnabled = settings.hapticsEnabled
                            )
                            if (onPreviewMode != null) {
                                onPreviewMode(
                                    settings.notificationMode,
                                    settings.notificationSoundId,
                                    settings.hapticsEnabled
                                )
                            } else {
                                onTestNotification(settings.notificationMode)
                            }
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                }
            }
        }

        // Section 2 — GOOGLE CALENDAR (ON-DEVICE)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TomoSectionHeader(title = "Google Calendar (On-Device)")
            TomoCard(contentPadding = PaddingValues(0.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Primary Calendar",
                            color = c.inkPrimary,
                            fontFamily = TomoSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (hasCalendarPermission) {
                                "Connected · CalendarContract"
                            } else {
                                "Not connected · Read-only on-device"
                            },
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                    }
                    if (hasCalendarPermission) {
                        TomoMonoBadge(text = "Connected", highlighted = true)
                    } else {
                        TomoPrimaryPillButton(
                            text = "Connect",
                            onClick = onConnectCalendar,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = c.hairline)

                SettingsToggleRow(
                    title = "Mirror Habits to \"Habits\" Calendar",
                    subtitle = "Creates a separate local calendar for habit blocks",
                    checked = settings.mirrorToHabitsCalendar,
                    onCheckedChange = onToggleMirrorHabits
                )

                HorizontalDivider(thickness = 1.dp, color = c.hairline)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.recessed)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Mirrored habits appear visually in Google Calendar only — all alerts, sounds & haptics come exclusively from Tomo.",
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // Section 3 — CLOUD SYNC (SUPABASE OPTION B)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TomoSectionHeader(title = "Cloud Sync (Supabase)")
            TomoCard {
                if (cloudSession.isSignedIn) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = cloudSession.email,
                                color = c.inkPrimary,
                                fontFamily = TomoSansFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatLastSynced(cloudSession.lastSyncedEpochMs),
                                color = c.inkMuted,
                                fontFamily = TomoMonoFamily,
                                fontSize = 11.sp
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TomoPrimaryPillButton(
                                text = "Sync Up",
                                onClick = onCloudUpload,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                            TomoOutlinePillButton(
                                text = "Restore",
                                onClick = onCloudDownload,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                            TomoOutlinePillButton(
                                text = "Sign Out",
                                onClick = onSignOutCloud,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (settings.profileName.isNotBlank()) {
                                "${settings.profileName} · Local Profile"
                            } else {
                                "Local Profile · Stored on this device"
                            },
                            color = c.inkPrimary,
                            fontFamily = TomoSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Optional free Supabase email sync keeps an encrypted backup across devices.",
                            color = c.inkMuted,
                            fontFamily = TomoSansFamily,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                        TomoOutlinePillButton(
                            text = "Local Profile · Sign In to Sync →",
                            onClick = onOpenSignIn,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                }
            }
        }

        // Section 3B — AI ASSISTANT (REMOTE MCP)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TomoSectionHeader(title = "AI Assistant (Remote MCP)")
            TomoCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "1-Link MCP Server",
                            color = c.inkPrimary,
                            fontFamily = TomoSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        TomoMonoBadge(text = "OAuth 2.1", highlighted = true)
                    }
                    Text(
                        text = "Paste this URL into Antigravity, Claude, ChatGPT, or Cursor, then sign in with your Tomo Cloud Sync account to manage habits and focus sessions from any AI assistant.",
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.recessed)
                            .border(1.dp, c.hairline, RoundedCornerShape(10.dp))
                            .clickable {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("Tomo Remote MCP URL", TOMO_REMOTE_MCP_URL)
                                )
                                mcpLinkCopied = true
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = TOMO_REMOTE_MCP_URL,
                            color = c.inkPrimary,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TomoPrimaryPillButton(
                            text = if (mcpLinkCopied) "Copied ✓" else "Copy MCP Link",
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("Tomo Remote MCP URL", TOMO_REMOTE_MCP_URL)
                                )
                                mcpLinkCopied = true
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                        if (!cloudSession.isSignedIn) {
                            TomoOutlinePillButton(
                                text = "Sign In to Cloud Sync",
                                onClick = onOpenSignIn,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                }
            }
        }

        // Section 4 — APPEARANCE & TIME
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TomoSectionHeader(title = "Appearance & Time")
            TomoCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Theme",
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    TomoSegmentedControl(
                        options = listOf(
                            ThemeMode.SYSTEM to "System",
                            ThemeMode.LIGHT to "Light",
                            ThemeMode.DARK to "Dark"
                        ),
                        selected = settings.themeMode,
                        onSelect = onSelectTheme
                    )

                    HorizontalDivider(thickness = 1.dp, color = c.hairline)

                    Text(
                        text = "Clock Format",
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    TomoSegmentedControl(
                        options = listOf(
                            ClockFormat.H12 to "12h AM/PM",
                            ClockFormat.H24 to "24h"
                        ),
                        selected = settings.clockFormat,
                        onSelect = onSelectClockFormat
                    )
                }
            }
        }

        // Section 5 — ARCHIVED HABITS
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TomoSectionHeader(title = "Archived Habits")
            TomoCard(contentPadding = PaddingValues(0.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clickable { showArchivedHabitsSheet = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Archived Habits (${archivedHabits.size})",
                            color = c.inkPrimary,
                            fontFamily = TomoSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (archivedHabits.isEmpty()) {
                                "No archived habits yet"
                            } else {
                                "Restore paused habits or delete them permanently"
                            },
                            color = c.inkMuted,
                            fontFamily = TomoSansFamily,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    TomoMonoBadge(
                        text = if (archivedHabits.isEmpty()) "Empty" else "Manage →",
                        highlighted = false
                    )
                }
            }
        }

        // Section 6 — DATA, WIDGET & UPDATES
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TomoSectionHeader(title = "Data, Widget & Updates")
            TomoCard(contentPadding = PaddingValues(0.dp)) {
                // Home-Screen Widget (4x3 Glance) info row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Home-Screen Widget (4×3 Glance)",
                            color = c.inkPrimary,
                            fontFamily = TomoSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Long-press launcher to pin Today checklist & next free gap",
                            color = c.inkMuted,
                            fontFamily = TomoSansFamily,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    TomoMonoBadge(text = "4×3", highlighted = false)
                }

                HorizontalDivider(thickness = 1.dp, color = c.hairline)

                // Local Backup & Export
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Local Backup & Export",
                            color = c.inkPrimary,
                            fontFamily = TomoSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Export habits and logs or restore a JSON snapshot",
                            color = c.inkMuted,
                            fontFamily = TomoSansFamily,
                            fontSize = 12.sp
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TomoOutlinePillButton(
                            text = "Export JSON",
                            onClick = onExportJson,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                        TomoOutlinePillButton(
                            text = "Export CSV",
                            onClick = onExportCsv,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                        TomoOutlinePillButton(
                            text = "Restore JSON",
                            onClick = onImportJson,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = c.hairline)

                // Check for App Updates (Manual only)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clickable(onClick = onCheckUpdates)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Check for App Updates",
                            color = c.inkPrimary,
                            fontFamily = TomoSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "v$installedVersion · GitHub Releases",
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                    }
                    TomoOutlinePillButton(
                        text = "Check",
                        onClick = onCheckUpdates,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }

    if (showSoundPickerSheet) {
        NotificationSoundPickerSheet(
            selectedSoundId = selectedSound.id,
            hapticsEnabled = settings.hapticsEnabled,
            onSelectSound = onSelectNotificationSound,
            onDismiss = { showSoundPickerSheet = false }
        )
    }

    if (showArchivedHabitsSheet) {
        ArchivedHabitsSheet(
            archivedHabits = archivedHabits,
            onUnarchiveHabit = onUnarchiveHabit,
            onDeleteArchivedHabit = onDeleteArchivedHabit,
            onDismiss = { showArchivedHabitsSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationSoundPickerSheet(
    selectedSoundId: String,
    hapticsEnabled: Boolean,
    onSelectSound: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    DisposableEffect(Unit) {
        onDispose {
            TomoNotificationSounds.stopPreview()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            TomoSheetHeader(
                title = "Notification Sound",
                subtitle = "10 Tomo sounds · Tomo reminders only",
                closeDescription = "Close sound picker",
                onDismiss = onDismiss
            )

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(
                    items = TomoNotificationSound.entries,
                    key = { it.id }
                ) { sound ->
                    val selected = sound.id == selectedSoundId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 60.dp)
                            .clickable {
                                onSelectSound(sound.id)
                                NotificationChannels.ensureReminderChannel(
                                    context = context,
                                    soundId = sound.id,
                                    hapticsEnabled = hapticsEnabled
                                )
                                TomoNotificationSounds.previewSound(context, sound, hapticsEnabled)
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TomoRadioCircle(selected = selected)

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = sound.displayName,
                                color = c.inkPrimary,
                                fontFamily = TomoSansFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = sound.subtitle,
                                color = c.inkMuted,
                                fontFamily = TomoSansFamily,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            onClick = {
                                TomoNotificationSounds.previewSound(context, sound, hapticsEnabled)
                            },
                            shape = CircleShape,
                            color = if (selected) c.recessed else c.canvas,
                            border = BorderStroke(1.dp, if (selected) c.inkPrimary else c.hairline),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = "Play ${sound.displayName}",
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Play",
                                    color = c.inkPrimary,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = c.hairline)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ArchivedHabitsSheet(
    archivedHabits: List<Habit>,
    onUnarchiveHabit: (Long) -> Unit,
    onDeleteArchivedHabit: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            TomoSheetHeader(
                title = "Archived Habits (${archivedHabits.size})",
                subtitle = "Restore paused habits or delete permanently",
                closeDescription = "Close archived habits",
                onDismiss = onDismiss
            )

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            if (archivedHabits.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 24.dp)
                ) {
                    TomoCard(
                        recessed = true,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Inventory2,
                                contentDescription = null,
                                tint = c.inkMuted,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "No archived habits yet",
                                color = c.inkPrimary,
                                fontFamily = TomoSansFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Archived habits preserve their history and appear here for easy restore.",
                                color = c.inkMuted,
                                fontFamily = TomoSansFamily,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = archivedHabits,
                        key = { it.id }
                    ) { habit ->
                        TomoCard(
                            cornerRadius = 10.dp,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.recessed)
                                            .border(1.dp, c.hairline, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        HabitIconView(
                                            iconKey = habit.iconKey,
                                            contentDescription = null,
                                            tint = c.inkPrimary,
                                            size = 20.dp
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = habit.name,
                                            color = c.inkPrimary,
                                            fontFamily = TomoSansFamily,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = ScheduleEvaluator.scheduleSummary(habit),
                                            color = c.inkMuted,
                                            fontFamily = TomoMonoFamily,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TomoOutlinePillButton(
                                        text = "Restore",
                                        onClick = { onUnarchiveHabit(habit.id) },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    )
                                    OutlinedButton(
                                        onClick = { onDeleteArchivedHabit(habit.id) },
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, c.hairline),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = c.surface,
                                            contentColor = c.accent
                                        ),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text(
                                            text = "Delete",
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TomoSheetHeader(
    title: String,
    subtitle: String,
    closeDescription: String,
    onDismiss: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = c.inkPrimary,
                fontFamily = TomoSansFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = c.inkMuted,
                fontFamily = TomoMonoFamily,
                fontSize = 11.sp
            )
        }
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = closeDescription,
                tint = c.inkPrimary
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = TomoThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = c.inkPrimary,
                fontFamily = TomoSansFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = c.inkMuted,
                fontFamily = TomoSansFamily,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        TomoSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun NotificationModeRadioRow(
    title: String,
    subtitle: String,
    badge: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TomoRadioCircle(selected = selected)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    color = c.inkPrimary,
                    fontFamily = TomoSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!badge.isNullOrBlank()) {
                    TomoMonoBadge(text = badge, highlighted = selected)
                }
            }
            Text(
                text = subtitle,
                color = c.inkMuted,
                fontFamily = TomoSansFamily,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun TomoRadioCircle(selected: Boolean) {
    val c = TomoThemeTokens.colors
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 2.dp else 1.5.dp,
                color = if (selected) c.accent else c.hairline,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(c.accent)
            )
        }
    }
}

@Composable
private fun TomoMonoBadge(
    text: String,
    highlighted: Boolean
) {
    val c = TomoThemeTokens.colors
    val bg = if (highlighted) {
        if (c.isDark) Color(0xFF33201B) else Color(0xFFFBEAE6)
    } else {
        c.recessed
    }
    val fg = if (highlighted) c.accent else c.inkMuted
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, if (highlighted) c.accent.copy(alpha = 0.35f) else c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            color = fg,
            fontFamily = TomoMonoFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TomoSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = TomoThemeTokens.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.onAccent,
            checkedTrackColor = c.accent,
            checkedBorderColor = c.accent,
            uncheckedThumbColor = c.inkMuted,
            uncheckedTrackColor = c.recessed,
            uncheckedBorderColor = c.hairline
        )
    )
}

@Composable
private fun <T> TomoSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    val c = TomoThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.recessed, RoundedCornerShape(10.dp))
            .border(1.dp, c.hairline, RoundedCornerShape(10.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 42.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) c.inkPrimary else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (active) c.surface else c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun formatLastSynced(epochMs: Long): String {
    if (epochMs <= 0L) return "Not synced yet"
    val dt = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
    val formatted = dt.format(DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.getDefault()))
    return "Last synced · $formatted"
}
