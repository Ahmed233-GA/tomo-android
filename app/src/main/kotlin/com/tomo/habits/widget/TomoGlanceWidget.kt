package com.tomo.habits.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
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
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import com.tomo.habits.MainActivity
import com.tomo.habits.R
import com.tomo.habits.TomoApplication
import com.tomo.habits.core.data.toDomain
import com.tomo.habits.core.domain.ClockFormat
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.FreeGapScanner
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.ScheduleEvaluator
import com.tomo.habits.feature.calendar.CalendarEventQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val KEY_HABIT_ID = ActionParameters.Key<Long>("habit_id")
private val KEY_REVISION = intPreferencesKey("tomo_widget_revision")

internal data class WidgetHabitRow(
    val habit: Habit,
    val entry: HabitEntry?,
    val isDone: Boolean,
    val progressLabel: String
)

class TomoGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(180.dp, 120.dp),
            DpSize(280.dp, 140.dp),
            DpSize(280.dp, 240.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? TomoApplication
        val initial = withContext(Dispatchers.IO) {
            loadInitialData(context, app)
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val revision = prefs[KEY_REVISION] ?: 0
            val size = LocalSize.current
            val isDark = context.isWidgetDarkTheme()
            val today = LocalDate.now()
            val todayEpoch = today.toEpochDay()

            val habits = if (app != null) {
                remember {
                    app.container.habitRepository.observeActiveHabits()
                }.collectAsState(initial = initial.habits).value
            } else {
                initial.habits
            }

            // Scoped single-day Room query (drops full-table observeAllEntries!)
            val todayEntries = if (app != null) {
                remember(todayEpoch) {
                    app.container.database.habitEntryDao()
                        .observeEntriesInRange(todayEpoch, todayEpoch)
                        .map { list -> list.map { it.toDomain() } }
                }.collectAsState(initial = initial.entries).value
            } else {
                initial.entries
            }

            var nextGapLabel by remember { mutableStateOf(initial.nextGapLabel) }
            LaunchedEffect(revision) {
                if (revision > 0 && app != null) {
                    nextGapLabel = withContext(Dispatchers.IO) {
                        val settings = app.container.settingsRepository.getSettingsOnce()
                        computeNextGapLabel(
                            context = context,
                            visibleCalendarIds = settings.visibleCalendarIds,
                            clockFormat = settings.clockFormat
                        )
                    }
                }
            }

            val entriesByHabit = remember(todayEntries) {
                todayEntries.associateBy { it.habitId }
            }
            val allDueRows = remember(habits, entriesByHabit, todayEpoch) {
                habits
                    .filter { ScheduleEvaluator.isDueOn(it, today) }
                    .map { habit ->
                        val entry = entriesByHabit[habit.id]
                        val isDone = ScheduleEvaluator.isDaySatisfied(habit, entry, today)
                        WidgetHabitRow(
                            habit = habit,
                            entry = entry,
                            isDone = isDone,
                            progressLabel = formatHabitStatus(context, habit, entry, isDone)
                        )
                    }
                    .sortedWith(compareBy<WidgetHabitRow> { it.isDone }.thenBy { it.habit.sortOrder })
            }
            val doneCount = allDueRows.count { it.isDone }

            GlanceTheme {
                TomoWidgetContent(
                    context = context,
                    widgetSize = size,
                    isDark = isDark,
                    doneCount = doneCount,
                    totalCount = allDueRows.size,
                    nextGapLabel = nextGapLabel,
                    rows = allDueRows.take(8)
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
            setTextViewText(android.R.id.text1, context.getString(R.string.widget_fallback_today))
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    private data class InitialWidgetData(
        val habits: List<Habit>,
        val entries: List<HabitEntry>,
        val nextGapLabel: String
    )

    private suspend fun loadInitialData(context: Context, app: TomoApplication?): InitialWidgetData {
        if (app == null) {
            return InitialWidgetData(
                habits = emptyList(),
                entries = emptyList(),
                nextGapLabel = context.getString(R.string.widget_all_clear)
            )
        }
        val todayEpoch = LocalDate.now().toEpochDay()
        val habits = app.container.habitRepository.getActiveHabitsOnce()
        val entries = app.container.habitRepository.getEntriesForDay(todayEpoch)
        val settings = app.container.settingsRepository.getSettingsOnce()
        val nextGapLabel = computeNextGapLabel(
            context = context,
            visibleCalendarIds = settings.visibleCalendarIds,
            clockFormat = settings.clockFormat
        )
        return InitialWidgetData(
            habits = habits,
            entries = entries,
            nextGapLabel = nextGapLabel
        )
    }

    private fun formatHabitStatus(
        context: Context,
        habit: Habit,
        entry: HabitEntry?,
        isDone: Boolean
    ): String {
        if (entry?.status == EntryStatus.SKIPPED) return context.getString(R.string.widget_rest_day)
        return when (habit.logType) {
            HabitLogType.CHECK -> context.getString(
                if (isDone) R.string.widget_done else R.string.widget_tap_to_check
            )
            HabitLogType.COUNTER -> {
                val cur = (entry?.value ?: 0.0).toInt()
                val target = habit.targetValue.toInt().coerceAtLeast(1)
                val unit = habit.unit.trim()
                if (unit.isNotEmpty()) "$cur/$target $unit" else "$cur/$target"
            }
            HabitLogType.MANUAL_NOTE -> when {
                isDone && entry?.note?.isNotBlank() == true -> entry.note
                isDone -> context.getString(R.string.widget_logged)
                else -> context.getString(R.string.widget_tap_to_log)
            }
        }
    }

    private fun computeNextGapLabel(
        context: Context,
        visibleCalendarIds: Set<Long>,
        clockFormat: ClockFormat
    ): String {
        if (!CalendarEventQuery.hasReadPermission(context)) {
            return context.getString(R.string.widget_all_clear)
        }

        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = LocalDate.now(zone)
        val dayEndMillis = today.atTime(LocalTime.of(22, 30)).atZone(zone).toInstant().toEpochMilli()
        if (dayEndMillis <= nowMillis) {
            return context.getString(R.string.widget_all_clear)
        }

        val events = CalendarEventQuery.queryEventsInRange(
            context = context,
            startMillis = nowMillis,
            endMillis = dayEndMillis,
            visibleCalendarIds = visibleCalendarIds,
            fallbackNoTitle = context.getString(R.string.cal_busy),
            fallbackCalendarName = context.getString(R.string.nav_calendar)
        )
        if (events.isEmpty()) {
            return context.getString(R.string.widget_all_clear)
        }

        val gap = FreeGapScanner.findCurrentOrNextFreeGap(
            events = events,
            nowMillis = nowMillis,
            dayEndMillis = dayEndMillis
        ) ?: return context.getString(R.string.widget_busy_evening)

        val startStr = "\u2066${formatShortTime(gap.startMillis, clockFormat, zone)}\u2069"
        val endStr = "\u2066${formatShortTime(gap.endMillis, clockFormat, zone)}\u2069"
        val durationStr = formatWidgetDuration(context, gap.durationMinutes)
        return context.getString(R.string.widget_next_free_gap, startStr, endStr, durationStr)
    }

    private fun formatShortTime(millis: Long, clockFormat: ClockFormat, zone: ZoneId): String {
        val localTime = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime()
        val pattern = if (clockFormat == ClockFormat.H24) "HH:mm" else "h:mm a"
        return localTime.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }

    @Composable
    private fun TomoWidgetContent(
        context: Context,
        widgetSize: DpSize,
        isDark: Boolean,
        doneCount: Int,
        totalCount: Int,
        nextGapLabel: String,
        rows: List<WidgetHabitRow>
    ) {
        val isCompact = widgetSize.width < 240.dp && widgetSize.height < 180.dp
        val isLarge = widgetSize.height >= 190.dp

        TomoWidgetShell(horizontalPadding = 15.dp, verticalPadding = 15.dp) {
            if (isCompact) {
                CompactWidgetBody(
                    context = context,
                    isDark = isDark,
                    doneCount = doneCount,
                    totalCount = totalCount,
                    nextRow = rows.firstOrNull()
                )
            } else {
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(24.dp)
                            .background(TomoWidgetPalette.iconBadgeBg)
                            .cornerRadius(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(widgetLogoDrawableRes(isDark)),
                            contentDescription = context.getString(R.string.app_name),
                            modifier = GlanceModifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Text(
                        text = context.getString(R.string.widget_today_title),
                        modifier = GlanceModifier.defaultWeight(),
                        maxLines = 1,
                        style = TextStyle(
                            color = TomoWidgetPalette.inkPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Box(
                        modifier = GlanceModifier
                            .background(TomoWidgetPalette.recessed)
                            .cornerRadius(8.dp)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = context.getString(R.string.widget_today_done_count, doneCount, totalCount),
                            maxLines = 1,
                            style = TextStyle(
                                color = if (totalCount > 0 && doneCount == totalCount) {
                                    TomoWidgetPalette.accentOnRecessed
                                } else {
                                    TomoWidgetPalette.inkPrimary
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.Monospace
                            )
                        )
                    }
                }

                if (isLarge) {
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .background(TomoWidgetPalette.recessed)
                            .cornerRadius(8.dp)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .clickable(actionStartActivity<MainActivity>()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = nextGapLabel,
                            maxLines = 1,
                            style = TextStyle(
                                color = TomoWidgetPalette.inkMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.Monospace
                            )
                        )
                    }
                    Spacer(modifier = GlanceModifier.height(6.dp))
                } else {
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = nextGapLabel,
                        maxLines = 1,
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .clickable(actionStartActivity<MainActivity>()),
                        style = TextStyle(
                            color = TomoWidgetPalette.inkMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Monospace
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                }

                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(TomoWidgetPalette.hairline)
                ) {}

                Spacer(modifier = GlanceModifier.height(6.dp))

                if (rows.isEmpty()) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .clickable(actionStartActivity<MainActivity>()),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = context.getString(R.string.widget_no_habits_due),
                            maxLines = 1,
                            style = TextStyle(
                                color = TomoWidgetPalette.inkMuted,
                                fontSize = 12.sp
                            )
                        )
                    }
                } else {
                    LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                        items(items = rows, itemId = { it.habit.id }) { row ->
                            TomoWidgetHabitRow(row = row, showProgressLabel = true)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun CompactWidgetBody(
        context: Context,
        isDark: Boolean,
        doneCount: Int,
        totalCount: Int,
        nextRow: WidgetHabitRow?
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .size(20.dp)
                    .background(TomoWidgetPalette.iconBadgeBg)
                    .cornerRadius(5.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(widgetLogoDrawableRes(isDark)),
                    contentDescription = context.getString(R.string.app_name),
                    modifier = GlanceModifier.size(18.dp)
                )
            }
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = context.getString(R.string.widget_today_short),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
                style = TextStyle(
                    color = TomoWidgetPalette.inkPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = "$doneCount/$totalCount",
                maxLines = 1,
                style = TextStyle(
                    color = if (totalCount > 0 && doneCount == totalCount) {
                        TomoWidgetPalette.accent
                    } else {
                        TomoWidgetPalette.inkPrimary
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            )
        }

        Spacer(modifier = GlanceModifier.height(6.dp))
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(TomoWidgetPalette.hairline)
        ) {}
        Spacer(modifier = GlanceModifier.height(6.dp))

        if (nextRow == null) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(actionStartActivity<MainActivity>()),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = context.getString(R.string.widget_all_clear_open),
                    maxLines = 1,
                    style = TextStyle(
                        color = TomoWidgetPalette.inkMuted,
                        fontSize = 12.sp
                    )
                )
            }
        } else {
            TomoWidgetHabitRow(row = nextRow, showProgressLabel = false)
        }
    }

    @Composable
    private fun TomoWidgetHabitRow(
        row: WidgetHabitRow,
        showProgressLabel: Boolean
    ) {
        val isCounter = row.habit.logType == HabitLogType.COUNTER
        val controlBg: GlanceColorProvider = if (row.isDone) {
            TomoWidgetPalette.accent
        } else {
            TomoWidgetPalette.recessed
        }
        val controlFg: GlanceColorProvider = if (row.isDone) {
            TomoWidgetPalette.onAccent
        } else {
            TomoWidgetPalette.inkPrimary
        }
        val controlLabel = when {
            isCounter && !row.isDone -> "+1"
            row.isDone -> "✓"
            else -> "○"
        }

        val action = if (isCounter) {
            actionRunCallback<IncrementHabitAction>(
                actionParametersOf(KEY_HABIT_ID to row.habit.id)
            )
        } else {
            actionRunCallback<ToggleHabitAction>(
                actionParametersOf(KEY_HABIT_ID to row.habit.id)
            )
        }

        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(bottom = 5.dp)
        ) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(TomoWidgetPalette.rowBg)
                    .cornerRadius(9.dp)
                    .padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = GlanceModifier
                        .size(48.dp)
                        .clickable(action),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(width = 34.dp, height = 30.dp)
                            .background(controlBg)
                            .cornerRadius(7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = controlLabel,
                            maxLines = 1,
                            style = TextStyle(
                                color = controlFg,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        )
                    }
                }
                Row(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .height(48.dp)
                        .clickable(action),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = row.habit.name,
                        modifier = GlanceModifier.defaultWeight(),
                        maxLines = 1,
                        style = TextStyle(
                            color = if (row.isDone) TomoWidgetPalette.inkMuted else TomoWidgetPalette.inkPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    if (showProgressLabel) {
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = row.progressLabel,
                            maxLines = 1,
                            style = TextStyle(
                                color = if (row.isDone) TomoWidgetPalette.accent else TomoWidgetPalette.inkMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        )
                    }
                }
            }
        }
    }
}

class ToggleHabitAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val habitId = parameters[KEY_HABIT_ID] ?: return
        val app = context.applicationContext as? TomoApplication ?: return
        withContext(Dispatchers.IO) {
            app.container.habitRepository.toggleCheck(habitId, LocalDate.now().toEpochDay())
        }
        refreshTomoWidgets(context)
    }
}

class IncrementHabitAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val habitId = parameters[KEY_HABIT_ID] ?: return
        val app = context.applicationContext as? TomoApplication ?: return
        withContext(Dispatchers.IO) {
            app.container.habitRepository.adjustCounter(
                habitId = habitId,
                delta = 1.0,
                epochDay = LocalDate.now().toEpochDay()
            )
        }
        refreshTomoWidgets(context)
    }
}

class TomoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TomoGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleNextMidnight(context)
    }
}

suspend fun refreshTomoWidgets(context: Context) {
    val appContext = context.applicationContext
    val manager = GlanceAppWidgetManager(appContext)

    runCatching {
        val todayWidget = TomoGlanceWidget()
        val ids = manager.getGlanceIds(TomoGlanceWidget::class.java)
        for (glanceId in ids) {
            updateAppWidgetState(appContext, glanceId) { prefs ->
                prefs[KEY_REVISION] = (prefs[KEY_REVISION] ?: 0) + 1
            }
        }
        todayWidget.updateAll(appContext)
    }

    runCatching {
        refreshQuickFocusWidgets(appContext, manager)
    }

    runCatching {
        refreshPinnedHabitWidgets(appContext, manager)
    }
}
