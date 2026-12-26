package com.tomo.habits.feature.settings

import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.R
import com.tomo.habits.core.cloud.CloudAccountSession
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.ClockFormat
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ScheduleEvaluator
import com.tomo.habits.core.domain.ThemeMode
import com.tomo.habits.core.domain.TomoNotificationSound
import com.tomo.habits.core.ui.components.DigitalTimePickerDialog
import com.tomo.habits.core.ui.components.HabitIconView
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoOutlinePillButton
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.components.TomoSectionHeader
import com.tomo.habits.core.ui.components.TomoUiIcons
import com.tomo.habits.core.ui.components.formatTime
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoSansFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import com.tomo.habits.feature.reminders.NotificationChannels
import com.tomo.habits.feature.reminders.TomoNotificationSounds
import com.tomo.habits.widget.PinnedHabitWidgetReceiver
import com.tomo.habits.widget.QuickFocusWidgetReceiver
import com.tomo.habits.widget.TomoWidgetReceiver
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val TOMO_REMOTE_MCP_URL = "https://tomo-mcp.tomo-habits.workers.dev/mcp"
private const val TOMO_PRIVACY_POLICY_URL = "https://github.com/Ahmed233-GA/tomo-android/blob/main/docs/PRIVACY-POLICY.md"
private const val TOMO_ACCOUNT_DELETION_URL = "https://github.com/Ahmed233-GA/tomo-android/blob/main/docs/ACCOUNT-DELETION.md"

