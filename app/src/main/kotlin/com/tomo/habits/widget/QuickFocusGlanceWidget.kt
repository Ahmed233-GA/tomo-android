package com.tomo.habits.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.tomo.habits.R
import com.tomo.habits.TomoApplication
import com.tomo.habits.core.domain.ActiveFocusState
import com.tomo.habits.core.domain.FocusMode
import com.tomo.habits.core.domain.FocusPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val KEY_FOCUS_REVISION = intPreferencesKey("quick_focus_widget_revision")

class QuickFocusGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(140.dp, 72.dp),
            DpSize(260.dp, 72.dp),
            DpSize(200.dp, 140.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? TomoApplication
        val initial = withContext(Dispatchers.IO) {
            loadInitialData(app)
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val revision = prefs[KEY_FOCUS_REVISION] ?: 0
            val size = LocalSize.current

            val focusState = if (app != null) {
                app.container.settingsRepository.activeFocusStateFlow
                    .collectAsState(initial = initial.focusState).value
            } else {
                initial.focusState
            }

            var todayMinutes by remember { mutableIntStateOf(initial.todayMinutes) }
            LaunchedEffect(revision, focusState.isActive, focusState.completedRounds) {
                if (app != null) {
                    todayMinutes = withContext(Dispatchers.IO) {
                        val startOfDayMs = LocalDate.now()
                            .atStartOfDay(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                        app.container.habitRepository.getTotalFocusMinutesSince(startOfDayMs)
                    }
                }
            }

            GlanceTheme {
                QuickFocusWidgetContent(
                    context = context,
                    widgetSize = size,
                    focusState = focusState,
                    todayMinutes = todayMinutes
                )
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable
    ) {
        val fallback = RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, context.getString(R.string.widget_focus_fallback))
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    private data class InitialFocusWidgetData(
        val focusState: ActiveFocusState,
        val todayMinutes: Int
    )

    private suspend fun loadInitialData(app: TomoApplication?): InitialFocusWidgetData {
        if (app == null) return InitialFocusWidgetData(ActiveFocusState(), 0)
        val focusState = app.container.settingsRepository.getActiveFocusStateOnce()
        val startOfDayMs = LocalDate.now()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val todayMinutes = app.container.habitRepository.getTotalFocusMinutesSince(startOfDayMs)
        return InitialFocusWidgetData(focusState = focusState, todayMinutes = todayMinutes)
    }

    @Composable
    private fun QuickFocusWidgetContent(
        context: Context,
        widgetSize: DpSize,
        focusState: ActiveFocusState,
        todayMinutes: Int
    ) {
        val openAction = actionStartActivity(mainActivityIntent(context, openQuickFocus = true))
        val isRunning = focusState.isActive && focusState.isRunning
        val isPaused = focusState.isActive && !focusState.isRunning
        val habitLabel = focusState.habitName.ifBlank { context.getString(R.string.widget_focus_deep) }
        val todayFormatted = formatWidgetDuration(context, todayMinutes)
        val todayLabel = context.getString(R.string.widget_focus_today_mins, todayFormatted)
        val buttonLabel = context.getString(
            if (focusState.isActive) R.string.widget_focus_open else R.string.widget_focus_start
        )

        val isTall = widgetSize.height >= 110.dp
        val isCompactRow = !isTall && widgetSize.width < 210.dp

        when {
            isCompactRow -> {
                TomoWidgetShell(horizontalPadding = 10.dp, verticalPadding = 8.dp) {
                    Row(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .clickable(openAction),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            FocusTimerReadout(
                                context = context,
                                focusState = focusState,
                                textSizeSp = 18f
                            )
                            Text(
                                text = when {
                                    isRunning -> habitLabel
                                    isPaused -> context.getString(R.string.widget_focus_paused)
                                    else -> todayLabel
                                },
                                maxLines = 1,
                                style = TextStyle(
                                    color = TomoWidgetPalette.inkMuted,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            )
                        }
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Box(
                            modifier = GlanceModifier
                                .size(width = 54.dp, height = 48.dp)
                                .background(TomoWidgetPalette.accent)
                                .cornerRadius(10.dp)
                                .clickable(openAction),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = buttonLabel,
                                maxLines = 1,
                                style = TextStyle(
                                    color = TomoWidgetPalette.onAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }

            !isTall -> {
                TomoWidgetShell(horizontalPadding = 12.dp, verticalPadding = 8.dp) {
                    Row(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .clickable(openAction),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = habitLabel,
                                maxLines = 1,
                                style = TextStyle(
                                    color = TomoWidgetPalette.inkPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Spacer(modifier = GlanceModifier.height(2.dp))
                            Text(
                                text = when {
                                    isRunning -> "${phaseTitle(context, focusState)} · $todayLabel"
                                    isPaused -> "${context.getString(R.string.widget_focus_paused)} · $todayLabel"
                                    else -> todayLabel
                                },
                                maxLines = 1,
                                style = TextStyle(
                                    color = TomoWidgetPalette.inkMuted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            )
                        }
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        FocusTimerReadout(
                            context = context,
                            focusState = focusState,
                            textSizeSp = 20f
                        )
                        Spacer(modifier = GlanceModifier.width(10.dp))
                        Box(
                            modifier = GlanceModifier
                                .size(width = 64.dp, height = 48.dp)
                                .background(TomoWidgetPalette.accent)
                                .cornerRadius(10.dp)
                                .clickable(openAction),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = buttonLabel,
                                maxLines = 1,
                                style = TextStyle(
                                    color = TomoWidgetPalette.onAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }

            else -> {
                TomoWidgetShell(horizontalPadding = 15.dp, verticalPadding = 12.dp) {
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .clickable(openAction),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = habitLabel,
                            modifier = GlanceModifier.defaultWeight(),
                            maxLines = 1,
                            style = TextStyle(
                                color = TomoWidgetPalette.inkPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Box(
                            modifier = GlanceModifier
                                .background(TomoWidgetPalette.recessed)
                                .cornerRadius(6.dp)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = todayLabel,
                                maxLines = 1,
                                style = TextStyle(
                                    color = TomoWidgetPalette.inkMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = FontFamily.Monospace
                                )
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.defaultWeight())

                    Column(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .clickable(openAction)
                    ) {
                        FocusTimerReadout(
                            context = context,
                            focusState = focusState,
                            textSizeSp = 24f
                        )
                        Text(
                            text = when {
                                isRunning -> "${phaseTitle(context, focusState)} · ${context.getString(R.string.widget_focus_active)}"
                                isPaused -> "${phaseTitle(context, focusState)} · ${context.getString(R.string.widget_focus_paused)}"
                                else -> context.getString(R.string.widget_focus_quick_25m)
                            },
                            maxLines = 1,
                            style = TextStyle(
                                color = TomoWidgetPalette.inkMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        )
                    }

                    Spacer(modifier = GlanceModifier.defaultWeight())

                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .background(TomoWidgetPalette.accent)
                            .cornerRadius(10.dp)
                            .clickable(openAction),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = context.getString(
                                if (focusState.isActive) R.string.widget_focus_open_full else R.string.widget_focus_start
                            ),
                            maxLines = 1,
                            style = TextStyle(
                                color = TomoWidgetPalette.onAccent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun FocusTimerReadout(
        context: Context,
        focusState: ActiveFocusState,
        textSizeSp: Float
    ) {
        if (focusState.isActive && focusState.isRunning) {
            val isCountdown = focusState.mode == FocusMode.POMODORO ||
                focusState.phase != FocusPhase.WORK
            val baseElapsedRealtime = computeChronometerBase(focusState, isCountdown)
            // Uses values/colors.xml & values-night/colors.xml for automatic dark/light parity
            val inkColorInt = ContextCompat.getColor(context, R.color.widget_ink_primary)

            val remoteViews = remember(baseElapsedRealtime, isCountdown, inkColorInt, textSizeSp) {
                RemoteViews(context.packageName, R.layout.tomo_widget_chronometer).apply {
                    setChronometer(
                        R.id.tomo_widget_chronometer,
                        baseElapsedRealtime,
                        null,
                        true
                    )
                    setChronometerCountDown(R.id.tomo_widget_chronometer, isCountdown)
                    setTextColor(R.id.tomo_widget_chronometer, inkColorInt)
                    setTextViewTextSize(
                        R.id.tomo_widget_chronometer,
                        TypedValue.COMPLEX_UNIT_SP,
                        textSizeSp
                    )
                }
            }
            AndroidRemoteViews(remoteViews = remoteViews)
        } else {
            val staticText = if (focusState.isActive) {
                val nowElapsed = SystemClock.elapsedRealtime()
                val seconds = if (focusState.mode == FocusMode.POMODORO || focusState.phase != FocusPhase.WORK) {
                    focusState.currentRemainingSeconds(nowElapsed)
                } else {
                    focusState.currentElapsedSeconds(nowElapsed)
                }
                formatTimerSeconds(seconds)
            } else {
                "25:00"
            }
            Text(
                text = staticText,
                maxLines = 1,
                style = TextStyle(
                    color = TomoWidgetPalette.inkPrimary,
                    fontSize = textSizeSp.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            )
        }
    }

    private fun computeChronometerBase(state: ActiveFocusState, isCountdown: Boolean): Long {
        val nowElapsed = SystemClock.elapsedRealtime()
        val segStart = if (state.segmentStartElapsedMs > 0L) state.segmentStartElapsedMs else nowElapsed
        return if (isCountdown) {
            val remainingMs = state.currentRemainingSeconds(nowElapsed).toLong() * 1000L
            nowElapsed + remainingMs
        } else {
            segStart - (state.accumulatedSeconds.toLong() * 1000L)
        }
    }

    private fun formatTimerSeconds(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    private fun phaseTitle(context: Context, state: ActiveFocusState): String = when (state.phase) {
        FocusPhase.WORK -> if (state.mode == FocusMode.STOPWATCH) {
            context.getString(R.string.widget_focus_stopwatch)
        } else {
            context.getString(R.string.focus_phase_work)
        }
        FocusPhase.SHORT_BREAK -> context.getString(R.string.widget_focus_short_break)
        FocusPhase.LONG_BREAK -> context.getString(R.string.widget_focus_long_break)
    }
}

class QuickFocusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickFocusGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleNextMidnight(context)
    }
}

internal suspend fun refreshQuickFocusWidgets(
    appContext: Context,
    manager: GlanceAppWidgetManager
) {
    val widget = QuickFocusGlanceWidget()
    val ids = manager.getGlanceIds(QuickFocusGlanceWidget::class.java)
    for (glanceId in ids) {
        updateAppWidgetState(appContext, glanceId) { prefs ->
            prefs[KEY_FOCUS_REVISION] = (prefs[KEY_FOCUS_REVISION] ?: 0) + 1
        }
    }
    widget.updateAll(appContext)
}
