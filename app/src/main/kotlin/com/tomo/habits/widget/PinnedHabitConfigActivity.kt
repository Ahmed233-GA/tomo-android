package com.tomo.habits.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.tomo.habits.TomoApplication
import com.tomo.habits.core.domain.AppSettings
import com.tomo.habits.core.domain.Habit
import com.tomo.habits.core.domain.ScheduleEvaluator
import com.tomo.habits.core.ui.components.HabitIconView
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoOutlinePillButton
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoTheme
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 1-step 3B Compose configuration Activity for PinnedHabitGlanceWidget.
 * Pre-selects the existing pinned habit (if reconfiguring) or smart-defaults to the first active habit.
 */
class PinnedHabitConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val container = (application as TomoApplication).container

        setContent {
            val settings by container.settingsRepository.settingsFlow
                .collectAsState(initial = AppSettings())
            val habits by container.habitRepository.observeActiveHabits()
                .collectAsState(initial = emptyList())

            var existingPinnedId by remember { mutableStateOf<Long?>(null) }
            var loadedExisting by remember { mutableStateOf(false) }
            var selectedHabitId by remember { mutableStateOf<Long?>(null) }
            var inlineHint by remember { mutableStateOf<String?>(null) }
            val scope = rememberCoroutineScope()

            LaunchedEffect(appWidgetId) {
                val existing = withContext(Dispatchers.IO) {
                    runCatching {
                        val glanceId = GlanceAppWidgetManager(this@PinnedHabitConfigActivity)
                            .getGlanceIdBy(appWidgetId)
                        val prefs = getAppWidgetState<Preferences>(
                            context = this@PinnedHabitConfigActivity,
                            definition = PreferencesGlanceStateDefinition,
                            glanceId = glanceId
                        )
                        prefs[KEY_PINNED_HABIT_ID]?.takeIf { it > 0L }
                    }.getOrNull()
                }
                existingPinnedId = existing
                loadedExisting = true
            }

            LaunchedEffect(habits, loadedExisting) {
                if (!loadedExisting) return@LaunchedEffect
                val currentSelectionValid = selectedHabitId != null &&
                    habits.any { it.id == selectedHabitId }
                if (!currentSelectionValid) {
                    val existingValid = existingPinnedId != null &&
                        habits.any { it.id == existingPinnedId }
                    selectedHabitId = if (existingValid) {
                        existingPinnedId
                    } else {
                        habits.firstOrNull()?.id
                    }
                }
            }

            TomoTheme(themeMode = settings.themeMode) {
                PinnedHabitPickerScreen(
                    habits = habits,
                    selectedHabitId = selectedHabitId,
                    inlineHint = inlineHint,
                    onSelectHabit = { id ->
                        selectedHabitId = id
                        inlineHint = null
                    },
                    onCancel = {
                        setResult(RESULT_CANCELED)
                        finish()
                    },
                    onOpenTomo = {
                        startActivity(mainActivityIntent(this@PinnedHabitConfigActivity))
                    },
                    onConfirmAdd = {
                        val targetHabitId = selectedHabitId ?: habits.firstOrNull()?.id
                        if (habits.isNotEmpty() && targetHabitId == null) {
                            inlineHint = "Pick a habit above to pin it to your home screen."
                            return@PinnedHabitPickerScreen
                        }
                        scope.launch {
                            saveSelectionAndFinish(targetHabitId ?: -1L)
                        }
                    }
                )
            }
        }
    }

    private suspend fun saveSelectionAndFinish(habitId: Long) {
        runCatching {
            val manager = GlanceAppWidgetManager(this)
            val glanceId = manager.getGlanceIdBy(appWidgetId)
            updateAppWidgetState(this, glanceId) { prefs ->
                prefs[KEY_PINNED_HABIT_ID] = habitId
                prefs[KEY_PINNED_REVISION] = (prefs[KEY_PINNED_REVISION] ?: 0) + 1
            }
            PinnedHabitGlanceWidget().update(this, glanceId)
        }
        val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_OK, resultValue)
        finish()
    }
}

@Composable
private fun PinnedHabitPickerScreen(
    habits: List<Habit>,
    selectedHabitId: Long?,
    inlineHint: String?,
    onSelectHabit: (Long) -> Unit,
    onCancel: () -> Unit,
    onOpenTomo: () -> Unit,
    onConfirmAdd: () -> Unit
) {
    val c = TomoThemeTokens.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Pin Habit Widget",
                    color = c.inkPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Choose a habit for your 48-day home screen grid",
                    color = c.inkMuted,
                    fontSize = 13.sp
                )
            }
            TextButton(onClick = onCancel) {
                Text(
                    text = "Cancel",
                    color = c.inkMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        HorizontalDivider(thickness = 1.dp, color = c.hairline)

        if (habits.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                TomoCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No active habits yet",
                        color = c.inkPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Add the widget now and pick a habit later, or create your first habit in Tomo.",
                        color = c.inkMuted,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(14.dp))
                    TomoOutlinePillButton(
                        text = "Open Tomo",
                        onClick = onOpenTomo
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = habits, key = { it.id }) { habit ->
                    val isSelected = habit.id == selectedHabitId
                    Surface(
                        onClick = { onSelectHabit(habit.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = c.surface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) c.accent else c.hairline
                        ),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(c.recessed, RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                HabitIconView(
                                    iconKey = habit.iconKey,
                                    contentDescription = null,
                                    tint = c.inkPrimary,
                                    size = 18.dp
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = habit.name,
                                    color = c.inkPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = ScheduleEvaluator.scheduleSummary(habit),
                                    color = c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Surface(
                                modifier = Modifier.size(24.dp),
                                shape = CircleShape,
                                color = if (isSelected) c.accent else c.recessed,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) c.accent else c.hairline
                                )
                            ) {
                                if (isSelected) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = c.onAccent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = c.hairline)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.surface)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (inlineHint != null) {
                Text(
                    text = inlineHint,
                    color = c.accent,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            TomoPrimaryPillButton(
                text = "Add Widget",
                onClick = onConfirmAdd,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            )
        }
    }
}
