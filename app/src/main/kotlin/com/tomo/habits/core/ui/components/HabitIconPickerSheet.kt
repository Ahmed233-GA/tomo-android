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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitIconPickerSheet(
    selectedIconKey: String,
    onSelectIcon: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val fullCatalog = remember { HabitIconCatalog.loadFullCatalog(context) }
    val totalCount = remember { HabitIconCatalog.totalUniqueCount(context) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Popular") }

    val filteredIcons = remember(searchQuery, selectedCategory, fullCatalog) {
        val q = searchQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            fullCatalog
                .asSequence()
                .filter { it.category != "Popular" }
                .filter { it.searchTokens.contains(q) }
                .distinctBy { it.key }
                .take(180)
                .toList()
        } else {
            when (selectedCategory) {
                "All" -> fullCatalog.filter { it.category != "Popular" }
                else -> fullCatalog.filter { it.category == selectedCategory }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .navigationBarsPadding()
        ) {
            HorizontalDivider(thickness = 1.dp, color = c.hairline)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Select Habit Icon",
                            color = c.inkPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$totalCount+ monochrome vector glyphs",
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close icon picker",
                            tint = c.inkPrimary
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search $totalCount+ icons (book, water, code, gym...)",
                            color = c.inkMuted,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = c.inkMuted
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = c.inkMuted
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.inkPrimary,
                        unfocusedBorderColor = c.hairline,
                        focusedContainerColor = c.canvas,
                        unfocusedContainerColor = c.canvas,
                        focusedTextColor = c.inkPrimary,
                        unfocusedTextColor = c.inkPrimary,
                        cursorColor = c.accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (searchQuery.isBlank()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(HabitIconCatalog.categories) { cat ->
                            val selected = selectedCategory == cat
                            Surface(
                                onClick = { selectedCategory = cat },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) c.inkPrimary else c.recessed,
                                border = BorderStroke(1.dp, if (selected) c.inkPrimary else c.hairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp
                            ) {
                                Text(
                                    text = if (cat == "All") "All ($totalCount)" else cat,
                                    color = if (selected) c.surface else c.inkMuted,
                                    fontFamily = TomoMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "${filteredIcons.size} matching icons",
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(
                        items = filteredIcons,
                        key = { "${it.category}_${it.key}" }
                    ) { item ->
                        val isSelected = selectedIconKey == item.key ||
                            selectedIconKey == item.materialName
                        val vector = remember(item.materialName) {
                            HabitIconCatalog.resolveMaterialVector(item.materialName)
                        }
                        if (vector != null) {
                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) c.accent else c.recessed)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) c.accent else c.hairline,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        onSelectIcon(item.key)
                                        onDismiss()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = vector,
                                    contentDescription = item.label,
                                    tint = if (isSelected) c.onAccent else c.inkPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