@Composable
internal fun RemindersSettingsSubScreen(
    settings: AppSettings,
    canExactAlarm: Boolean,
    onSelectNotificationMode: (NotificationMode) -> Unit,
    onToggleSmartGapDelay: (Boolean) -> Unit,
    onUpdateQuietHours: (enabled: Boolean, startMinutes: Int, endMinutes: Int) -> Unit,
    onSelectNotificationSound: (String) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onTestNotification: (NotificationMode) -> Unit,
    onPreviewMode: ((NotificationMode, String, Boolean) -> Unit)?
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current
    val selectedSound = remember(settings.notificationSoundId) {
        TomoNotificationSound.fromId(settings.notificationSoundId)
    }

    var showSoundPickerSheet by remember { mutableStateOf(false) }
    var pickingQuietStart by remember { mutableStateOf(false) }
    var pickingQuietEnd by remember { mutableStateOf(false) }

    val isBatteryUnrestricted = remember(context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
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

    // Section 1: Notification Mode (Mode 1 & Mode 2 only)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TomoSectionHeader(title = stringResource(R.string.settings_section_notification_mode))
        TomoCard(contentPadding = PaddingValues(0.dp)) {
            NotificationModeRadioRow(
                title = stringResource(R.string.rem_mode_top_shade),
                subtitle = stringResource(R.string.rem_mode_top_shade_desc),
                badge = null,
                selected = settings.notificationMode == NotificationMode.TOP_SHADE_INLINE,
                onClick = { onSelectNotificationMode(NotificationMode.TOP_SHADE_INLINE) }
            )
            HorizontalDivider(thickness = 1.dp, color = c.hairline)
            NotificationModeRadioRow(
                title = stringResource(R.string.rem_mode_quick_sheet),
                subtitle = stringResource(R.string.rem_mode_quick_sheet_desc),
                badge = stringResource(R.string.rem_mode_default_badge),
                selected = settings.notificationMode == NotificationMode.BOTTOM_QUICK_LOG_SHEET,
                onClick = { onSelectNotificationMode(NotificationMode.BOTTOM_QUICK_LOG_SHEET) }
            )
            HorizontalDivider(thickness = 1.dp, color = c.hairline)
            SettingsToggleRow(
                title = stringResource(R.string.settings_smart_delay_title),
                subtitle = stringResource(R.string.settings_smart_delay_desc),
                checked = settings.smartGapDelayEnabled,
                onCheckedChange = onToggleSmartGapDelay
            )
        }
    }

    // Section 2: Quiet Hours (Exposed toggle + Start / End time pickers)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TomoSectionHeader(title = stringResource(R.string.settings_quiet_hours_section))
        TomoCard(contentPadding = PaddingValues(0.dp)) {
            SettingsToggleRow(
                title = stringResource(R.string.settings_quiet_hours_title),
                subtitle = stringResource(R.string.settings_quiet_hours_desc),
                checked = settings.quietHoursEnabled,
                onCheckedChange = { enabled ->
                    onUpdateQuietHours(
                        enabled,
                        settings.quietStartMinutes,
                        settings.quietEndMinutes
                    )
                }
            )
            AnimatedVisibility(visible = settings.quietHoursEnabled) {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = c.hairline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuietTimeChip(
                            label = stringResource(R.string.settings_quiet_start),
                            timeText = formatTime(
                                settings.quietStartMinutes / 60,
                                settings.quietStartMinutes % 60,
                                settings.clockFormat
                            ),
                            modifier = Modifier.weight(1f),
                            onClick = { pickingQuietStart = true }
                        )
                        QuietTimeChip(
                            label = stringResource(R.string.settings_quiet_end),
                            timeText = formatTime(
                                settings.quietEndMinutes / 60,
                                settings.quietEndMinutes % 60,
                                settings.clockFormat
                            ),
                            modifier = Modifier.weight(1f),
                            onClick = { pickingQuietEnd = true }
                        )
                    }
                }
            }
        }
    }

    // Section 3: Sound & Haptics
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TomoSectionHeader(title = stringResource(R.string.settings_sound_section))
        TomoCard(contentPadding = PaddingValues(0.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 60.dp)
                    .clickable(role = Role.Button) { showSoundPickerSheet = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_sound_title),
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = localizedSoundName(selectedSound),
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TomoMonoBadge(
                    text = stringResource(R.string.settings_sound_count_badge),
                    highlighted = false
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            SettingsToggleRow(
                title = stringResource(R.string.settings_haptics_title),
                subtitle = stringResource(R.string.settings_haptics_desc),
                checked = settings.hapticsEnabled,
                onCheckedChange = handleToggleHaptics
            )
        }
    }

    // Section 4: Delivery Reliability & Preview
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TomoSectionHeader(title = stringResource(R.string.settings_reliability_section))
        TomoCard(contentPadding = PaddingValues(0.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 60.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            if (canExactAlarm) {
                                R.string.settings_exact_alarm_ready
                            } else {
                                R.string.settings_exact_alarm_fallback
                            }
                        ),
                        color = if (canExactAlarm) c.inkPrimary else c.accent,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (!canExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    TomoOutlinePillButton(
                        text = stringResource(R.string.settings_exact_alarm_cta),
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        }
                    )
                } else {
                    TomoMonoBadge(text = stringResource(R.string.common_enabled), highlighted = false)
                }
            }

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 60.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_battery_title),
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.settings_battery_desc),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                if (isBatteryUnrestricted) {
                    TomoMonoBadge(text = stringResource(R.string.common_ok), highlighted = false)
                } else {
                    TomoOutlinePillButton(
                        text = stringResource(R.string.settings_battery_cta),
                        onClick = { openBatteryOptimizationSettings(context) }
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                TomoOutlinePillButton(
                    text = stringResource(R.string.settings_preview_cta),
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
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showSoundPickerSheet) {
        NotificationSoundPickerSheet(
            selectedSoundId = selectedSound.id,
            hapticsEnabled = settings.hapticsEnabled,
            onSelectSound = onSelectNotificationSound,
            onDismiss = { showSoundPickerSheet = false }
        )
    }

    if (pickingQuietStart) {
        DigitalTimePickerDialog(
            initialHour24 = settings.quietStartMinutes / 60,
            initialMinute = settings.quietStartMinutes % 60,
            title = stringResource(R.string.settings_quiet_start),
            initialClockFormat = settings.clockFormat,
            onDismiss = { pickingQuietStart = false },
            onConfirm = { h, m ->
                pickingQuietStart = false
                onUpdateQuietHours(true, h * 60 + m, settings.quietEndMinutes)
            }
        )
    }

    if (pickingQuietEnd) {
        DigitalTimePickerDialog(
            initialHour24 = settings.quietEndMinutes / 60,
            initialMinute = settings.quietEndMinutes % 60,
            title = stringResource(R.string.settings_quiet_end),
            initialClockFormat = settings.clockFormat,
            onDismiss = { pickingQuietEnd = false },
            onConfirm = { h, m ->
                pickingQuietEnd = false
                onUpdateQuietHours(true, settings.quietStartMinutes, h * 60 + m)
            }
        )
    }
}

@Composable
internal fun CalendarSettingsSubScreen(
    settings: AppSettings,
    hasCalendarPermission: Boolean,
    onConnectCalendar: () -> Unit,
    onManageCalendars: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current

    TomoCard(contentPadding = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 64.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_cal_primary_title),
                    color = c.inkPrimary,
                    fontFamily = TomoSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(
                        if (hasCalendarPermission) {
                            R.string.settings_cal_status_connected
                        } else {
                            R.string.settings_cal_status_disconnected
                        }
                    ),
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp
                )
            }
            if (hasCalendarPermission) {
                TomoOutlinePillButton(
                    text = stringResource(R.string.common_manage),
                    onClick = { openAppDetailsSettings(context) }
                )
            } else {
                TomoPrimaryPillButton(
                    text = stringResource(R.string.common_connect),
                    onClick = onConnectCalendar
                )
            }
        }

        if (hasCalendarPermission) {
            HorizontalDivider(thickness = 1.dp, color = c.hairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp)
                    .clickable(role = Role.Button, onClick = onManageCalendars)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_cal_visible_title),
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.settings_cal_visible_desc),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                TomoMonoBadge(
                    text = if (settings.visibleCalendarIds.isEmpty()) {
                        stringResource(R.string.settings_cal_visible_all)
                    } else {
                        stringResource(R.string.settings_cal_visible_count, settings.visibleCalendarIds.size)
                    },
                    highlighted = false
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        HorizontalDivider(thickness = 1.dp, color = c.hairline)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.recessed)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_cal_privacy_note),
                color = c.inkMuted,
                fontFamily = TomoSansFamily,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
