package com.tomo.habits.core.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tomo.habits.R
import com.tomo.habits.core.ui.theme.TomoThemeTokens

data class HabitIconOption(
    val key: String,
    val label: String,
    val category: String,
    @param:DrawableRes val iconRes: Int,
    val searchTokens: String = "${label.lowercase()} ${key.lowercase()} ${category.lowercase()}"
)

data class HabitIconCategory(
    val id: String,
    @param:StringRes val labelRes: Int
)

/**
 * Static compile-time UI chrome drawables replacing material-icons-extended across screens.
 */
object TomoUiIcons {
    @DrawableRes val Bell: Int = R.drawable.ic_ui_bell
    @DrawableRes val Calendar: Int = R.drawable.ic_habit_calendar
    @DrawableRes val Timer: Int = R.drawable.ic_habit_timer
    @DrawableRes val Schedule: Int = R.drawable.ic_habit_clock
    @DrawableRes val Palette: Int = R.drawable.ic_ui_palette
    @DrawableRes val Cloud: Int = R.drawable.ic_ui_cloud
    @DrawableRes val Widgets: Int = R.drawable.ic_ui_widgets
    @DrawableRes val Info: Int = R.drawable.ic_ui_info
    @DrawableRes val Archive: Int = R.drawable.ic_ui_archive
    @DrawableRes val Minus: Int = R.drawable.ic_ui_minus
    @DrawableRes val Pause: Int = R.drawable.ic_ui_pause
    @DrawableRes val Eye: Int = R.drawable.ic_ui_eye
    @DrawableRes val EyeOff: Int = R.drawable.ic_ui_eye_off
    @DrawableRes val Backspace: Int = R.drawable.ic_ui_backspace
    @DrawableRes val Tune: Int = R.drawable.ic_ui_tune
}

/**
 * Compile-time monochrome vector icon resolver for Tomo 3B.
 * Zero reflection, zero material-icons-extended dependency, zero main-thread asset I/O.
 */
object HabitIcons {

    @DrawableRes
    fun resolveIconRes(iconKey: String): Int = HabitIconCatalog.resolveIconRes(iconKey)
}

object HabitIconCatalog {

    val categories: List<HabitIconCategory> = listOf(
        HabitIconCategory("All", R.string.habit_icon_cat_all),
        HabitIconCategory("Health", R.string.habit_icon_cat_health),
        HabitIconCategory("Fitness", R.string.habit_icon_cat_fitness),
        HabitIconCategory("Study", R.string.habit_icon_cat_study),
        HabitIconCategory("Work", R.string.habit_icon_cat_work),
        HabitIconCategory("Mind", R.string.habit_icon_cat_mind),
        HabitIconCategory("Home", R.string.habit_icon_cat_home),
        HabitIconCategory("Creative", R.string.habit_icon_cat_creative),
        HabitIconCategory("Quit", R.string.habit_icon_cat_quit)
    )

    val quickEight: List<HabitIconOption> = listOf(
        HabitIconOption("book", "Book", "Study", R.drawable.ic_habit_book, "book read pages study reading كتاب قراءة"),
        HabitIconOption("water_drop", "Water", "Health", R.drawable.ic_habit_water, "water drink hydrate cups ماء شرب"),
        HabitIconOption("directions_walk", "Walk", "Fitness", R.drawable.ic_habit_walk, "walk steps stroll cardio مشي خطوات"),
        HabitIconOption("code", "Code", "Work", R.drawable.ic_habit_code, "code dev programming terminal برمجة كود"),
        HabitIconOption("fitness_center", "Workout", "Fitness", R.drawable.ic_habit_gym, "gym workout weights strength exercise رياضة تمرين"),
        HabitIconOption("bedtime", "Sleep", "Health", R.drawable.ic_habit_sleep, "sleep bedtime rest night نوم راحة"),
        HabitIconOption("self_improvement", "Meditate", "Mind", R.drawable.ic_habit_meditate, "meditate mindfulness calm yoga تأمل هدوء"),
        HabitIconOption("edit", "Journal", "Study", R.drawable.ic_habit_journal, "journal note write diary reflection كتابة يوميات")
    )

