package com.tomo.habits.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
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
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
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
import com.tomo.habits.core.domain.EntryStatus
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.HabitEntry
import com.tomo.habits.core.domain.HabitLogType
import com.tomo.habits.core.domain.HabitStrengthCalculator
import com.tomo.habits.core.domain.ScheduleEvaluator
import com.tomo.habits.core.domain.StreakCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

internal val KEY_PINNED_HABIT_ID = longPreferencesKey("pinned_habit_id")
internal val KEY_PINNED_REVISION = intPreferencesKey("pinned_widget_revision")
private val ACTION_KEY_HABIT_ID = ActionParameters.Key<Long>("pinned_action_habit_id")

private const val GRID_BITMAP_WIDTH = 360
private const val GRID_BITMAP_HEIGHT = 120
private const val GRID_COLS = 12
private const val GRID_ROWS = 4
private const val GRID_TOTAL_DAYS = GRID_COLS * GRID_ROWS

class PinnedHabitGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(160.dp, 130.dp),
            DpSize(280.dp, 130.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? TomoApplication
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

        val initial = withContext(Dispatchers.IO) {
            loadInitialData(context, app, id)
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val pinnedHabitId = prefs[KEY_PINNED_HABIT_ID] ?: -1L
            val revision = prefs[KEY_PINNED_REVISION] ?: 0
            val size = LocalSize.current
            val isDark = context.isWidgetDarkTheme()
            val today = LocalDate.now()
            val todayEpoch = today.toEpochDay()

            val habits = if (app != null) {
                app.container.habitRepository.observeActiveHabits()
                    .collectAsState(initial = initial.habits).value
            } else {
                initial.habits
            }
            val entries = if (app != null) {
                app.container.habitRepository.observeAllEntries()
                    .collectAsState(initial = initial.entries).value
            } else {
                initial.entries
            }

            val pinnedHabit = remember(habits, pinnedHabitId) {
                if (pinnedHabitId > 0L) habits.firstOrNull { it.id == pinnedHabitId } else null
            }

            val entriesByDay = remember(entries, pinnedHabit?.id) {
                if (pinnedHabit == null) {
                    emptyMap()
                } else {
                    entries.filter { it.habitId == pinnedHabit.id }.associateBy { it.epochDay }
                }
            }

            var heatmapBitmap by remember { mutableStateOf(initial.bitmap) }
            LaunchedEffect(pinnedHabit, entriesByDay, todayEpoch, isDark, revision) {
                heatmapBitmap = if (pinnedHabit != null) {
                    withContext(Dispatchers.Default) {
                        render48CellHeatmapBitmap(
                            habit = pinnedHabit,
                            entriesByDay = entriesByDay,
                            today = today,
                            isDark = isDark
                        )
                    }
                } else {
                    null
                }
            }

            GlanceTheme {
                when {
                    pinnedHabitId <= 0L -> {
                        PinnedHabitPromptContent(
                            context = context,
                            appWidgetId = appWidgetId,
                            title = "Pinned Habit",
                            prompt = "Tap to pick a habit"
                        )
                    }

                    pinnedHabit == null -> {
                        PinnedHabitPromptContent(
                            context = context,
                            appWidgetId = appWidgetId,
                            title = "Habit archived",
                            prompt = "Habit archived — Tap to switch"
                        )
                    }

                    else -> {
                        val strength = remember(pinnedHabit, entriesByDay, todayEpoch) {
                            HabitStrengthCalculator.computeStrengthPercent(pinnedHabit, entriesByDay, today)
                        }
                        val rhythm = remember(pinnedHabit, entriesByDay, todayEpoch) {
                            StreakCalculator.computeCurrentRhythm(pinnedHabit, entriesByDay, today)
                        }
                        val todayEntry = entriesByDay[todayEpoch]
                        val isDoneToday = remember(pinnedHabit, todayEntry, todayEpoch) {
                            ScheduleEvaluator.isDaySatisfied(pinnedHabit, todayEntry, today)
                        }

                        PinnedHabitHappyContent(
                            context = context,
                            widgetSize = size,
                            habit = pinnedHabit,
                            strengthPercent = strength,
                            rhythmDays = rhythm,
                            isDoneToday = isDoneToday,
                            heatmapBitmap = heatmapBitmap
                        )
                    }
                }
            }
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        super.onDelete(context, glanceId)
        runCatching {
            updateAppWidgetState(context, glanceId) { prefs ->
                prefs.remove(KEY_PINNED_HABIT_ID)
                prefs.remove(KEY_PINNED_REVISION)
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
            setTextViewText(android.R.id.text1, "Tomo Habit · Tap to configure")
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    private data class InitialPinnedData(
        val habits: List<Habit>,
        val entries: List<HabitEntry>,
        val bitmap: Bitmap?
    )

    private suspend fun loadInitialData(
        context: Context,
        app: TomoApplication?,
        glanceId: GlanceId
    ): InitialPinnedData {
        if (app == null) return InitialPinnedData(emptyList(), emptyList(), null)
        val prefs = runCatching {
            getAppWidgetState<Preferences>(context, PreferencesGlanceStateDefinition, glanceId)
        }.getOrNull()
        val pinnedId = prefs?.get(KEY_PINNED_HABIT_ID) ?: -1L
        val habits = app.container.habitRepository.getActiveHabitsOnce()
        val entries = app.container.habitRepository.getAllEntriesOnce()
        val pinnedHabit = if (pinnedId > 0L) habits.firstOrNull { it.id == pinnedId } else null
        val bitmap = if (pinnedHabit != null) {
            val entriesByDay = entries.filter { it.habitId == pinnedHabit.id }.associateBy { it.epochDay }
            val isDark = context.isWidgetDarkTheme()
            withContext(Dispatchers.Default) {
                render48CellHeatmapBitmap(
                    habit = pinnedHabit,
                    entriesByDay = entriesByDay,
                    today = LocalDate.now(),
                    isDark = isDark
                )
            }
        } else {
            null
        }
        return InitialPinnedData(habits = habits, entries = entries, bitmap = bitmap)
    }

    @Composable
    private fun PinnedHabitPromptContent(
        context: Context,
        appWidgetId: Int,
        title: String,
        prompt: String
    ) {
        val configIntent = Intent(context, PinnedHabitConfigActivity::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val configAction = actionStartActivity(configIntent)

        TomoWidgetShell(horizontalPadding = 15.dp, verticalPadding = 14.dp) {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(configAction),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.Start
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = GlanceModifier
                            .size(22.dp)
                            .background(TomoWidgetPalette.iconBadgeBg)
                            .cornerRadius(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_launcher_foreground),
                            contentDescription = "Tomo",
                            modifier = GlanceModifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Text(
                        text = title,
                        maxLines = 1,
                        style = TextStyle(
                            color = TomoWidgetPalette.inkPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Spacer(modifier = GlanceModifier.height(10.dp))

                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(TomoWidgetPalette.recessed)
                        .cornerRadius(10.dp)
                        .padding(horizontal = 12.dp)
                        .clickable(configAction),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = prompt,
                        maxLines = 2,
                        style = TextStyle(
                            color = TomoWidgetPalette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
        }
    }

    @Composable
    private fun PinnedHabitHappyContent(
        context: Context,
        widgetSize: DpSize,
        habit: Habit,
        strengthPercent: Int,
        rhythmDays: Int,
        isDoneToday: Boolean,
        heatmapBitmap: Bitmap?
    ) {
        val isCompact = widgetSize.width < 220.dp
        val isCounter = habit.logType == HabitLogType.COUNTER
        val openAction = actionStartActivity(mainActivityIntent(context, openQuickFocus = false))

        val tapAction = if (isCounter) {
            actionRunCallback<PinnedIncrementHabitAction>(
                actionParametersOf(ACTION_KEY_HABIT_ID to habit.id)
            )
        } else {
            actionRunCallback<PinnedToggleHabitAction>(
                actionParametersOf(ACTION_KEY_HABIT_ID to habit.id)
            )
        }

        val buttonBg = if (isDoneToday) TomoWidgetPalette.accent else TomoWidgetPalette.recessed
        val buttonFg = if (isDoneToday) TomoWidgetPalette.onAccent else TomoWidgetPalette.inkPrimary
        val buttonLabel = when {
            isCounter && !isDoneToday -> "+1"
            else -> "✓"
        }

        val statsText = if (isCompact) {
            "${strengthPercent}% · ${rhythmDays}d"
        } else {
            "${strengthPercent}% strength · ${rhythmDays}d rhythm"
        }

        TomoWidgetShell(
            horizontalPadding = if (isCompact) 12.dp else 15.dp,
            verticalPadding = 12.dp
        ) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .height(48.dp)
                        .clickable(openAction),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = habit.name,
                        maxLines = 1,
                        style = TextStyle(
                            color = TomoWidgetPalette.inkPrimary,
                            fontSize = if (isCompact) 13.sp else 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = statsText,
                        maxLines = 1,
                        style = TextStyle(
                            color = TomoWidgetPalette.inkMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Monospace
                        )
                    )
                }

                Spacer(modifier = GlanceModifier.width(8.dp))

                // >= 48dp interactive check / +1 button
                Box(
                    modifier = GlanceModifier
                        .size(48.dp)
                        .background(buttonBg)
                        .cornerRadius(12.dp)
                        .clickable(tapAction),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = buttonLabel,
                        maxLines = 1,
                        style = TextStyle(
                            color = buttonFg,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            if (heatmapBitmap != null) {
                Image(
                    provider = ImageProvider(heatmapBitmap),
                    contentDescription = "48-day habit grid",
                    contentScale = ContentScale.Fit,
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(openAction)
                )
            } else {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(TomoWidgetPalette.recessed)
                        .cornerRadius(8.dp)
                        .clickable(openAction)
                ) {}
            }
        }
    }
}

/**
 * Renders a 48-cell (12x4) monochrome mini heatmap + Vermilion today anchor onto a compact
 * 360x120 ARGB_8888 Bitmap off the main thread.
 */
private fun render48CellHeatmapBitmap(
    habit: Habit,
    entriesByDay: Map<Long, HabitEntry>,
    today: LocalDate,
    isDark: Boolean
): Bitmap {
    val bitmap = Bitmap.createBitmap(GRID_BITMAP_WIDTH, GRID_BITMAP_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val step0Color = if (isDark) 0xFF22262C.toInt() else 0xFFEAECEF.toInt()
    val step1Color = if (isDark) 0xFF3B424D.toInt() else 0xFFC5CBD4.toInt()
    val step2Color = if (isDark) 0xFF8C95A2.toInt() else 0xFF6E7582.toInt()
    val step3Color = if (isDark) 0xFFF1F3F5.toInt() else 0xFF141619.toInt()
    val accentColor = if (isDark) 0xFFF26444.toInt() else 0xFFC93B1D.toInt()

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = accentColor
    }

    val gap = 4f
    val cellW = (GRID_BITMAP_WIDTH - gap * (GRID_COLS - 1)) / GRID_COLS
    val cellH = (GRID_BITMAP_HEIGHT - gap * (GRID_ROWS - 1)) / GRID_ROWS
    val radius = 5f
    val rect = RectF()

    val startDate = today.minusDays((GRID_TOTAL_DAYS - 1).toLong())
    val target = habit.targetValue.coerceAtLeast(1.0)

    for (col in 0 until GRID_COLS) {
        for (row in 0 until GRID_ROWS) {
            val idx = col * GRID_ROWS + row
            val date = startDate.plusDays(idx.toLong())
            val epochDay = date.toEpochDay()
            val entry = entriesByDay[epochDay]
            val isToday = idx == GRID_TOTAL_DAYS - 1
            val isSatisfied = ScheduleEvaluator.isDaySatisfied(habit, entry, date)

            val left = col * (cellW + gap)
            val top = row * (cellH + gap)
            rect.set(left, top, left + cellW, top + cellH)

            if (isToday) {
                if (isSatisfied) {
                    fillPaint.color = accentColor
                    canvas.drawRoundRect(rect, radius, radius, fillPaint)
                } else {
                    val hasPartial = entry?.status == EntryStatus.PARTIAL ||
                        (entry != null && entry.value > 0.0)
                    fillPaint.color = if (hasPartial) step2Color else step0Color
                    canvas.drawRoundRect(rect, radius, radius, fillPaint)
                    rect.inset(1.5f, 1.5f)
                    canvas.drawRoundRect(rect, radius, radius, strokePaint)
                }
            } else {
                val cellColor = when {
                    epochDay < habit.createdDateEpochDay && entry == null -> step0Color
                    isSatisfied -> step3Color
                    entry?.status == EntryStatus.PARTIAL -> {
                        val ratio = (entry.value / target).coerceIn(0.0, 1.0)
                        if (ratio >= 0.5) step2Color else step1Color
                    }
                    entry?.status == EntryStatus.SKIPPED -> step1Color
                    else -> step0Color
                }
                fillPaint.color = cellColor
                canvas.drawRoundRect(rect, radius, radius, fillPaint)
            }
        }
    }

    return bitmap
}

class PinnedToggleHabitAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val habitId = parameters[ACTION_KEY_HABIT_ID] ?: return
        val app = context.applicationContext as? TomoApplication ?: return
        withContext(Dispatchers.IO) {
            app.container.habitRepository.toggleCheck(habitId, LocalDate.now().toEpochDay())
        }
        refreshTomoWidgets(context)
    }
}

class PinnedIncrementHabitAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val habitId = parameters[ACTION_KEY_HABIT_ID] ?: return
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

class PinnedHabitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PinnedHabitGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleNextMidnight(context)
    }
}

internal suspend fun refreshPinnedHabitWidgets(
    appContext: Context,
    manager: GlanceAppWidgetManager
) {
    val widget = PinnedHabitGlanceWidget()
    val ids = manager.getGlanceIds(PinnedHabitGlanceWidget::class.java)
    for (glanceId in ids) {
        updateAppWidgetState(appContext, glanceId) { prefs ->
            prefs[KEY_PINNED_REVISION] = (prefs[KEY_PINNED_REVISION] ?: 0) + 1
        }
    }
    widget.updateAll(appContext)
}