internal fun AppearanceSettingsSubScreen(
    settings: AppSettings,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectClockFormat: (ClockFormat) -> Unit,
    onSelectAppLanguage: (String) -> Unit
) {
    val c = TomoThemeTokens.colors
    val currentLanguage = resolveCurrentLanguageTag(settings.appLanguage)

    TomoCard {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = stringResource(R.string.settings_theme_title),
                color = c.inkPrimary,
                fontFamily = TomoSansFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            TomoSegmentedControl(
                options = listOf(
                    ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                    ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                    ThemeMode.DARK to stringResource(R.string.settings_theme_dark)
                ),
                selected = settings.themeMode,
                onSelect = onSelectTheme
            )

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Text(
                text = stringResource(R.string.settings_clock_title),
                color = c.inkPrimary,
                fontFamily = TomoSansFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            TomoSegmentedControl(
                options = listOf(
                    ClockFormat.H12 to stringResource(R.string.settings_clock_12h),
                    ClockFormat.H24 to stringResource(R.string.settings_clock_24h)
                ),
                selected = settings.clockFormat,
                onSelect = onSelectClockFormat
            )

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.settings_language_title),
                    color = c.inkPrimary,
                    fontFamily = TomoSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.settings_language_desc),
                    color = c.inkMuted,
                    fontFamily = TomoSansFamily,
                    fontSize = 12.sp
                )
            }
            TomoSegmentedControl(
                options = listOf(
                    "system" to stringResource(R.string.settings_language_system),
                    "en" to stringResource(R.string.settings_language_en),
                    "ar" to stringResource(R.string.settings_language_ar)
                ),
                selected = currentLanguage,
                onSelect = onSelectAppLanguage
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CloudAndAiSettingsSubScreen(
    settings: AppSettings,
    cloudSession: CloudAccountSession,
    isSyncBusy: Boolean,
    isOnline: Boolean,
    onSaveSupabaseConfig: (serverUrl: String, anonKey: String) -> Unit,
    onClearSupabaseConfig: () -> Unit,
    onCloudUpload: () -> Unit,
    onCloudDownload: () -> Unit,
    onOpenSignIn: () -> Unit,
    onSignOutCloud: () -> Unit,
    onSendPasswordReset: (email: String) -> Unit,
    onDeleteCloudAccount: () -> Unit,
    onShowFeedback: (String) -> Unit
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current

    var urlInput by rememberSaveable(cloudSession.serverUrl) { mutableStateOf(cloudSession.serverUrl) }
    var keyInput by rememberSaveable(cloudSession.anonKey) { mutableStateOf(cloudSession.anonKey) }
    var serverValidationError by remember { mutableStateOf<String?>(null) }

    var showRestoreConfirm by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var forgotEmailInput by rememberSaveable { mutableStateOf(cloudSession.email) }

    var mcpExpanded by rememberSaveable { mutableStateOf(false) }
    var mcpLinkCopied by remember { mutableStateOf(false) }

    LaunchedEffect(mcpLinkCopied) {
        if (mcpLinkCopied) {
            delay(2_200L)
            mcpLinkCopied = false
        }
    }

    if (!isOnline) {
        TomoCard(recessed = true, contentPadding = PaddingValues(12.dp)) {
            Text(
                text = stringResource(R.string.settings_cloud_offline_notice),
                color = c.inkPrimary,
                fontFamily = TomoSansFamily,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }

    // Section 1: Option A BYO-Supabase Server Config
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TomoSectionHeader(title = stringResource(R.string.settings_cloud_byo_section))
        TomoCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.settings_cloud_byo_desc),
                    color = c.inkMuted,
                    fontFamily = TomoSansFamily,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.settings_cloud_url_label),
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = {
                            urlInput = it
                            serverValidationError = null
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.settings_cloud_url_placeholder),
                                color = c.inkMuted,
                                fontSize = 13.sp
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Next
                        ),
                        colors = settingsTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.settings_cloud_key_label),
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = {
                            keyInput = it
                            serverValidationError = null
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.settings_cloud_key_placeholder),
                                color = c.inkMuted,
                                fontSize = 13.sp
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        colors = settingsTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (serverValidationError != null) {
                    Text(
                        text = serverValidationError!!,
                        color = c.accent,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TomoPrimaryPillButton(
                        text = stringResource(R.string.settings_cloud_save_server),
                        onClick = {
                            val trimmedUrl = urlInput.trim()
                            val trimmedKey = keyInput.trim()
                            when {
                                !trimmedUrl.startsWith("https://") || trimmedUrl.length < 12 -> {
                                    serverValidationError = context.getString(R.string.settings_cloud_err_https)
                                }
                                trimmedKey.isBlank() -> {
                                    serverValidationError = context.getString(R.string.settings_cloud_err_key)
                                }
                                else -> {
                                    serverValidationError = null
                                    onSaveSupabaseConfig(trimmedUrl, trimmedKey)
                                }
                            }
                        }
                    )
                    if (cloudSession.isServerConfigured) {
                        TomoOutlinePillButton(
                            text = stringResource(R.string.settings_cloud_clear_server),
                            onClick = {
                                urlInput = ""
                                keyInput = ""
                                serverValidationError = null
                                onClearSupabaseConfig()
                            }
                        )
                    }
                }
            }
        }
    }

    // Section 2: Cloud Account & Sync Controls
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TomoSectionHeader(title = stringResource(R.string.settings_cloud_account_section))
        TomoCard {
            if (cloudSession.isSignedIn) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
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
                                text = formatLastSynced(context, cloudSession.lastSyncedEpochMs),
                                color = c.inkMuted,
                                fontFamily = TomoMonoFamily,
                                fontSize = 11.sp
                            )
                        }
                        if (isSyncBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = c.accent,
                                strokeWidth = 2.dp
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TomoPrimaryPillButton(
                            text = stringResource(R.string.settings_cloud_sync_up),
                            enabled = !isSyncBusy && isOnline,
                            onClick = onCloudUpload
                        )
                        TomoOutlinePillButton(
                            text = stringResource(R.string.settings_cloud_restore),
                            enabled = !isSyncBusy && isOnline,
                            onClick = { showRestoreConfirm = true }
                        )
                        TomoOutlinePillButton(
                            text = stringResource(R.string.settings_cloud_sign_out),
                            enabled = !isSyncBusy,
                            onClick = onSignOutCloud
                        )
                    }

                    HorizontalDivider(thickness = 1.dp, color = c.hairline)

                    OutlinedButton(
                        onClick = { showDeleteAccountConfirm = true },
                        enabled = !isSyncBusy && isOnline,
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
                            text = stringResource(R.string.settings_cloud_delete_account),
                            fontFamily = TomoSansFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (settings.profileName.isNotBlank()) {
                            stringResource(R.string.settings_cloud_local_named, settings.profileName)
                        } else {
                            stringResource(R.string.settings_cloud_local_title)
                        },
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.settings_cloud_local_desc),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TomoPrimaryPillButton(
                            text = stringResource(R.string.settings_cloud_sign_in_btn),
                            onClick = onOpenSignIn
                        )
                        if (cloudSession.isServerConfigured) {
                            TomoOutlinePillButton(
                                text = stringResource(R.string.welcome_forgot_password),
                                enabled = isOnline,
                                onClick = { showForgotPasswordDialog = true }
                            )
                        }
                    }
                }
            }
        }
    }

    // Section 3: 1-Link Remote AI (MCP) — clean expandable sub-card
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TomoSectionHeader(title = stringResource(R.string.settings_mcp_section))
        TomoCard(contentPadding = PaddingValues(0.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 60.dp)
                    .clickable(role = Role.Button) { mcpExpanded = !mcpExpanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_mcp_title),
                            color = c.inkPrimary,
                            fontFamily = TomoSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        TomoMonoBadge(
                            text = stringResource(R.string.settings_mcp_badge),
                            highlighted = false
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_mcp_collapsed_hint),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                Text(
                    text = stringResource(
                        if (mcpExpanded) R.string.settings_mcp_collapse else R.string.settings_mcp_expand
                    ),
                    color = c.accent,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            AnimatedVisibility(visible = mcpExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(thickness = 1.dp, color = c.hairline)
                    Text(
                        text = stringResource(R.string.settings_mcp_explanation),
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
                                copyText(context, "Tomo AI Link", TOMO_REMOTE_MCP_URL)
                                mcpLinkCopied = true
                                onShowFeedback(context.getString(R.string.common_copied))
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
                    TomoPrimaryPillButton(
                        text = stringResource(
                            if (mcpLinkCopied) R.string.settings_mcp_copied_cta else R.string.settings_mcp_copy_cta
                        ),
                        onClick = {
                            copyText(context, "Tomo AI Link", TOMO_REMOTE_MCP_URL)
                            mcpLinkCopied = true
                            onShowFeedback(context.getString(R.string.common_copied))
                        }
                    )
                }
            }
        }
    }

    if (showRestoreConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            containerColor = c.surface,
            title = {
                Text(
                    text = stringResource(R.string.settings_cloud_restore_confirm_title),
                    color = c.inkPrimary,
                    fontFamily = TomoSansFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_cloud_restore_confirm_body),
                    color = c.inkMuted,
                    fontFamily = TomoSansFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TomoPrimaryPillButton(
                    text = stringResource(R.string.common_restore),
                    onClick = {
                        showRestoreConfirm = false
                        onCloudDownload()
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showRestoreConfirm = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.common_cancel),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily
                    )
                }
            }
        )
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountConfirm = false },
            containerColor = c.surface,
            title = {
                Text(
                    text = stringResource(R.string.settings_cloud_delete_confirm_title),
                    color = c.inkPrimary,
                    fontFamily = TomoSansFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_cloud_delete_confirm_body),
                    color = c.inkMuted,
                    fontFamily = TomoSansFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TomoPrimaryPillButton(
                    text = stringResource(R.string.common_delete),
                    onClick = {
                        showDeleteAccountConfirm = false
                        onDeleteCloudAccount()
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteAccountConfirm = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.common_cancel),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily
                    )
                }
            }
        )
    }

    if (showForgotPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showForgotPasswordDialog = false },
            containerColor = c.surface,
            title = {
                Text(
                    text = stringResource(R.string.welcome_forgot_password),
                    color = c.inkPrimary,
                    fontFamily = TomoSansFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = forgotEmailInput,
                    onValueChange = { forgotEmailInput = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.welcome_email_placeholder),
                            color = c.inkMuted
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done
                    ),
                    colors = settingsTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TomoPrimaryPillButton(
                    text = stringResource(R.string.common_confirm),
                    onClick = {
                        val email = forgotEmailInput.trim()
                        if (email.contains("@")) {
                            showForgotPasswordDialog = false
                            onSendPasswordReset(email)
                        } else {
                            onShowFeedback(context.getString(R.string.welcome_forgot_enter_email))
                        }
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showForgotPasswordDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.common_cancel),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DataAndWidgetsSettingsSubScreen(
    archivedHabits: List<Habit>,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onImportJson: () -> Unit,
    onUnarchiveHabit: (Long) -> Unit,
    onDeleteArchivedHabit: (Long) -> Unit,
    onShowFeedback: (String) -> Unit
) {
    val c = TomoThemeTokens.colors
    var showWidgetsSheet by remember { mutableStateOf(false) }
    var showArchivedHabitsSheet by remember { mutableStateOf(false) }
    var showRestoreLocalConfirm by remember { mutableStateOf(false) }

    // Section 1: Home-Screen Widgets (3)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TomoSectionHeader(title = stringResource(R.string.settings_widgets_section))
        TomoCard(contentPadding = PaddingValues(0.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp)
                    .clickable(role = Role.Button) { showWidgetsSheet = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_widgets_title),
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.settings_widgets_desc),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                TomoOutlinePillButton(
                    text = stringResource(R.string.settings_widgets_open_cta),
                    onClick = { showWidgetsSheet = true }
                )
            }
        }
    }

    // Section 2: Local Backup & Export
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TomoSectionHeader(title = stringResource(R.string.settings_backup_section))
        TomoCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.settings_backup_title),
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.settings_backup_desc),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TomoOutlinePillButton(
                        text = stringResource(R.string.settings_export_json),
                        onClick = onExportJson
                    )
                    TomoOutlinePillButton(
                        text = stringResource(R.string.settings_export_csv),
                        onClick = onExportCsv
                    )
                    TomoOutlinePillButton(
                        text = stringResource(R.string.settings_restore_json),
                        onClick = { showRestoreLocalConfirm = true }
                    )
                }
            }
        }
    }

    // Section 3: Archived Habits
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TomoSectionHeader(title = stringResource(R.string.settings_archived_section))
        TomoCard(contentPadding = PaddingValues(0.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp)
                    .clickable(role = Role.Button) { showArchivedHabitsSheet = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_archived_title, archivedHabits.size),
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(
                            if (archivedHabits.isEmpty()) {
                                R.string.settings_archived_empty_sub
                            } else {
                                R.string.settings_archived_nonempty_sub
                            }
                        ),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                TomoMonoBadge(
                    text = stringResource(
                        if (archivedHabits.isEmpty()) R.string.common_empty else R.string.common_manage
                    ),
                    highlighted = false
                )
            }
        }
    }

    if (showWidgetsSheet) {
        WidgetsPinSheet(
            onShowFeedback = onShowFeedback,
            onDismiss = { showWidgetsSheet = false }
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

    if (showRestoreLocalConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreLocalConfirm = false },
            containerColor = c.surface,
            title = {
                Text(
                    text = stringResource(R.string.settings_restore_json_confirm_title),
                    color = c.inkPrimary,
                    fontFamily = TomoSansFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_restore_json_confirm_body),
                    color = c.inkMuted,
                    fontFamily = TomoSansFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TomoPrimaryPillButton(
                    text = stringResource(R.string.common_restore),
                    onClick = {
                        showRestoreLocalConfirm = false
                        onImportJson()
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showRestoreLocalConfirm = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.common_cancel),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily
                    )
                }
            }
        )
    }
}