    val allIcons: List<HabitIconOption> = listOf(
        // Health (10)
        HabitIconOption("water_drop", "Water", "Health", R.drawable.ic_habit_water, "water drink hydrate cups ماء شرب"),
        HabitIconOption("bedtime", "Sleep", "Health", R.drawable.ic_habit_sleep, "sleep bedtime rest night نوم راحة"),
        HabitIconOption("pill", "Medicine", "Health", R.drawable.ic_habit_pill, "pill vitamin supplement medication دواء فيتامين"),
        HabitIconOption("heart", "Heart", "Health", R.drawable.ic_habit_heart, "heart health care love قلب صحة"),
        HabitIconOption("apple", "Nutrition", "Health", R.drawable.ic_habit_apple, "apple food eat fruit diet تغذية أكل"),
        HabitIconOption("coffee", "Coffee", "Health", R.drawable.ic_habit_coffee, "coffee tea cafe morning caffeine قهوة شاي"),
        HabitIconOption("sun", "Morning Sun", "Health", R.drawable.ic_habit_sun, "sun sunlight morning wake outdoor شمس صباح"),
        HabitIconOption("dental", "Dental Care", "Health", R.drawable.ic_habit_dental, "dental teeth brush floss hygiene أسنان"),
        HabitIconOption("pulse", "Vitals", "Health", R.drawable.ic_habit_pulse, "pulse heart rate vitals health نبض"),
        HabitIconOption("leaf", "Nature", "Health", R.drawable.ic_habit_leaf, "leaf eco nature green outdoor طبيعة"),

        // Fitness (10)
        HabitIconOption("directions_walk", "Walk", "Fitness", R.drawable.ic_habit_walk, "walk steps stroll morning مشي خطوات"),
        HabitIconOption("run", "Run", "Fitness", R.drawable.ic_habit_run, "run jog sprint cardio marathon جري ركض"),
        HabitIconOption("fitness_center", "Workout", "Fitness", R.drawable.ic_habit_gym, "gym workout lift weights strength رياضة تمرين"),
        HabitIconOption("bike", "Cycling", "Fitness", R.drawable.ic_habit_bike, "bike cycling ride bicycle دراجة"),
        HabitIconOption("swim", "Swim", "Fitness", R.drawable.ic_habit_swim, "swim pool lap water fitness سباحة"),
        HabitIconOption("stretch", "Stretch", "Fitness", R.drawable.ic_habit_stretch, "stretch mobility warmup posture إطالة مرونة"),
        HabitIconOption("hike", "Hike", "Fitness", R.drawable.ic_habit_hike, "hike mountain trail climb outdoor جبل"),
        HabitIconOption("sport", "Sport", "Fitness", R.drawable.ic_habit_ball, "sport ball game team play كرة رياضة"),
        HabitIconOption("steps", "Steps", "Fitness", R.drawable.ic_habit_steps, "steps footprints walk 10k خطوات"),
        HabitIconOption("flame", "Burn", "Fitness", R.drawable.ic_habit_flame, "flame calories active fire streak حرق نشاط"),

        // Study (9)
        HabitIconOption("book", "Book", "Study", R.drawable.ic_habit_book, "book read pages novel literature كتاب قراءة"),
        HabitIconOption("edit", "Journal", "Study", R.drawable.ic_habit_journal, "journal note write reflection diary يوميات ملاحظة"),
        HabitIconOption("school", "Study", "Study", R.drawable.ic_habit_school, "school study lecture course exam دراسة محاضرة"),
        HabitIconOption("language", "Language", "Study", R.drawable.ic_habit_language, "language vocab translate arabic english لغة ترجمة"),
        HabitIconOption("flashcards", "Flashcards", "Study", R.drawable.ic_habit_flashcards, "flashcards review anki memorize cards مراجعة بطاقات"),
        HabitIconOption("math", "Math", "Study", R.drawable.ic_habit_math, "math problems practice logic numbers رياضيات"),
        HabitIconOption("science", "Science", "Study", R.drawable.ic_habit_science, "science lab research experiment علوم"),
        HabitIconOption("podcast", "Audio", "Study", R.drawable.ic_habit_podcast, "podcast listen headphones audiobook بودكاست استماع"),
        HabitIconOption("glasses", "Research", "Study", R.drawable.ic_habit_glasses, "glasses reading focus study بحث قراءة"),

        // Work (9)
        HabitIconOption("code", "Code", "Work", R.drawable.ic_habit_code, "code programming dev software terminal برمجة"),
        HabitIconOption("laptop", "Deep Work", "Work", R.drawable.ic_habit_laptop, "laptop computer work desk focus عمل عميق"),
        HabitIconOption("work", "Career", "Work", R.drawable.ic_habit_briefcase, "work briefcase job office task عمل وظيفة"),
        HabitIconOption("timer", "Focus Timer", "Work", R.drawable.ic_habit_timer, "timer pomodoro focus session block تركيز مؤقت"),
        HabitIconOption("calendar", "Plan Day", "Work", R.drawable.ic_habit_calendar, "calendar plan schedule review day تقويم تخطيط"),
        HabitIconOption("check_circle", "Check-in", "Work", R.drawable.ic_habit_check, "check done task habit complete إنجاز"),
        HabitIconOption("target", "Goal", "Work", R.drawable.ic_habit_target, "target goal aim milestone objective هدف"),
        HabitIconOption("inbox", "Zero Inbox", "Work", R.drawable.ic_habit_inbox, "inbox email messages tidy بريد"),
        HabitIconOption("chart", "Progress", "Work", R.drawable.ic_habit_chart, "chart growth invest metrics تقدم"),

        // Mind & Faith (9)
        HabitIconOption("self_improvement", "Meditate", "Mind", R.drawable.ic_habit_meditate, "meditate mindfulness sit calm تأمل"),
        HabitIconOption("mosque", "Prayer", "Mind", R.drawable.ic_habit_mosque, "mosque prayer faith quran salah صلاة قرآن مسجد"),
        HabitIconOption("breath", "Breathwork", "Mind", R.drawable.ic_habit_breath, "breath breathing air calm relax تنفس"),
        HabitIconOption("brain", "Mindset", "Mind", R.drawable.ic_habit_brain, "brain think mental clarity focus ذهن عقل"),
        HabitIconOption("gratitude", "Gratitude", "Mind", R.drawable.ic_habit_gratitude, "gratitude thanks kindness reflect امتنان شكر"),
        HabitIconOption("moon", "Evening", "Mind", R.drawable.ic_habit_moon, "moon night wind down routine مساء ليل"),
        HabitIconOption("clock", "Routine", "Mind", R.drawable.ic_habit_clock, "clock punctual time schedule وقت روتين"),
        HabitIconOption("star", "Priority", "Mind", R.drawable.ic_habit_star, "star top priority important highlight أولوية"),
        HabitIconOption("bolt", "Energy", "Mind", R.drawable.ic_habit_bolt, "bolt energy power spark طاقة"),

        // Home & Finance (9)
        HabitIconOption("home", "Home", "Home", R.drawable.ic_habit_home, "home house tidy family منزل بيت"),
        HabitIconOption("clean", "Clean", "Home", R.drawable.ic_habit_clean, "clean chores sweep declutter تنظيف"),
        HabitIconOption("make_bed", "Make Bed", "Home", R.drawable.ic_habit_bed, "bed make bed morning bedroom سرير"),
        HabitIconOption("cook", "Cook", "Home", R.drawable.ic_habit_cook, "cook meal prep kitchen dinner طبخ وجبة"),
        HabitIconOption("plant", "Plants", "Home", R.drawable.ic_habit_plant, "plant garden water flowers نباتات"),
        HabitIconOption("pet", "Pet Care", "Home", R.drawable.ic_habit_pet, "pet dog cat walk feed حيوان"),
        HabitIconOption("wallet", "Budget", "Home", R.drawable.ic_habit_wallet, "wallet budget expense track finance ميزانية"),
        HabitIconOption("savings", "Save Money", "Home", R.drawable.ic_habit_savings, "savings money save invest ادخار مال"),
        HabitIconOption("laundry", "Laundry", "Home", R.drawable.ic_habit_laundry, "laundry wash clothes fold غسيل"),

        // Creative & Social (8)
        HabitIconOption("music", "Music", "Creative", R.drawable.ic_habit_music, "music practice song play موسيقى"),
        HabitIconOption("brush", "Draw & Art", "Creative", R.drawable.ic_habit_brush, "brush art draw paint sketch رسم فن"),
        HabitIconOption("camera", "Photo", "Creative", R.drawable.ic_habit_camera, "camera photo capture visual تصوير"),
        HabitIconOption("pen", "Write", "Creative", R.drawable.ic_habit_pen, "pen write essay blog draft كتابة"),
        HabitIconOption("guitar", "Instrument", "Creative", R.drawable.ic_habit_guitar, "guitar piano instrument practice عزف"),
        HabitIconOption("chat", "Check In", "Creative", R.drawable.ic_habit_chat, "chat call family message reach out تواصل عائلة"),
        HabitIconOption("people", "Social", "Creative", R.drawable.ic_habit_people, "people friends community meetup أصدقاء"),
        HabitIconOption("rocket", "Side Project", "Creative", R.drawable.ic_habit_rocket, "rocket ship launch project build مشروع"),

        // Quit & Digital Hygiene (8)
        HabitIconOption("phone_off", "Phone Free", "Quit", R.drawable.ic_habit_phone_off, "phone screen detox offline digital بدون هاتف"),
        HabitIconOption("smoke_free", "Smoke Free", "Quit", R.drawable.ic_habit_smoke_free, "smoke free quit vape nicotine بدون تدخين"),
        HabitIconOption("no_drinks", "Alcohol Free", "Quit", R.drawable.ic_habit_no_drinks, "no drinks sober alcohol quit امتناع"),
        HabitIconOption("block", "Avoid", "Quit", R.drawable.ic_habit_block, "block quit stop habit break تجنب"),
        HabitIconOption("no_sugar", "No Sugar", "Quit", R.drawable.ic_habit_no_sugar, "no sugar clean eating fast diet بدون سكر"),
        HabitIconOption("bell_off", "Quiet Time", "Quit", R.drawable.ic_habit_bell_off, "bell off silent dnd notifications هدوء"),
        HabitIconOption("shield", "Boundary", "Quit", R.drawable.ic_habit_shield, "shield protect discipline boundary حماية"),
        HabitIconOption("hourglass", "Screen Limit", "Quit", R.drawable.ic_habit_hourglass, "hourglass limit wait patience تقليل الشاشة")
    )

