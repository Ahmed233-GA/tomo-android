package com.tomo.habits.core.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tomo.habits.R
import com.tomo.habits.core.domain.ClockFormat
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoSansFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

fun formatTime12h(hour24: Int, minute: Int): String {
    val h = hour24.coerceIn(0, 23)
    val m = minute.coerceIn(0, 59)
    val isPm = h >= 12
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return String.format(Locale.US, "%02d:%02d %s", h12, m, if (isPm) "PM" else "AM")
}

fun formatTime24h(hour24: Int, minute: Int): String {
    return String.format(Locale.US, "%02d:%02d", hour24.coerceIn(0, 23), minute.coerceIn(0, 59))
}

fun formatTime(hour24: Int, minute: Int, clockFormat: ClockFormat): String {
    return when (clockFormat) {
        ClockFormat.H12 -> formatTime12h(hour24, minute)
        ClockFormat.H24 -> formatTime24h(hour24, minute)
    }
}

fun formatMillisTime(epochMillis: Long, clockFormat: ClockFormat): String {
    val zdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault())
    return formatTime(zdt.hour, zdt.minute, clockFormat)
}

private enum class TimeInputField { HOUR, MINUTE }

/**
 * Google Clock-inspired digital time picker in Tomo 3B monochrome styling:
 * - 12-hour AM/PM default with instant 24h toggle pill
 * - 1dp hairline borders, zero drop shadows, JetBrains Mono tabular digits
 * - Numeric keypad and HH:MM stay LTR for natural digit entry even in RTL Arabic UI
 */