@Composable
internal fun AboutSettingsSubScreen(
    installedVersion: String,
    supportsSelfUpdate: Boolean,
    onCheckUpdates: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TomoSectionHeader(title = stringResource(R.string.settings_about_section))
        TomoCard(contentPadding = PaddingValues(0.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp)
                    .clickable(role = Role.Button) { openExternalUrl(context, TOMO_PRIVACY_POLICY_URL) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_about_privacy_title),
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.settings_about_privacy_desc),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp)
                    .clickable(role = Role.Button) { openExternalUrl(context, TOMO_ACCOUNT_DELETION_URL) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_about_deletion_title),
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.settings_about_deletion_desc),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.settings_about_version_title),
                    color = c.inkPrimary,
                    fontFamily = TomoSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                TomoMonoBadge(text = "v$installedVersion", highlighted = false)
            }

            // Self-update row strictly visible on GitHub builds (never on Play flavor)
            if (supportsSelfUpdate) {
                HorizontalDivider(thickness = 1.dp, color = c.hairline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .clickable(role = Role.Button, onClick = onCheckUpdates)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_about_updates_title),
                            color = c.inkPrimary,
                            fontFamily = TomoSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.settings_about_updates_desc, installedVersion),
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                    }
                    TomoOutlinePillButton(
                        text = stringResource(R.string.common_check),
                        onClick = onCheckUpdates
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetsPinSheet(
    onShowFeedback: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun pinWidget(receiverClass: Class<*>) {
        val manager = AppWidgetManager.getInstance(context)
        if (manager.isRequestPinAppWidgetSupported) {
            val component = ComponentName(context, receiverClass)
            val ok = runCatching { manager.requestPinAppWidget(component, null, null) }.getOrDefault(false)
            if (ok) {
                onShowFeedback(context.getString(R.string.settings_widgets_pin_requested))
                onDismiss()
            } else {
                onShowFeedback(context.getString(R.string.settings_widgets_pin_unsupported))
            }
        } else {
            onShowFeedback(context.getString(R.string.settings_widgets_pin_unsupported))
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
                title = stringResource(R.string.settings_widgets_sheet_title),
                subtitle = stringResource(R.string.settings_widgets_sheet_sub),
                closeDescription = stringResource(R.string.common_close),
                onDismiss = onDismiss
            )
            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WidgetPinRow(
                    title = stringResource(R.string.settings_widget_today_name),
                    subtitle = stringResource(R.string.settings_widget_today_meta),
                    onPin = { pinWidget(TomoWidgetReceiver::class.java) }
                )
                WidgetPinRow(
                    title = stringResource(R.string.settings_widget_focus_name),
                    subtitle = stringResource(R.string.settings_widget_focus_meta),
                    onPin = { pinWidget(QuickFocusWidgetReceiver::class.java) }
                )
                WidgetPinRow(
                    title = stringResource(R.string.settings_widget_pinned_name),
                    subtitle = stringResource(R.string.settings_widget_pinned_meta),
                    onPin = { pinWidget(PinnedHabitWidgetReceiver::class.java) }
                )
            }
        }
    }
}

