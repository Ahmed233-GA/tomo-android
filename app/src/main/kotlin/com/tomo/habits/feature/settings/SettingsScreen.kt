package com.tomo.habits.feature.settings

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import com.tomo.habits.R
import com.tomo.habits.core.cloud.CloudAccountSession
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.ClockFormat
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.NotificationMode
import com.tomo.habits.core.domain.ThemeMode
import com.tomo.habits.core.domain.TomoNotificationSound
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoIcon4Emblem
import com.tomo.habits.core.ui.components.TomoUiIcons
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoSansFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import kotlinx.coroutines.launch

enum class SettingsCategory {
    REMINDERS,
    CALENDAR,
    APPEARANCE,
    CLOUD_AI,
    DATA_WIDGETS,
    ABOUT
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    cloudSession: CloudAccountSession,
    hasCalendarPermission: Boolean,
    canExactAlarm: Boolean,
    activeCategory: SettingsCategory? = null,
    onSelectCategory: (SettingsCategory?) -> Unit = {},
    onSelectNotificationMode: (NotificationMode) -> Unit,
    onToggleSmartGapDelay: (Boolean) -> Unit,
    onUpdateQuietHours: (enabled: Boolean, startMinutes: Int, endMinutes: Int) -> Unit = { _, _, _ -> },
    onTestNotification: (NotificationMode) -> Unit,
    onConnectCalendar: () -> Unit,
    onManageCalendars: () -> Unit = {},
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectClockFormat: (ClockFormat) -> Unit,
    onSelectAppLanguage: (String) -> Unit = {},
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onImportJson: () -> Unit,
    onSaveSupabaseConfig: (serverUrl: String, anonKey: String) -> Unit = { _, _ -> },
    onClearSupabaseConfig: () -> Unit = {},
    onCloudUpload: () -> Unit,
    onCloudDownload: () -> Unit,
    onOpenSignIn: () -> Unit,
    onSignOutCloud: () -> Unit,
    onSendPasswordReset: (email: String) -> Unit = {},
    onDeleteCloudAccount: () -> Unit = {},
    isSyncBusy: Boolean = false,
    onCheckUpdates: () -> Unit,
    statusMessage: String?,
    onConsumeStatusMessage: () -> Unit = {},
    onSelectNotificationSound: (String) -> Unit = {},
    onToggleHaptics: (Boolean) -> Unit = {},
    archivedHabits: List<Habit> = emptyList(),
    onUnarchiveHabit: (Long) -> Unit = {},
    onDeleteArchivedHabit: (Long) -> Unit = {},
    onPreviewMode: ((NotificationMode, String, Boolean) -> Unit)? = null
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val installedVersion = remember(context) {
        FlavorUpdateBridge.getInstalledVersionName(context)
    }

    var localCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    val effectiveCategory = activeCategory ?: localCategory
    val navigateCategory: (SettingsCategory?) -> Unit = { next ->
        localCategory = next
        onSelectCategory(next)
    }