@Composable
fun DigitalTimePickerDialog(
    initialHour24: Int,
    initialMinute: Int,
    title: String? = null,
    initialClockFormat: ClockFormat = ClockFormat.H12,
    onDismiss: () -> Unit,
    onConfirm: (hour24: Int, minute: Int) -> Unit
) {
    val c = TomoThemeTokens.colors
    val resolvedTitle = title ?: stringResource(R.string.common_time_picker_title)
    var is24Hour by remember { mutableStateOf(initialClockFormat == ClockFormat.H24) }
    var isPm by remember { mutableStateOf(initialHour24 >= 12) }
    var hourDisplay by remember {
        mutableIntStateOf(
            if (initialClockFormat == ClockFormat.H24) {
                initialHour24.coerceIn(0, 23)
            } else {
                when {
                    initialHour24 == 0 -> 12
                    initialHour24 > 12 -> initialHour24 - 12
                    else -> initialHour24
                }
            }
        )
    }
    var minute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }
    var activeField by remember { mutableStateOf(TimeInputField.HOUR) }
    var entryBuffer by remember { mutableStateOf("") }

    fun toggle24HourMode() {
        entryBuffer = ""
        if (!is24Hour) {
            val h24 = when {
                !isPm && hourDisplay == 12 -> 0
                isPm && hourDisplay < 12 -> hourDisplay + 12
                else -> hourDisplay
            }
            hourDisplay = h24
            is24Hour = true
        } else {
            isPm = hourDisplay >= 12
            hourDisplay = when {
                hourDisplay == 0 -> 12
                hourDisplay > 12 -> hourDisplay - 12
                else -> hourDisplay
            }
            is24Hour = false
        }
    }

    fun onDigitPressed(digit: Int) {
        if (activeField == TimeInputField.HOUR) {
            val next = (entryBuffer + digit).takeLast(2)
            val value = next.toIntOrNull() ?: return
            if (is24Hour) {
                if (next.length == 1) {
                    hourDisplay = value
                    if (value >= 3) {
                        entryBuffer = ""
                        activeField = TimeInputField.MINUTE
                    } else {
                        entryBuffer = next
                    }
                } else {
                    if (value <= 23) {
                        hourDisplay = value
                        entryBuffer = ""
                        activeField = TimeInputField.MINUTE
                    } else {
                        hourDisplay = digit
                        entryBuffer = if (digit <= 2) "$digit" else ""
                        if (digit >= 3) activeField = TimeInputField.MINUTE
                    }
                }
            } else {
                if (next.length == 1) {
                    if (value == 0) {
                        entryBuffer = "0"
                    } else {
                        hourDisplay = value
                        if (value >= 2) {
                            entryBuffer = ""
                            activeField = TimeInputField.MINUTE
                        } else {
                            entryBuffer = next
                        }
                    }
                } else {
                    if (value in 1..12) {
                        hourDisplay = value
                        entryBuffer = ""
                        activeField = TimeInputField.MINUTE
                    } else if (digit in 1..9) {
                        hourDisplay = digit
                        entryBuffer = if (digit == 1) "1" else ""
                        if (digit >= 2) activeField = TimeInputField.MINUTE
                    }
                }
            }
        } else {
            val next = (entryBuffer + digit).takeLast(2)
            val value = next.toIntOrNull() ?: return
            if (next.length == 1) {
                if (value <= 5) {
                    minute = value * 10
                    entryBuffer = next
                } else {
                    minute = value
                    entryBuffer = ""
                }
            } else {
                if (value <= 59) {
                    minute = value
                    entryBuffer = ""
                } else {
                    minute = digit
                    entryBuffer = if (digit <= 5) "$digit" else ""
                }
            }
        }
    }

    fun onBackspace() {
        entryBuffer = ""
        if (activeField == TimeInputField.MINUTE) {
            if (minute != 0) {
                minute = 0
            } else {
                activeField = TimeInputField.HOUR
            }
        } else {
            hourDisplay = if (is24Hour) 0 else 12
        }
    }

    fun resolvedHour24(): Int {
        return if (is24Hour) {
            hourDisplay.coerceIn(0, 23)
        } else {
            val h12 = hourDisplay.coerceIn(1, 12)
            when {
                !isPm && h12 == 12 -> 0
                isPm && h12 < 12 -> h12 + 12
                else -> h12
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.hairline),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = resolvedTitle,
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        onClick = { toggle24HourMode() },
                        shape = RoundedCornerShape(8.dp),
                        color = if (is24Hour) c.accent.copy(alpha = 0.12f) else c.recessed,
                        border = BorderStroke(1.dp, if (is24Hour) c.accent else c.hairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = stringResource(if (is24Hour) R.string.common_24h else R.string.common_12h),
                                fontFamily = TomoMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (is24Hour) c.accent else c.inkMuted
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Keep numeric clock readout & keypad strictly LTR for natural time entry
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        DigitalTimeTile(
                            text = String.format(Locale.US, "%02d", hourDisplay),
                            isActive = activeField == TimeInputField.HOUR,
                            onClick = {
                                activeField = TimeInputField.HOUR
                                entryBuffer = ""
                            }
                        )

                        Text(
                            text = ":",
                            fontFamily = TomoMonoFamily,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.inkPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        DigitalTimeTile(
                            text = String.format(Locale.US, "%02d", minute),
                            isActive = activeField == TimeInputField.MINUTE,
                            onClick = {
                                activeField = TimeInputField.MINUTE
                                entryBuffer = ""
                            }
                        )

                        if (!is24Hour) {
                            Spacer(Modifier.width(10.dp))
                            Column(
                                modifier = Modifier
                                    .height(74.dp)
                                    .width(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, c.hairline, RoundedCornerShape(10.dp)),
                                verticalArrangement = Arrangement.SpaceEvenly
                            ) {
                                AmPmCell(
                                    label = stringResource(R.string.common_am),
                                    selected = !isPm,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    onClick = { isPm = false }
                                )
                                HorizontalDivider(thickness = 1.dp, color = c.hairline)
                                AmPmCell(
                                    label = stringResource(R.string.common_pm),
                                    selected = isPm,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    onClick = { isPm = true }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    val rows = remember {
                        listOf(
                            listOf(1, 2, 3),
                            listOf(4, 5, 6),
                            listOf(7, 8, 9)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { row ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                row.forEach { d ->
                                    KeypadCircleButton(
                                        label = d.toString(),
                                        onClick = { onDigitPressed(d) }
                                    )
                                }
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            KeypadCircleButton(
                                label = "00",
                                onClick = {
                                    if (activeField == TimeInputField.MINUTE) {
                                        minute = 0
                                        entryBuffer = ""
                                    } else {
                                        onDigitPressed(0)
                                    }
                                }
                            )
                            KeypadCircleButton(
                                label = "0",
                                onClick = { onDigitPressed(0) }
                            )
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(c.recessed)
                                    .border(1.dp, c.hairline, CircleShape)
                                    .clickable { onBackspace() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = TomoUiIcons.Backspace),
                                    contentDescription = stringResource(R.string.common_time_picker_backspace),
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.common_cancel),
                            color = c.inkMuted,
                            fontFamily = TomoSansFamily,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(resolvedHour24(), minute) },
                        shape = CircleShape,
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.onAccent
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.common_time_picker_set),
                            fontFamily = TomoSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DigitalTimeTile(
    text: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val bg = if (isActive) c.accent.copy(alpha = 0.12f) else c.recessed
    val borderColor = if (isActive) c.accent else c.hairline
    Box(
        modifier = Modifier
            .size(width = 82.dp, height = 74.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = TomoMonoFamily,
                fontSize = 36.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = if (isActive) c.accent else c.inkPrimary
        )
    }
}

@Composable
private fun AmPmCell(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Box(
        modifier = modifier
            .background(if (selected) c.accent else Color.Transparent)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = TomoMonoFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) c.onAccent else c.inkMuted
        )
    }
}

@Composable
private fun KeypadCircleButton(
    label: String,
    onClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Box(
        modifier = Modifier
            .size(58.dp)
            .clip(CircleShape)
            .background(c.recessed)
            .border(1.dp, c.hairline, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = TomoMonoFamily,
                fontSize = if (label.length > 1) 16.sp else 22.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = c.inkPrimary
        )
    }
}