    private val primaryMap: Map<String, Int> = allIcons.associate { it.key to it.iconRes }

    // Legacy & Material-name aliases so existing user habits & backups always render cleanly
    private val aliasMap: Map<String, Int> = mapOf(
        "CHECK" to R.drawable.ic_habit_check,
        "check" to R.drawable.ic_habit_check,
        "READ" to R.drawable.ic_habit_book,
        "menu_book" to R.drawable.ic_habit_book,
        "WATER" to R.drawable.ic_habit_water,
        "water" to R.drawable.ic_habit_water,
        "WALK" to R.drawable.ic_habit_walk,
        "walk" to R.drawable.ic_habit_walk,
        "CODE" to R.drawable.ic_habit_code,
        "GYM" to R.drawable.ic_habit_gym,
        "gym" to R.drawable.ic_habit_gym,
        "workout" to R.drawable.ic_habit_gym,
        "SLEEP" to R.drawable.ic_habit_sleep,
        "sleep" to R.drawable.ic_habit_sleep,
        "MEDITATE" to R.drawable.ic_habit_meditate,
        "meditate" to R.drawable.ic_habit_meditate,
        "JOURNAL" to R.drawable.ic_habit_journal,
        "journal" to R.drawable.ic_habit_journal,
        "note" to R.drawable.ic_habit_journal,
        // Legacy "mat:*" mappings
        "mat:MenuBook" to R.drawable.ic_habit_book,
        "mat:AutoStories" to R.drawable.ic_habit_book,
        "mat:WaterDrop" to R.drawable.ic_habit_water,
        "mat:LocalDrink" to R.drawable.ic_habit_water,
        "mat:DirectionsWalk" to R.drawable.ic_habit_walk,
        "mat:DirectionsRun" to R.drawable.ic_habit_run,
        "mat:DirectionsBike" to R.drawable.ic_habit_bike,
        "mat:Pool" to R.drawable.ic_habit_swim,
        "mat:Code" to R.drawable.ic_habit_code,
        "mat:Terminal" to R.drawable.ic_habit_code,
        "mat:FitnessCenter" to R.drawable.ic_habit_gym,
        "mat:Bedtime" to R.drawable.ic_habit_sleep,
        "mat:SelfImprovement" to R.drawable.ic_habit_meditate,
        "mat:EditNote" to R.drawable.ic_habit_journal,
        "mat:WbSunny" to R.drawable.ic_habit_sun,
        "mat:School" to R.drawable.ic_habit_school,
        "mat:Mosque" to R.drawable.ic_habit_mosque,
        "mat:Psychology" to R.drawable.ic_habit_brain,
        "mat:Timer" to R.drawable.ic_habit_timer,
        "mat:Alarm" to R.drawable.ic_habit_clock,
        "mat:Restaurant" to R.drawable.ic_habit_apple,
        "mat:LocalCafe" to R.drawable.ic_habit_coffee,
        "mat:Medication" to R.drawable.ic_habit_pill,
        "mat:Favorite" to R.drawable.ic_habit_heart,
        "mat:MonitorHeart" to R.drawable.ic_habit_pulse,
        "mat:Spa" to R.drawable.ic_habit_breath,
        "mat:CleaningServices" to R.drawable.ic_habit_clean,
        "mat:Savings" to R.drawable.ic_habit_savings,
        "mat:AccountBalanceWallet" to R.drawable.ic_habit_wallet,
        "mat:TrendingUp" to R.drawable.ic_habit_chart,
        "mat:MusicNote" to R.drawable.ic_habit_music,
        "mat:Headphones" to R.drawable.ic_habit_podcast,
        "mat:Brush" to R.drawable.ic_habit_brush,
        "mat:Palette" to R.drawable.ic_habit_brush,
        "mat:CameraAlt" to R.drawable.ic_habit_camera,
        "mat:Eco" to R.drawable.ic_habit_leaf,
        "mat:Park" to R.drawable.ic_habit_hike,
        "mat:Pets" to R.drawable.ic_habit_pet,
        "mat:SmokeFree" to R.drawable.ic_habit_smoke_free,
        "mat:NoDrinks" to R.drawable.ic_habit_no_drinks,
        "mat:MobileOff" to R.drawable.ic_habit_phone_off,
        "mat:Block" to R.drawable.ic_habit_block,
        "mat:CheckCircle" to R.drawable.ic_habit_check,
        "mat:Star" to R.drawable.ic_habit_star,
        "mat:Bolt" to R.drawable.ic_habit_bolt,
        "mat:RocketLaunch" to R.drawable.ic_habit_rocket,
        "mat:VolunteerActivism" to R.drawable.ic_habit_gratitude,
        "mat:WorkOutline" to R.drawable.ic_habit_briefcase
    )

    val totalCount: Int get() = allIcons.size

    @DrawableRes
    fun resolveIconRes(key: String): Int {
        primaryMap[key]?.let { return it }
        aliasMap[key]?.let { return it }
        val normalized = key.removePrefix("mat:").lowercase()
        primaryMap[normalized]?.let { return it }
        aliasMap[normalized]?.let { return it }
        return R.drawable.ic_habit_check
    }
}

/**
 * Strictly monochrome vector icon renderer for Tomo 3B backed by compile-time XML drawables.
 */
@Composable
fun HabitIconView(
    iconKey: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = TomoThemeTokens.colors.inkPrimary,
    size: Dp = 20.dp
) {
    val resId = HabitIconCatalog.resolveIconRes(iconKey)
    Icon(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size)
    )
}