    LaunchedEffect(activeCategory) {
        localCategory = activeCategory
    }

    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = statusMessage,
                duration = SnackbarDuration.Short
            )
            onConsumeStatusMessage()
        }
    }

    val showFeedback: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
    ) {
        if (effectiveCategory == null) {
            SettingsCategoryHub(
                settings = settings,
                cloudSession = cloudSession,
                hasCalendarPermission = hasCalendarPermission,
                archivedCount = archivedHabits.size,
                installedVersion = installedVersion,
                onOpenCategory = { navigateCategory(it) }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(c.canvas)
            ) {
                SettingsSubScreenTopBar(
                    title = stringResource(categoryTitleRes(effectiveCategory)),
                    onBack = { navigateCategory(null) }
                )
                HorizontalDivider(thickness = 1.dp, color = c.hairline)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (effectiveCategory) {
                        SettingsCategory.REMINDERS -> {
                            RemindersSettingsSubScreen(
                                settings = settings,
                                canExactAlarm = canExactAlarm,
                                onSelectNotificationMode = onSelectNotificationMode,
                                onToggleSmartGapDelay = onToggleSmartGapDelay,
                                onUpdateQuietHours = onUpdateQuietHours,
                                onSelectNotificationSound = onSelectNotificationSound,
                                onToggleHaptics = onToggleHaptics,
                                onTestNotification = onTestNotification,
                                onPreviewMode = onPreviewMode
                            )
                        }

                        SettingsCategory.CALENDAR -> {
                            CalendarSettingsSubScreen(
                                settings = settings,
                                hasCalendarPermission = hasCalendarPermission,
                                onConnectCalendar = onConnectCalendar,
                                onManageCalendars = onManageCalendars
                            )
                        }

                        SettingsCategory.APPEARANCE -> {
                            AppearanceSettingsSubScreen(
                                settings = settings,
                                onSelectTheme = onSelectTheme,
                                onSelectClockFormat = onSelectClockFormat,
                                onSelectAppLanguage = { langTag ->
                                    onSelectAppLanguage(langTag)
                                    applyAppLocale(langTag)
                                }
                            )
                        }

                        SettingsCategory.CLOUD_AI -> {
                            CloudAndAiSettingsSubScreen(
                                settings = settings,
                                cloudSession = cloudSession,
                                isSyncBusy = isSyncBusy,
                                isOnline = isNetworkAvailable(context),
                                onSaveSupabaseConfig = { url, key ->
                                    onSaveSupabaseConfig(url, key)
                                    showFeedback(context.getString(R.string.settings_cloud_server_saved))
                                },
                                onClearSupabaseConfig = onClearSupabaseConfig,
                                onCloudUpload = onCloudUpload,
                                onCloudDownload = onCloudDownload,
                                onOpenSignIn = onOpenSignIn,
                                onSignOutCloud = onSignOutCloud,
                                onSendPasswordReset = onSendPasswordReset,
                                onDeleteCloudAccount = onDeleteCloudAccount,
                                onShowFeedback = showFeedback
                            )
                        }

                        SettingsCategory.DATA_WIDGETS -> {
                            DataAndWidgetsSettingsSubScreen(
                                archivedHabits = archivedHabits,
                                onExportJson = onExportJson,
                                onExportCsv = onExportCsv,
                                onImportJson = onImportJson,
                                onUnarchiveHabit = onUnarchiveHabit,
                                onDeleteArchivedHabit = onDeleteArchivedHabit,
                                onShowFeedback = showFeedback
                            )
                        }

                        SettingsCategory.ABOUT -> {
                            AboutSettingsSubScreen(
                                installedVersion = installedVersion,
                                supportsSelfUpdate = FlavorUpdateBridge.supportsSelfUpdate,
                                onCheckUpdates = onCheckUpdates
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(64.dp))
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) { data ->
            Snackbar(
                containerColor = c.inkPrimary,
                contentColor = c.canvas,
                shape = RoundedCornerShape(12.dp)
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
                        text = data.visuals.message,
                        color = c.canvas,
                        fontFamily = TomoSansFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryHub(
    settings: AppSettings,
    cloudSession: CloudAccountSession,
    hasCalendarPermission: Boolean,
    archivedCount: Int,
    installedVersion: String,
    onOpenCategory: (SettingsCategory) -> Unit
) {
    val c = TomoThemeTokens.colors
    val modeLabel = when (settings.notificationMode) {
        NotificationMode.TOP_SHADE_INLINE -> stringResource(R.string.rem_mode_top_shade)
        NotificationMode.BOTTOM_QUICK_LOG_SHEET -> stringResource(R.string.rem_mode_quick_sheet)
    }
    val soundLabel = localizedSoundName(TomoNotificationSound.fromId(settings.notificationSoundId))
    val themeLabel = when (settings.themeMode) {
        ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
        ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
        ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
    }
    val clockLabel = when (settings.clockFormat) {
        ClockFormat.H12 -> stringResource(R.string.common_12h)
        ClockFormat.H24 -> stringResource(R.string.common_24h)
    }
    val langLabel = when (resolveCurrentLanguageTag(settings.appLanguage)) {
        "ar" -> stringResource(R.string.settings_language_ar)
        "en" -> stringResource(R.string.settings_language_en)
        else -> stringResource(R.string.settings_language_system)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TomoIcon4Emblem(size = 34.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_title),
                    color = c.inkPrimary,
                    fontFamily = TomoSansFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.settings_version_line, installedVersion),
                    color = c.inkMuted,
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        TomoCard(contentPadding = PaddingValues(0.dp)) {
            SettingsCategoryRow(
                iconRes = TomoUiIcons.Bell,
                title = stringResource(R.string.settings_cat_reminders_title),
                subtitle = stringResource(R.string.settings_cat_reminders_sub, modeLabel, soundLabel),
                onClick = { onOpenCategory(SettingsCategory.REMINDERS) }
            )
            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            SettingsCategoryRow(
                iconRes = TomoUiIcons.Calendar,
                title = stringResource(R.string.settings_cat_calendar_title),
                subtitle = stringResource(
                    if (hasCalendarPermission) {
                        R.string.settings_cat_calendar_sub_on
                    } else {
                        R.string.settings_cat_calendar_sub_off
                    }
                ),
                onClick = { onOpenCategory(SettingsCategory.CALENDAR) }
            )
            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            SettingsCategoryRow(
                iconRes = TomoUiIcons.Palette,
                title = stringResource(R.string.settings_cat_appearance_title),
                subtitle = stringResource(R.string.settings_cat_appearance_sub, themeLabel, clockLabel, langLabel),
                onClick = { onOpenCategory(SettingsCategory.APPEARANCE) }
            )
            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            SettingsCategoryRow(
                iconRes = TomoUiIcons.Cloud,
                title = stringResource(R.string.settings_cat_cloud_title),
                subtitle = if (cloudSession.isSignedIn) {
                    stringResource(R.string.settings_cat_cloud_sub_signed_in, cloudSession.email)
                } else {
                    stringResource(R.string.settings_cat_cloud_sub_local)
                },
                onClick = { onOpenCategory(SettingsCategory.CLOUD_AI) }
            )
            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            SettingsCategoryRow(
                iconRes = TomoUiIcons.Widgets,
                title = stringResource(R.string.settings_cat_data_title),
                subtitle = stringResource(R.string.settings_cat_data_sub, archivedCount),
                onClick = { onOpenCategory(SettingsCategory.DATA_WIDGETS) }
            )
            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            SettingsCategoryRow(
                iconRes = TomoUiIcons.Info,
                title = stringResource(R.string.settings_cat_about_title),
                subtitle = stringResource(R.string.settings_cat_about_sub, installedVersion),
                onClick = { onOpenCategory(SettingsCategory.ABOUT) }
            )
        }

        Spacer(modifier = Modifier.height(64.dp))
    }
}

@Composable
private fun SettingsCategoryRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.recessed)
                .border(1.dp, c.hairline, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = c.inkPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = c.inkPrimary,
                fontFamily = TomoSansFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = c.inkMuted,
                fontFamily = TomoSansFamily,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = c.inkMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsSubScreenTopBar(
    title: String,
    onBack: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.surface)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
                tint = c.inkPrimary
            )
        }
        Text(
            text = title,
            color = c.inkPrimary,
            fontFamily = TomoSansFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        )
    }
}

private fun categoryTitleRes(category: SettingsCategory): Int = when (category) {
    SettingsCategory.REMINDERS -> R.string.settings_cat_reminders_title
    SettingsCategory.CALENDAR -> R.string.settings_cat_calendar_title
    SettingsCategory.APPEARANCE -> R.string.settings_cat_appearance_title
    SettingsCategory.CLOUD_AI -> R.string.settings_cat_cloud_title
    SettingsCategory.DATA_WIDGETS -> R.string.settings_cat_data_title
    SettingsCategory.ABOUT -> R.string.settings_cat_about_title
}

internal fun applyAppLocale(languageTag: String) {
    val locales = when (languageTag) {
        "en" -> LocaleListCompat.forLanguageTags("en")
        "ar" -> LocaleListCompat.forLanguageTags("ar")
        else -> LocaleListCompat.getEmptyLocaleList()
    }
    AppCompatDelegate.setApplicationLocales(locales)
}

internal fun resolveCurrentLanguageTag(savedTag: String): String {
    val appLocales = AppCompatDelegate.getApplicationLocales()
    if (!appLocales.isEmpty) {
        val tag = appLocales.toLanguageTags()
        if (tag.startsWith("ar")) return "ar"
        if (tag.startsWith("en")) return "en"
    }
    return when (savedTag) {
        "ar", "en" -> savedTag
        else -> "system"
    }
}

internal fun isNetworkAvailable(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
