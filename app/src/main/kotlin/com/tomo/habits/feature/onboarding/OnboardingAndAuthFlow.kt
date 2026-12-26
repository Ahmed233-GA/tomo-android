package com.tomo.habits.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tomo.habits.R
import com.tomo.habits.core.cloud.EmailCloudSyncManager
import com.tomo.habits.core.data.BackupSerializer
import com.tomo.habits.core.data.HabitRepository
import com.tomo.habits.core.data.SettingsRepository
import com.tomo.habits.core.ui.components.TomoCard
import com.tomo.habits.core.ui.components.TomoIcon4Emblem
import com.tomo.habits.core.ui.components.TomoUiIcons
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoSansFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import kotlinx.coroutines.launch

private data class OnboardingPageSpec(
    @param:StringRes val stepLabelRes: Int,
    @param:DrawableRes val imageRes: Int,
    @param:StringRes val imageDescriptionRes: Int,
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int
)

private val OnboardingPages = listOf(
    OnboardingPageSpec(
        stepLabelRes = R.string.onb_step_1,
        imageRes = R.drawable.ic_onboarding_rhythm,
        imageDescriptionRes = R.string.onb_page1_image_desc,
        titleRes = R.string.onb_page1_title,
        subtitleRes = R.string.onb_page1_subtitle
    ),
    OnboardingPageSpec(
        stepLabelRes = R.string.onb_step_2,
        imageRes = R.drawable.ic_onboarding_calendar,
        imageDescriptionRes = R.string.onb_page2_image_desc,
        titleRes = R.string.onb_page2_title,
        subtitleRes = R.string.onb_page2_subtitle
    ),
    OnboardingPageSpec(
        stepLabelRes = R.string.onb_step_3,
        imageRes = R.drawable.ic_onboarding_focus,
        imageDescriptionRes = R.string.onb_page3_image_desc,
        titleRes = R.string.onb_page3_title,
        subtitleRes = R.string.onb_page3_subtitle
    )
)