@Composable
private fun WidgetPinRow(
    title: String,
    subtitle: String,
    onPin: () -> Unit
) {
    val c = TomoThemeTokens.colors
    TomoCard(
        recessed = true,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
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
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp
                )
            }
            TomoPrimaryPillButton(
                text = stringResource(R.string.settings_widgets_pin_cta),
                onClick = onPin
            )
        }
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
                title = stringResource(R.string.settings_sound_title),
                subtitle = stringResource(R.string.settings_sound_sheet_sub),
                closeDescription = stringResource(R.string.settings_sound_close),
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
                    key = { it.id },
                    contentType = { "sound_row" }
                ) { sound ->
                    val isSelected = sound.id == selectedSoundId
                    val soundName = localizedSoundName(sound)
                    val soundDesc = localizedSoundSubtitle(sound)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 64.dp)
                            .semantics { selected = isSelected }
                            .clickable(role = Role.RadioButton) {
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
                        TomoRadioCircle(selected = isSelected)

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = soundName,
                                color = c.inkPrimary,
                                fontFamily = TomoSansFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = soundDesc,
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
                            color = if (isSelected) c.recessed else c.canvas,
                            border = BorderStroke(1.dp, if (isSelected) c.inkPrimary else c.hairline),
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
                                    contentDescription = stringResource(R.string.rem_play_sound_desc, soundName),
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.rem_play_sound),
                                    color = c.inkPrimary,
                                    fontFamily = TomoSansFamily,
                                    fontSize = 12.sp,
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
    var pendingDeleteHabit by remember { mutableStateOf<Habit?>(null) }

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
                title = stringResource(R.string.settings_archived_title, archivedHabits.size),
                subtitle = stringResource(R.string.settings_archived_nonempty_sub),
                closeDescription = stringResource(R.string.common_close),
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
                                painter = painterResource(id = TomoUiIcons.Archive),
                                contentDescription = null,
                                tint = c.inkMuted,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = stringResource(R.string.settings_archived_empty_sub),
                                color = c.inkPrimary,
                                fontFamily = TomoSansFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.settings_archived_empty_body),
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
                        key = { it.id },
                        contentType = { "archived_habit" }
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
                                        text = stringResource(R.string.common_restore),
                                        onClick = { onUnarchiveHabit(habit.id) }
                                    )
                                    OutlinedButton(
                                        onClick = { pendingDeleteHabit = habit },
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
                                            text = stringResource(R.string.common_delete),
                                            fontFamily = TomoSansFamily,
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

    pendingDeleteHabit?.let { habit ->
        AlertDialog(
            onDismissRequest = { pendingDeleteHabit = null },
            containerColor = c.surface,
            title = {
                Text(
                    text = stringResource(R.string.settings_archived_delete_title),
                    color = c.inkPrimary,
                    fontFamily = TomoSansFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_archived_delete_body, habit.name),
                    color = c.inkMuted,
                    fontFamily = TomoSansFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TomoPrimaryPillButton(
                    text = stringResource(R.string.common_delete),
                    onClick = {
                        pendingDeleteHabit = null
                        onDeleteArchivedHabit(habit.id)
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteHabit = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.common_cancel),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily
                    )
                }
            }
        )
    }
}

