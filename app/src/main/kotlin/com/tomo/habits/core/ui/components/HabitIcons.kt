package com.tomo.habits.core.ui.components

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tomo.habits.core.ui.theme.TomoThemeTokens

data class HabitIconOption(
    val key: String,
    val label: String,
    val category: String,
    val icon: ImageVector
)

data class CatalogIconEntry(
    val key: String,
    val materialName: String,
    val label: String,
    val category: String,
    val searchTokens: String
)

/**
 * Monochrome-only vector icon catalog for Tomo 3B.
 * - Quick 8 curated icons for 1-tap habit creation
 * - Full 1,763+ Material vector catalog from assets/habit_icon_catalog.txt
 */
object HabitIconCatalog {

    val quickEight: List<HabitIconOption> = listOf(
        HabitIconOption("book", "Book", "Study", Icons.AutoMirrored.Outlined.MenuBook),
        HabitIconOption("water_drop", "Water", "Health", Icons.Outlined.WaterDrop),
        HabitIconOption("directions_walk", "Walk", "Fitness", Icons.AutoMirrored.Outlined.DirectionsWalk),
        HabitIconOption("code", "Code", "Work", Icons.Outlined.Code),
        HabitIconOption("fitness_center", "Workout", "Fitness", Icons.Outlined.FitnessCenter),
        HabitIconOption("bedtime", "Sleep", "Health", Icons.Outlined.Bedtime),
        HabitIconOption("self_improvement", "Meditate", "Mind & Faith", Icons.Outlined.SelfImprovement),
        HabitIconOption("edit", "Journal", "Study", Icons.Outlined.EditNote)
    )

    val categories: List<String> = listOf(
        "Popular",
        "Fitness",
        "Study",
        "Work",
        "Health",
        "Food",
        "Mind & Faith",
        "Finance",
        "Home",
        "Creative",
        "Quit",
        "Social",
        "Travel",
        "General",
        "All"
    )

    private val popularMaterialNames = listOf(
        "MenuBook", "WaterDrop", "DirectionsWalk", "Code", "FitnessCenter", "Bedtime",
        "SelfImprovement", "EditNote", "DirectionsRun", "DirectionsBike", "Pool", "WbSunny",
        "AutoStories", "School", "Mosque", "Terminal", "Psychology", "Timer",
        "Alarm", "Restaurant", "LocalCafe", "LocalDrink", "Medication", "Favorite",
        "MonitorHeart", "Spa", "CleaningServices", "Savings", "AccountBalanceWallet", "TrendingUp",
        "MusicNote", "Headphones", "Brush", "Palette", "CameraAlt", "Eco",
        "Park", "Pets", "SmokeFree", "NoDrinks", "MobileOff", "Block",
        "CheckCircle", "Star", "Bolt", "RocketLaunch", "VolunteerActivism", "WorkOutline"
    )

    private val quickByKey = quickEight.associateBy { it.key }
    private val aliasMap = mapOf(
        "check_circle" to Icons.Outlined.CheckCircle,
        "CHECK" to Icons.Outlined.CheckCircle,
        "READ" to Icons.AutoMirrored.Outlined.MenuBook,
        "WATER" to Icons.Outlined.WaterDrop,
        "WALK" to Icons.AutoMirrored.Outlined.DirectionsWalk,
        "CODE" to Icons.Outlined.Code,
        "GYM" to Icons.Outlined.FitnessCenter,
        "SLEEP" to Icons.Outlined.Bedtime,
        "MEDITATE" to Icons.Outlined.SelfImprovement,
        "JOURNAL" to Icons.Outlined.EditNote
    )

    private val vectorCache = LruCache<String, ImageVector>(360)

    @Volatile
    private var loadedCatalog: List<CatalogIconEntry>? = null

    fun loadFullCatalog(context: Context): List<CatalogIconEntry> {
        loadedCatalog?.let { return it }
        synchronized(this) {
            loadedCatalog?.let { return it }
            val result = mutableListOf<CatalogIconEntry>()

            popularMaterialNames.forEach { matName ->
                val pretty = camelToWords(matName)
                result.add(
                    CatalogIconEntry(
                        key = "mat:$matName",
                        materialName = matName,
                        label = pretty,
                        category = "Popular",
                        searchTokens = "${pretty.lowercase()} ${matName.lowercase()} popular"
                    )
                )
            }

            runCatching {
                context.assets.open("habit_icon_catalog.txt").bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        val parts = raw.split('|')
                        if (parts.size >= 2) {
                            val cat = parts[0].trim()
                            val matName = parts[1].trim()
                            val extraKw = parts.getOrNull(2).orEmpty().trim()
                            if (matName.isNotEmpty()) {
                                val pretty = camelToWords(matName)
                                result.add(
                                    CatalogIconEntry(
                                        key = "mat:$matName",
                                        materialName = matName,
                                        label = pretty,
                                        category = cat,
                                        searchTokens = "${pretty.lowercase()} ${matName.lowercase()} ${cat.lowercase()} $extraKw"
                                    )
                                )
                            }
                        }
                    }
                }
            }

            loadedCatalog = result
            return result
        }
    }

    fun totalUniqueCount(context: Context): Int {
        val list = loadFullCatalog(context)
        return list.count { it.category != "Popular" }.coerceAtLeast(quickEight.size)
    }

    fun iconFor(key: String): ImageVector {
        quickByKey[key]?.let { return it.icon }
        aliasMap[key]?.let { return it }
        val matName = key.removePrefix("mat:")
        return resolveMaterialVector(matName) ?: Icons.Outlined.CheckCircle
    }

    fun resolveMaterialVector(materialName: String): ImageVector? {
        if (materialName.isBlank()) return null
        vectorCache.get(materialName)?.let { return it }

        val resolved = resolveReflective(
            "androidx.compose.material.icons.rounded.${materialName}Kt",
            materialName,
            Icons.Rounded
        ) ?: resolveReflective(
            "androidx.compose.material.icons.automirrored.rounded.${materialName}Kt",
            materialName,
            Icons.AutoMirrored.Rounded
        ) ?: resolveReflective(
            "androidx.compose.material.icons.outlined.${materialName}Kt",
            materialName,
            Icons.Outlined
        ) ?: resolveReflective(
            "androidx.compose.material.icons.automirrored.outlined.${materialName}Kt",
            materialName,
            Icons.AutoMirrored.Outlined
        )

        if (resolved != null) {
            vectorCache.put(materialName, resolved)
        }
        return resolved
    }

    private fun resolveReflective(
        className: String,
        propertyName: String,
        receiver: Any
    ): ImageVector? = runCatching {
        val clazz = Class.forName(className)
        val getter = clazz.getMethod("get$propertyName", receiver::class.java)
        getter.invoke(null, receiver) as? ImageVector
    }.getOrNull()

    private fun camelToWords(name: String): String {
        val sb = StringBuilder(name.length + 6)
        name.forEachIndexed { idx, ch ->
            if (idx > 0 && ch.isUpperCase() && !name[idx - 1].isUpperCase()) {
                sb.append(' ')
            }
            sb.append(ch)
        }
        return sb.toString()
    }
}

/**
 * Strictly monochrome vector icon renderer for Tomo 3B.
 */
@Composable
fun HabitIconView(
    iconKey: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = TomoThemeTokens.colors.inkPrimary,
    size: Dp = 20.dp
) {
    val vector = remember(iconKey) { HabitIconCatalog.iconFor(iconKey) }
    Icon(
        imageVector = vector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size)
    )
}
