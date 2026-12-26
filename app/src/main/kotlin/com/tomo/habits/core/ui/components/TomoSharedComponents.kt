package com.tomo.habits.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoSansFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens

/**
 * Tactile 3B card: crisp 1dp hairline border, zero drop shadow.
 */
@Composable
fun TomoCard(
    modifier: Modifier = Modifier,
    recessed: Boolean = false,
    cornerRadius: Dp = 10.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = TomoThemeTokens.colors
    val container = if (recessed) c.recessed else c.surface
    val shape = RoundedCornerShape(cornerRadius)
    val border = BorderStroke(1.dp, c.hairline)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = container,
            border = border,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = container,
            border = border,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

/**
 * Locked Tomo App Icon #4 (Day Clock Arc + Checkmark) rendered cleanly in Compose Canvas
 * for Welcome Sign-In, Settings header, and onboarding badges.
 */
@Composable
fun TomoIcon4Emblem(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    ringColor: Color = TomoThemeTokens.colors.inkPrimary,
    accentColor: Color = TomoThemeTokens.colors.accent
) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = this.size.minDimension * 0.088f
        val pad = stroke * 1.1f
        val diameter = this.size.minDimension - pad * 2f
        val topLeft = Offset(pad, pad)
        val arcSize = Size(diameter, diameter)
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val radius = diameter / 2f
        val tickLen = radius * 0.22f

        // 3/4 monochrome clock ring extending flush over 12 & 3 o'clock tick half-widths (zero corner notch)
        drawArc(
            color = ringColor,
            startAngle = -4.6f,
            sweepAngle = 279.2f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )

        // Open upper-right quadrant replaced by Swiss/Signal Vermilion time-gap arc with symmetrical gaps
        drawArc(
            color = accentColor,
            startAngle = -72f,
            sweepAngle = 54f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )

        // 4 inward cardinal ticks (12, 3, 6, 9 o'clock)
        val tickStroke = stroke * 0.88f
        drawLine(ringColor, Offset(center.x, pad), Offset(center.x, pad + tickLen), strokeWidth = tickStroke)
        drawLine(ringColor, Offset(pad + diameter, center.y), Offset(pad + diameter - tickLen, center.y), strokeWidth = tickStroke)
        drawLine(ringColor, Offset(center.x, pad + diameter), Offset(center.x, pad + diameter - tickLen), strokeWidth = tickStroke)
        drawLine(ringColor, Offset(pad, center.y), Offset(pad + tickLen, center.y), strokeWidth = tickStroke)

        // Centered bold Vermilion checkmark
        val checkPath = Path().apply {
            moveTo(center.x - radius * 0.34f, center.y + radius * 0.02f)
            lineTo(center.x - radius * 0.08f, center.y + radius * 0.28f)
            lineTo(center.x + radius * 0.38f, center.y - radius * 0.26f)
        }
        drawPath(
            path = checkPath,
            color = accentColor,
            style = Stroke(width = stroke * 1.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun TomoPrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val c = TomoThemeTokens.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        shape = CircleShape,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = c.accent,
            contentColor = c.onAccent
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(
            text = text,
            fontFamily = TomoSansFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp
        )
    }
}

@Composable
fun TomoOutlinePillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val c = TomoThemeTokens.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        shape = CircleShape,
        border = BorderStroke(1.dp, c.hairline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = c.surface,
            contentColor = c.inkPrimary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            text = text,
            fontFamily = TomoSansFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp
        )
    }
}

@Composable
fun TomoSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    val c = TomoThemeTokens.colors
    Text(
        text = title.uppercase(),
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() }
            .padding(vertical = 4.dp),
        color = c.inkMuted,
        fontFamily = TomoMonoFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp
    )
}