@Composable
private fun QuietTimeChip(
    label: String,
    timeText: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = c.recessed,
        border = BorderStroke(1.dp, c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier.defaultMinSize(minHeight = 52.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                color = c.inkMuted,
                fontFamily = TomoSansFamily,
                fontSize = 11.sp
            )
            Text(
                text = timeText,
                color = c.inkPrimary,
                fontFamily = TomoMonoFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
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
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        ) {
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
            .defaultMinSize(minHeight = 60.dp)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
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
            .defaultMinSize(minHeight = 60.dp)
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick)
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
    // WCAG AA >= 4.5:1 on both Light (#7D210E on #FBEAE6 = 8.1:1) and Dark (#F26444 on #33201B = 4.9:1)
    val fg = if (highlighted) {
        if (c.isDark) c.accent else Color(0xFF7D210E)
    } else {
        c.inkMuted
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, if (highlighted) c.accent.copy(alpha = 0.4f) else c.hairline),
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
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) c.inkPrimary else Color.Transparent)
                    .semantics { this.selected = active }
                    .clickable(role = Role.RadioButton) { onSelect(value) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (active) c.surface else c.inkMuted,
                    fontFamily = TomoSansFamily,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun settingsTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TomoThemeTokens.colors.inkPrimary,
    unfocusedBorderColor = TomoThemeTokens.colors.hairline,
    focusedContainerColor = TomoThemeTokens.colors.canvas,
    unfocusedContainerColor = TomoThemeTokens.colors.canvas,
    focusedTextColor = TomoThemeTokens.colors.inkPrimary,
    unfocusedTextColor = TomoThemeTokens.colors.inkPrimary,
    cursorColor = TomoThemeTokens.colors.accent
)

