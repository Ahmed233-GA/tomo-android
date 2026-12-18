package com.tomo.habits.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import com.tomo.habits.MainActivity

internal const val EXTRA_OPEN_QUICK_FOCUS = "extra_open_quick_focus"

internal object TomoWidgetPalette {
    val surface = ColorProvider(day = Color(0xFFFAFAFB), night = Color(0xFF1B1E23))
    val recessed = ColorProvider(day = Color(0xFFEAECEF), night = Color(0xFF22262C))
    val rowBg = ColorProvider(day = Color(0xFFF4F5F6), night = Color(0xFF22262C))
    val iconBadgeBg = ColorProvider(day = Color(0xFFF4F5F6), night = Color(0xFFFAFAFB))
    val inkPrimary = ColorProvider(day = Color(0xFF141619), night = Color(0xFFF1F3F5))
    val inkMuted = ColorProvider(day = Color(0xFF5A606A), night = Color(0xFF9AA2AE))
    val accent = ColorProvider(day = Color(0xFFC93B1D), night = Color(0xFFF26444))
    val onAccent = ColorProvider(day = Color(0xFFFAFAFB), night = Color(0xFF121417))
    val hairline = ColorProvider(day = Color(0xFFD5D9E0), night = Color(0xFF2E343D))
}

internal fun Context.isWidgetDarkTheme(): Boolean =
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

internal fun mainActivityIntent(
    context: Context,
    openQuickFocus: Boolean = false
): Intent = Intent(context, MainActivity::class.java).apply {
    if (openQuickFocus) {
        putExtra(EXTRA_OPEN_QUICK_FOCUS, true)
    }
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
        Intent.FLAG_ACTIVITY_CLEAR_TOP or
        Intent.FLAG_ACTIVITY_SINGLE_TOP
}

/**
 * Opaque 3B Light/Dark widget container with crisp 1dp hairline border and zero drop shadows.
 */
@Composable
internal fun TomoWidgetShell(
    horizontalPadding: Dp = 15.dp,
    verticalPadding: Dp = 15.dp,
    modifier: GlanceModifier = GlanceModifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(TomoWidgetPalette.hairline)
            .cornerRadius(16.dp)
            .padding(1.dp)
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(TomoWidgetPalette.surface)
                .cornerRadius(15.dp)
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            content = content
        )
    }
}
