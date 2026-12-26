package com.tomo.habits.core.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.tomo.habits.R
import com.tomo.habits.core.domain.ThemeMode

@Immutable
data class TomoColors(
    val canvas: Color,
    val recessed: Color,
    val surface: Color,
    val hairline: Color,
    val inkPrimary: Color,
    val inkMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val isDark: Boolean
)

val TomoLightColors = TomoColors(
    canvas = Color(0xFFF4F5F6),
    recessed = Color(0xFFEAECEF),
    surface = Color(0xFFFAFAFB),
    hairline = Color(0xFFD5D9E0),
    inkPrimary = Color(0xFF141619),
    inkMuted = Color(0xFF5A606A),
    accent = Color(0xFFC93B1D), // Swiss Vermilion (>= 5.4:1 on #FAFAFB)
    onAccent = Color(0xFFFAFAFB),
    isDark = false
)

val TomoDarkColors = TomoColors(
    canvas = Color(0xFF121417),   // Calibrated Obsidian Slate (never pure black)
    recessed = Color(0xFF1B1E23),
    surface = Color(0xFF22262C),
    hairline = Color(0xFF363D48), // Raised crisp 1dp hairline for dark legibility
    inkPrimary = Color(0xFFF1F3F5),
    inkMuted = Color(0xFF9AA2AE), // >= 6.1:1 on #121417, >= 5.2:1 on #22262C
    accent = Color(0xFFF26444),   // Signal Vermilion (>= 6.3:1 on #121417)
    onAccent = Color(0xFF121417),
    isDark = true
)

val LocalTomoColors = staticCompositionLocalOf { TomoLightColors }

val TomoSansFamily = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_semibold, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
    Font(R.font.geist_bold, FontWeight.Bold)
)

val TomoMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono_medium, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_medium, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_medium, FontWeight.Bold)
)

val TomoTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = TomoSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = TomoSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = TomoSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = TomoSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = TomoSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = TomoSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    // Primary/secondary CTA button label uses Geist Sans (never monospace!)
    labelLarge = TextStyle(
        fontFamily = TomoSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    // Tabular counters, timestamps, and compact tags use JetBrains Mono + tnum
    labelMedium = TextStyle(
        fontFamily = TomoMonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = TomoMonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum"
    )
)

val TomoShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun TomoTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colors = if (isDark) TomoDarkColors else TomoLightColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context.findActivity()
            if (activity != null) {
                val window = activity.window
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    val m3Scheme = if (isDark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.canvas,
            onBackground = colors.inkPrimary,
            surface = colors.surface,
            onSurface = colors.inkPrimary,
            surfaceVariant = colors.recessed,
            onSurfaceVariant = colors.inkMuted,
            outline = colors.hairline,
            outlineVariant = colors.hairline
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.canvas,
            onBackground = colors.inkPrimary,
            surface = colors.surface,
            onSurface = colors.inkPrimary,
            surfaceVariant = colors.recessed,
            onSurfaceVariant = colors.inkMuted,
            outline = colors.hairline,
            outlineVariant = colors.hairline
        )
    }

    CompositionLocalProvider(LocalTomoColors provides colors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = TomoTypography,
            shapes = TomoShapes,
            content = content
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object TomoThemeTokens {
    val colors: TomoColors
        @Composable get() = LocalTomoColors.current
}