@Composable
internal fun localizedSoundName(sound: TomoNotificationSound): String = when (sound.id) {
    "braun_chime" -> stringResource(R.string.rem_sound_braun_chime)
    "warm_marimba" -> stringResource(R.string.rem_sound_warm_marimba)
    "glass_tap" -> stringResource(R.string.rem_sound_glass_tap)
    "bamboo_knock" -> stringResource(R.string.rem_sound_bamboo_knock)
    "deep_gong" -> stringResource(R.string.rem_sound_deep_gong)
    else -> sound.displayName
}

@Composable
private fun localizedSoundSubtitle(sound: TomoNotificationSound): String = when (sound.id) {
    "braun_chime" -> stringResource(R.string.rem_sound_braun_chime_desc)
    "warm_marimba" -> stringResource(R.string.rem_sound_warm_marimba_desc)
    "glass_tap" -> stringResource(R.string.rem_sound_glass_tap_desc)
    "bamboo_knock" -> stringResource(R.string.rem_sound_bamboo_knock_desc)
    "deep_gong" -> stringResource(R.string.rem_sound_deep_gong_desc)
    else -> sound.subtitle
}

private fun formatLastSynced(context: Context, epochMs: Long): String {
    if (epochMs <= 0L) return context.getString(R.string.settings_cloud_not_synced)
    val dt = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
    val formatted = dt.format(
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(Locale.getDefault())
    )
    return context.getString(R.string.settings_cloud_last_synced, formatted)
}

private fun copyText(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
}

private fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun openBatteryOptimizationSettings(context: Context) {
    val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(batteryIntent) }
        .onFailure { openAppDetailsSettings(context) }
}