@Composable
fun OnboardingTourScreen(
    initialPage: Int = 0,
    onPageChanged: (Int) -> Unit = {},
    onSkipToOffline: (() -> Unit)? = null,
    onFinished: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val safeInitial = initialPage.coerceIn(0, OnboardingPages.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { OnboardingPages.size })
    val scope = rememberCoroutineScope()

    var demoWinLogged by rememberSaveable { mutableStateOf(false) }
    var demoMode2State by rememberSaveable { mutableStateOf("idle") } // idle | done | snoozed
    var demoFocusMinutes by rememberSaveable { mutableIntStateOf(25) }

    LaunchedEffect(pagerState.currentPage) {
        onPageChanged(pagerState.currentPage)
    }

    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch {
            pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top header: 01 / 03 counter + fast Skip directly to offline Today
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(OnboardingPages[pagerState.currentPage].stepLabelRes),
                fontFamily = TomoMonoFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.inkMuted
            )
            TextButton(
                onClick = { (onSkipToOffline ?: onFinished).invoke() },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.onb_skip),
                    color = c.inkMuted,
                    fontFamily = TomoSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            val spec = OnboardingPages[page]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Transparent light/dark adaptive Swiss ink-line hero — zero white slab
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(264.dp)
                        .padding(vertical = 8.dp)
                ) {
                    Image(
                        painter = painterResource(id = spec.imageRes),
                        contentDescription = stringResource(spec.imageDescriptionRes),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 18.dp, horizontal = 8.dp)
                    )

                    when (page) {
                        0 -> {
                            FloatingTactilePill(
                                text = stringResource(R.string.onb_page1_pill_1),
                                accented = true,
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                            FloatingTactilePill(
                                text = stringResource(R.string.onb_page1_pill_2),
                                accented = false,
                                modifier = Modifier.align(Alignment.TopEnd)
                            )
                            FloatingTactilePill(
                                text = stringResource(R.string.onb_page1_pill_3),
                                accented = false,
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                        }

                        1 -> {
                            FloatingTactilePill(
                                text = stringResource(R.string.onb_page2_pill_1),
                                accented = false,
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                            FloatingTactilePill(
                                text = stringResource(R.string.onb_page2_pill_2),
                                accented = true,
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                        }

                        else -> {
                            FloatingTactilePill(
                                text = stringResource(R.string.onb_page3_pill_1),
                                accented = true,
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                            FloatingTactilePill(
                                text = stringResource(R.string.onb_page3_pill_2, demoFocusMinutes),
                                accented = false,
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(spec.titleRes),
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 30.sp,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = stringResource(spec.subtitleRes),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }

                // Interactive tactile demo chips per page
                when (page) {
                    0 -> {
                        InteractiveDemoChip(
                            label = stringResource(
                                if (demoWinLogged) R.string.onb_page1_demo_done else R.string.onb_page1_demo_idle
                            ),
                            selected = demoWinLogged,
                            onClick = { demoWinLogged = !demoWinLogged }
                        )
                    }

                    1 -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InteractiveDemoChip(
                                label = stringResource(
                                    if (demoMode2State == "done") {
                                        R.string.onb_page2_demo_done_active
                                    } else {
                                        R.string.onb_page2_demo_done_idle
                                    }
                                ),
                                selected = demoMode2State == "done",
                                onClick = {
                                    demoMode2State = if (demoMode2State == "done") "idle" else "done"
                                }
                            )
                            InteractiveDemoChip(
                                label = stringResource(
                                    if (demoMode2State == "snoozed") {
                                        R.string.onb_page2_demo_snooze_active
                                    } else {
                                        R.string.onb_page2_demo_snooze_idle
                                    }
                                ),
                                selected = demoMode2State == "snoozed",
                                onClick = {
                                    demoMode2State = if (demoMode2State == "snoozed") "idle" else "snoozed"
                                }
                            )
                        }
                    }

                    else -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(15, 25, 45, 60).forEach { mins ->
                                InteractiveDemoChip(
                                    label = stringResource(R.string.common_duration_m, mins),
                                    selected = demoFocusMinutes == mins,
                                    onClick = { demoFocusMinutes = mins }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
            }
        }

        // Bottom bar: 3-dash progress bar + Next / Get Started
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(OnboardingPages.size) { idx ->
                    val isCurrent = idx == pagerState.currentPage
                    val dashWidth by animateDpAsState(
                        targetValue = if (isCurrent) 28.dp else 12.dp,
                        animationSpec = tween(durationMillis = 180),
                        label = "onb_dash_w"
                    )
                    val dashColor by animateColorAsState(
                        targetValue = if (isCurrent) c.accent else c.hairline,
                        animationSpec = tween(durationMillis = 180),
                        label = "onb_dash_c"
                    )
                    Box(
                        modifier = Modifier
                            .width(dashWidth)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(dashColor)
                    )
                }
            }

            val isLastPage = pagerState.currentPage == OnboardingPages.lastIndex
            Button(
                onClick = {
                    if (isLastPage) {
                        onFinished()
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                },
                shape = CircleShape,
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    contentColor = c.onAccent
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = stringResource(if (isLastPage) R.string.onb_get_started else R.string.onb_next),
                    fontFamily = TomoSansFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FloatingTactilePill(
    text: String,
    accented: Boolean,
    modifier: Modifier = Modifier
) {
    val c = TomoThemeTokens.colors
    val bg = if (accented) {
        if (c.isDark) Color(0xFF33201B) else Color(0xFFFBEAE6)
    } else {
        c.surface
    }
    val border = if (accented) c.accent.copy(alpha = 0.42f) else c.hairline
    val fg = if (accented) {
        if (c.isDark) c.accent else Color(0xFF7D210E)
    } else {
        c.inkPrimary
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, border),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Text(
            text = text,
            color = fg,
            fontFamily = TomoMonoFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun InteractiveDemoChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) c.accent else c.surface,
        border = BorderStroke(1.dp, if (selected) c.accent else c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .semantics { this.selected = selected }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = c.onAccent,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                color = if (selected) c.onAccent else c.inkPrimary,
                fontFamily = TomoSansFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private enum class AuthTab { SIGN_IN, CREATE_ACCOUNT }

@Composable
fun WelcomeSignInScreen(
    cloudSyncManager: EmailCloudSyncManager,
    settingsRepository: SettingsRepository,
    habitRepository: HabitRepository,
    onRestoreCloudSnapshot: (suspend (String) -> Unit)? = null,
    onEnteredApp: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var authTab by rememberSaveable { mutableStateOf(AuthTab.SIGN_IN) }
    var serverUrlInput by rememberSaveable { mutableStateOf("") }
    var anonKeyInput by rememberSaveable { mutableStateOf("") }
    var serverLoaded by remember { mutableStateOf(false) }

    var nameInput by rememberSaveable { mutableStateOf("") }
    var emailInput by rememberSaveable { mutableStateOf("") }
    var passwordInput by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val current = settingsRepository.getCloudSessionOnce()
        if (serverUrlInput.isBlank() && current.serverUrl.isNotBlank()) {
            serverUrlInput = current.serverUrl
        }
        if (anonKeyInput.isBlank() && current.anonKey.isNotBlank()) {
            anonKeyInput = current.anonKey
        }
        serverLoaded = true
    }

    fun submitAuth() {
        focusManager.clearFocus()
        if (isLoading) return
        val resolvedUrl = serverUrlInput.trim()
        val resolvedKey = anonKeyInput.trim()
        if (!resolvedUrl.startsWith("https://") || resolvedKey.isBlank()) {
            errorMessage = context.getString(R.string.welcome_err_no_server)
            return
        }

        errorMessage = null
        infoMessage = null
        isLoading = true

        scope.launch {
            settingsRepository.setCustomSupabaseConfig(resolvedUrl, resolvedKey)
            if (authTab == AuthTab.SIGN_IN) {
                cloudSyncManager.signInWithEmail(
                    serverUrl = resolvedUrl,
                    anonKey = resolvedKey,
                    email = emailInput,
                    password = passwordInput
                ).onSuccess { session ->
                    settingsRepository.saveCloudSession(session)
                    // Restore full cloud snapshot (including focus sessions) if local DB has no habits yet
                    if (habitRepository.getAllHabitsOnce().isEmpty()) {
                        cloudSyncManager.downloadBackup(session).onSuccess { rawJson ->
                            runCatching {
                                if (onRestoreCloudSnapshot != null) {
                                    onRestoreCloudSnapshot(rawJson)
                                } else {
                                    val restored = BackupSerializer.importSnapshotFull(rawJson)
                                    if (restored.habits.isNotEmpty() || restored.focusSessions.isNotEmpty()) {
                                        habitRepository.replaceAllFromBackup(
                                            habits = restored.habits,
                                            entries = restored.entries,
                                            reminders = restored.reminders,
                                            focusSessions = restored.focusSessions
                                        )
                                    }
                                }
                            }
                        }
                    }
                    settingsRepository.completeOnboarding(
                        profileName = nameInput.ifBlank { session.email.substringBefore('@') },
                        profileEmail = session.email,
                        offline = false
                    )
                    isLoading = false
                    onEnteredApp()
                }.onFailure { err ->
                    isLoading = false
                    errorMessage = err.message ?: context.getString(R.string.welcome_err_sign_in)
                }
            } else {
                cloudSyncManager.signUpWithEmail(
                    serverUrl = resolvedUrl,
                    anonKey = resolvedKey,
                    email = emailInput,
                    password = passwordInput
                ).onSuccess { authResult ->
                    if (authResult.requiresEmailConfirmation) {
                        isLoading = false
                        infoMessage = context.getString(
                            R.string.welcome_account_created_confirm,
                            authResult.session.email
                        )
                        authTab = AuthTab.SIGN_IN
                    } else {
                        settingsRepository.saveCloudSession(authResult.session)
                        settingsRepository.completeOnboarding(
                            profileName = nameInput.ifBlank { authResult.session.email.substringBefore('@') },
                            profileEmail = authResult.session.email,
                            offline = false
                        )
                        isLoading = false
                        onEnteredApp()
                    }
                }.onFailure { err ->
                    isLoading = false
                    errorMessage = err.message ?: context.getString(R.string.welcome_err_create)
                }
            }
        }
    }

    fun submitForgotPassword() {
        focusManager.clearFocus()
        if (isLoading) return
        val resolvedUrl = serverUrlInput.trim()
        val resolvedKey = anonKeyInput.trim()
        val cleanEmail = emailInput.trim()
        when {
            !resolvedUrl.startsWith("https://") || resolvedKey.isBlank() -> {
                errorMessage = context.getString(R.string.welcome_err_no_server)
                return
            }
            !cleanEmail.contains("@") -> {
                errorMessage = context.getString(R.string.welcome_forgot_enter_email)
                return
            }
        }
        errorMessage = null
        infoMessage = null
        isLoading = true
        scope.launch {
            cloudSyncManager.sendPasswordReset(
                serverUrl = resolvedUrl,
                anonKey = resolvedKey,
                email = cleanEmail
            ).onSuccess {
                isLoading = false
                infoMessage = context.getString(R.string.welcome_forgot_sent, cleanEmail)
            }.onFailure { err ->
                isLoading = false
                errorMessage = err.message ?: context.getString(R.string.common_error_generic)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Framed Hero with TomoIcon4Emblem(size = 56.dp) + 4 universal tactile micro-badges
        TomoCard(
            cornerRadius = 14.dp,
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        HeroMicroBadge(text = stringResource(R.string.welcome_badge_gap), accented = true)
                        HeroMicroBadge(text = stringResource(R.string.welcome_badge_rhythm), accented = false)
                    }

                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(c.recessed)
                            .border(1.dp, c.hairline, RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        TomoIcon4Emblem(size = 56.dp)
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        HeroMicroBadge(text = stringResource(R.string.welcome_badge_focus), accented = false)
                        HeroMicroBadge(text = stringResource(R.string.welcome_badge_done), accented = true)
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.welcome_title),
                        color = c.inkPrimary,
                        fontFamily = TomoSansFamily,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = stringResource(R.string.welcome_subtitle),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // Prominent Zero-Wall Offline Profile option
        Surface(
            onClick = {
                if (!isLoading) {
                    scope.launch {
                        settingsRepository.completeOnboarding(
                            profileName = nameInput.ifBlank {
                                context.getString(R.string.welcome_local_profile_default)
                            },
                            offline = true
                        )
                        onEnteredApp()
                    }
                }
            },
            shape = CircleShape,
            color = c.accent,
            border = BorderStroke(1.dp, c.accent),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.welcome_continue_offline),
                    color = c.onAccent,
                    fontFamily = TomoSansFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = c.onAccent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Optional BYO-Supabase Email Sign In | Create Account Card
        TomoCard(
            cornerRadius = 14.dp,
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.recessed)
                        .border(1.dp, c.hairline, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SegmentedAuthOption(
                        label = stringResource(R.string.welcome_tab_sign_in),
                        selected = authTab == AuthTab.SIGN_IN,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            authTab = AuthTab.SIGN_IN
                            errorMessage = null
                        }
                    )
                    SegmentedAuthOption(
                        label = stringResource(R.string.welcome_tab_create),
                        selected = authTab == AuthTab.CREATE_ACCOUNT,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            authTab = AuthTab.CREATE_ACCOUNT
                            errorMessage = null
                        }
                    )
                }

                if (serverLoaded && (serverUrlInput.isBlank() || anonKeyInput.isBlank())) {
                    Text(
                        text = stringResource(R.string.welcome_byo_setup_hint),
                        color = c.inkMuted,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.settings_cloud_url_label),
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                        OutlinedTextField(
                            value = serverUrlInput,
                            onValueChange = {
                                serverUrlInput = it
                                errorMessage = null
                            },
                            placeholder = {
                                Text(stringResource(R.string.settings_cloud_url_placeholder), color = c.inkMuted)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Next
                            ),
                            colors = authTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.settings_cloud_key_label),
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                        OutlinedTextField(
                            value = anonKeyInput,
                            onValueChange = {
                                anonKeyInput = it
                                errorMessage = null
                            },
                            placeholder = {
                                Text(stringResource(R.string.settings_cloud_key_placeholder), color = c.inkMuted)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            colors = authTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (authTab == AuthTab.CREATE_ACCOUNT) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.welcome_name_label),
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            placeholder = {
                                Text(stringResource(R.string.welcome_name_placeholder), color = c.inkMuted)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            colors = authTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.welcome_email_label),
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = {
                            emailInput = it
                            errorMessage = null
                        },
                        placeholder = {
                            Text(stringResource(R.string.welcome_email_placeholder), color = c.inkMuted)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        colors = authTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.welcome_password_label),
                        color = c.inkMuted,
                        fontFamily = TomoMonoFamily,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            errorMessage = null
                        },
                        placeholder = {
                            Text(stringResource(R.string.welcome_password_placeholder), color = c.inkMuted)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(
                                    painter = painterResource(
                                        id = if (passwordVisible) TomoUiIcons.EyeOff else TomoUiIcons.Eye
                                    ),
                                    contentDescription = stringResource(
                                        if (passwordVisible) {
                                            R.string.welcome_hide_password
                                        } else {
                                            R.string.welcome_show_password
                                        }
                                    ),
                                    tint = c.inkMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitAuth() }),
                        colors = authTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (authTab == AuthTab.SIGN_IN) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { submitForgotPassword() },
                            enabled = !isLoading,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.welcome_forgot_password),
                                color = c.inkMuted,
                                fontFamily = TomoSansFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = c.accent,
                        fontFamily = TomoSansFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (infoMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = c.recessed,
                        border = BorderStroke(1.dp, c.hairline),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = infoMessage!!,
                            color = c.inkPrimary,
                            fontFamily = TomoSansFamily,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = { submitAuth() },
                    enabled = !isLoading,
                    shape = CircleShape,
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.inkPrimary,
                        contentColor = c.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = c.surface,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = stringResource(
                            if (authTab == AuthTab.SIGN_IN) {
                                R.string.welcome_sign_in_cta
                            } else {
                                R.string.welcome_create_cta
                            }
                        ),
                        fontFamily = TomoSansFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.welcome_footer_note),
            color = c.inkMuted,
            fontFamily = TomoMonoFamily,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun HeroMicroBadge(
    text: String,
    accented: Boolean
) {
    val c = TomoThemeTokens.colors
    val bg = if (accented) {
        if (c.isDark) Color(0xFF33201B) else Color(0xFFFBEAE6)
    } else {
        c.recessed
    }
    val fg = if (accented) {
        if (c.isDark) c.accent else Color(0xFF7D210E)
    } else {
        c.inkMuted
    }
    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, if (accented) c.accent.copy(alpha = 0.4f) else c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Text(
            text = text,
            color = fg,
            fontFamily = TomoMonoFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SegmentedAuthOption(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = TomoThemeTokens.colors
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) c.surface else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) c.hairline else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) c.inkPrimary else c.inkMuted,
            fontFamily = TomoSansFamily,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun authTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TomoThemeTokens.colors.inkPrimary,
    unfocusedBorderColor = TomoThemeTokens.colors.hairline,
    focusedContainerColor = TomoThemeTokens.colors.canvas,
    unfocusedContainerColor = TomoThemeTokens.colors.canvas,
    focusedTextColor = TomoThemeTokens.colors.inkPrimary,
    unfocusedTextColor = TomoThemeTokens.colors.inkPrimary,
    cursorColor = TomoThemeTokens.colors.accent
)
