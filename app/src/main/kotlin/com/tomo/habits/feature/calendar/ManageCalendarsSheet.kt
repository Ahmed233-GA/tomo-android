package com.tomo.habits.feature.calendar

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.R
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.components.TomoSectionHeader
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoSansFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageCalendarsSheet(
    calendars: List<DeviceCalendar>,
    visibleCalendarIds: Set<Long>,
    onToggleCalendarVisibility: (Long) -> Unit,
    onRefreshCalendar: () -> Unit,
    onDismiss: () -> Unit,
    hasCalendarPermission: Boolean = true,
    onRequestCalendarPermission: () -> Unit = {}
) {
    val c = TomoThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(c.hairline)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cal_manage_title),
                        fontFamily = TomoSansFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.inkPrimary,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = stringResource(R.string.cal_manage_subtitle),
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp,
                        color = c.inkMuted
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    onClick = onRefreshCalendar,
                    shape = CircleShape,
                    color = c.recessed,
                    border = BorderStroke(1.dp, c.hairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            tint = c.inkPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.cal_manage_refresh),
                            fontFamily = TomoSansFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = c.inkPrimary
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            if (!hasCalendarPermission) {
                TomoCard(recessed = true, contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.cal_connect_title),
                            fontFamily = TomoSansFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.inkPrimary
                        )
                        Text(
                            text = stringResource(R.string.cal_connect_body),
                            fontFamily = TomoSansFamily,
                            fontSize = 13.sp,
                            color = c.inkMuted
                        )
                        TomoPrimaryPillButton(
                            text = stringResource(R.string.cal_connect_cta),
                            onClick = {
                                onRequestCalendarPermission()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        )
                    }
                }
            } else if (calendars.isEmpty()) {
                TomoCard(recessed = true, contentPadding = PaddingValues(16.dp)) {
                    Text(
                        text = stringResource(R.string.cal_manage_empty),
                        fontFamily = TomoSansFamily,
                        fontSize = 13.sp,
                        color = c.inkMuted
                    )
                }
            } else {
                TomoSectionHeader(
                    title = if (visibleCalendarIds.isEmpty()) {
                        "${stringResource(R.string.settings_cal_primary_title)} · ${stringResource(R.string.settings_cal_visible_all)}"
                    } else {
                        stringResource(R.string.settings_cal_primary_title)
                    },
                    modifier = Modifier.semantics { heading() }
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    calendars.forEach { cal ->
                        val isVisible = visibleCalendarIds.isEmpty() || cal.id in visibleCalendarIds
                        CalendarVisibilityRow(
                            calendar = cal,
                            isVisible = isVisible,
                            onToggle = { onToggleCalendarVisibility(cal.id) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CalendarVisibilityRow(
    calendar: DeviceCalendar,
    isVisible: Boolean,
    onToggle: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val rowBg = if (isVisible) c.surface else c.recessed
    val stateLabel = if (isVisible) {
        stringResource(R.string.cal_manage_visible)
    } else {
        stringResource(R.string.cal_manage_hidden)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .semantics(mergeDescendants = true) {
                role = Role.Checkbox
                stateDescription = stateLabel
            }
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(10.dp),
        color = rowBg,
        border = BorderStroke(1.dp, c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Monochrome checkbox
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isVisible) c.inkPrimary else Color.Transparent)
                    .border(
                        width = 1.5.dp,
                        color = if (isVisible) c.inkPrimary else c.hairline,
                        shape = RoundedCornerShape(6.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isVisible) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = c.surface,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = calendar.displayName,
                        fontFamily = TomoSansFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isVisible) c.inkPrimary else c.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    val badgeText = when {
                        calendar.isPrimary -> stringResource(R.string.cal_manage_badge_primary)
                        !calendar.canWrite -> stringResource(R.string.cal_manage_badge_readonly)
                        else -> null
                    }
                    if (badgeText != null) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = c.recessed,
                            border = BorderStroke(1.dp, c.hairline),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp
                        ) {
                            Text(
                                text = badgeText,
                                fontFamily = TomoMonoFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = c.inkMuted,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Text(
                    text = calendar.accountName.ifBlank { stringResource(R.string.cal_manage_local_account) },
                    fontFamily = TomoMonoFamily,
                    fontSize = 11.sp,
                    color = c.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
