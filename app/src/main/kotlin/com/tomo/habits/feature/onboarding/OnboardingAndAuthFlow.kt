package com.tomo.habits.feature.onboarding

import androidx.annotation.DrawableRes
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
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
import com.tomo.habits.core.ui.components.TomoPrimaryPillButton
import com.tomo.habits.core.ui.theme.TomoMonoFamily
import com.tomo.habits.core.ui.theme.TomoThemeTokens
import kotlinx.coroutines.launch

private data class OnboardingPageSpec(
    val stepLabel: String,
    @param:DrawableRes val imageRes: Int,
    val imageDescription: String,
    val title: String,
    val subtitle: String
)

private val OnboardingPages = listOf(
    OnboardingPageSpec(
        stepLabel = "01 / 03",
        imageRes = R.drawable.tomo_onb_1,
        imageDescription = "Developer checking off daily habits",
        title = "10-second daily check-ins",
        subtitle = "Tap once to check off, increment counters with zero typing, and build steady rhythm without guilt."
    ),
    OnboardingPageSpec(
        stepLabel = "02 / 03",
        imageRes = R.drawable.tomo_onb_2,
        imageDescription = "Developer staying focused during calendar events",
        title = "Calendar-aware quiet nudges",
        subtitle = "Tomo reads your device calendar locally, stays quiet during events, and nudges in real free gaps."
    ),
    OnboardingPageSpec(
        stepLabel = "03 / 03",
        imageRes = R.drawable.tomo_onb_3,
        imageDescription = "Developer finishing a calm focus session",
        title = "Focus timer that auto-logs",
        subtitle = "Start a calm Pomodoro or stopwatch session inside an open window and auto-log the linked habit."
    )
)

@Composable
fun OnboardingTourScreen(
    onFinished: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val pagerState = rememberPagerState(pageCount = { OnboardingPages.size })
    val scope = rememberCoroutineScope()

    var demoWinLogged by rememberSaveable { mutableStateOf(false) }
    var demoMode2State by rememberSaveable { mutableStateOf("idle") } // idle | done | snoozed
    var demoFocusMinutes by rememberSaveable { mutableIntStateOf(25) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top header: 01 / 03 counter + Skip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = OnboardingPages[pagerState.currentPage].stepLabel,
                fontFamily = TomoMonoFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.inkMuted
            )
            TextButton(
                onClick = onFinished,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Skip",
                    color = c.inkMuted,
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
                // Pure #FFFFFF borderless editorial hero — never inside a visible gray card or frame
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = spec.imageRes),
                        contentDescription = spec.imageDescription,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 10.dp)
                    )

                    when (page) {
                        0 -> {
                            FloatingTactilePill(
                                text = "Morning walk",
                                accented = true,
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                            FloatingTactilePill(
                                text = "+1 Water",
                                accented = false,
                                modifier = Modifier.align(Alignment.TopEnd)
                            )
                            FloatingTactilePill(
                                text = "78% rhythm",
                                accented = false,
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                        }

                        1 -> {
                            FloatingTactilePill(
                                text = "In Lecture · Quiet",
                                accented = false,
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                            FloatingTactilePill(
                                text = "45m Free Gap · Nudge",
                                accented = true,
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                        }

                        else -> {
                            FloatingTactilePill(
                                text = "Book · Auto-logged",
                                accented = true,
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                            FloatingTactilePill(
                                text = "Focus · ${demoFocusMinutes}m",
                                accented = false,
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = spec.title,
                        color = c.inkPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        lineHeight = 30.sp
                    )
                    Text(
                        text = spec.subtitle,
                        color = c.inkMuted,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }

                // Interactive demo chips per page
                when (page) {
                    0 -> {
                        InteractiveDemoChip(
                            label = if (demoWinLogged) "Logged your first win ✓" else "Tap to log your first win ✓",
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
                                label = if (demoMode2State == "done") "Done ✓ Logged" else "Try 1-tap Done ✓",
                                selected = demoMode2State == "done",
                                onClick = {
                                    demoMode2State = if (demoMode2State == "done") "idle" else "done"
                                }
                            )
                            InteractiveDemoChip(
                                label = if (demoMode2State == "snoozed") "Snoozed 20m" else "Snooze",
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
                                    label = "${mins}m",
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
            TomoPrimaryPillButton(
                text = if (isLastPage) "Get Started →" else "Next →",
                onClick = {
                    if (isLastPage) {
                        onFinished()
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun FloatingTactilePill(
    text: String,
    accented: Boolean,
    modifier: Modifier = Modifier
) {
    // Uses crisp light editorial pill contrast on top of the pure #FFFFFF borderless hero
    val bg = if (accented) Color(0xFFFBEAE6) else Color(0xFFF4F5F6)
    val border = if (accented) Color(0xFFC93B1D).copy(alpha = 0.35f) else Color(0xFFD5D9E0)
    val fg = if (accented) Color(0xFF7D210E) else Color(0xFF141619)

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
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                fontFamily = TomoMonoFamily,
                fontSize = 12.sp,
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
    onEnteredApp: () -> Unit
) {
    val c = TomoThemeTokens.colors
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var authTab by rememberSaveable { mutableStateOf(AuthTab.SIGN_IN) }
    var nameInput by rememberSaveable { mutableStateOf("") }
    var emailInput by rememberSaveable { mutableStateOf("") }
    var passwordInput by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    fun submitAuth() {
        focusManager.clearFocus()
        if (isLoading) return
        errorMessage = null
        infoMessage = null
        isLoading = true

        scope.launch {
            if (authTab == AuthTab.SIGN_IN) {
                cloudSyncManager.signInWithEmail(
                    email = emailInput,
                    password = passwordInput
                ).onSuccess { session ->
                    settingsRepository.saveCloudSession(session)
                    // Silently restore cloud backup if local profile has no habits yet
                    if (habitRepository.getAllHabitsOnce().isEmpty()) {
                        cloudSyncManager.downloadBackup(session).onSuccess { rawJson ->
                            runCatching {
                                val (habits, entries, reminders) = BackupSerializer.importJson(rawJson)
                                if (habits.isNotEmpty()) {
                                    habitRepository.replaceAllFromBackup(habits, entries, reminders)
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
                    errorMessage = err.message ?: "Could not sign in"
                }
            } else {
                cloudSyncManager.signUpWithEmail(
                    email = emailInput,
                    password = passwordInput
                ).onSuccess { authResult ->
                    if (authResult.requiresEmailConfirmation) {
                        isLoading = false
                        infoMessage = "Account created. Check ${authResult.session.email} to confirm, then sign in — or continue offline below."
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
                    errorMessage = err.message ?: "Could not create account"
                }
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
        // Framed Hero with TomoIcon4Emblem(size = 56.dp) + 4 left/right micro-badges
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
                        HeroMicroBadge(text = "Free gap · 45m", accented = true)
                        HeroMicroBadge(text = "12-day rhythm", accented = false)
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
                        HeroMicroBadge(text = "Ahmed · Dev", accented = false)
                        HeroMicroBadge(text = "+1 Cup · Done", accented = true)
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Welcome to Tomo",
                        color = c.inkPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp
                    )
                    Text(
                        text = "Sign in to sync encrypted backups across devices, or start locally with zero account.",
                        color = c.inkMuted,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // Segmented Sign In | Create Account Card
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
                        label = "Sign In",
                        selected = authTab == AuthTab.SIGN_IN,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            authTab = AuthTab.SIGN_IN
                            errorMessage = null
                        }
                    )
                    SegmentedAuthOption(
                        label = "Create Account",
                        selected = authTab == AuthTab.CREATE_ACCOUNT,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            authTab = AuthTab.CREATE_ACCOUNT
                            errorMessage = null
                        }
                    )
                }

                if (authTab == AuthTab.CREATE_ACCOUNT) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Display Name (optional)",
                            color = c.inkMuted,
                            fontFamily = TomoMonoFamily,
                            fontSize = 11.sp
                        )
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            placeholder = { Text("Ahmed", color = c.inkMuted) },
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
                        text = "Email",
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
                        placeholder = { Text("you@example.com", color = c.inkMuted) },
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
                        text = "Password",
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
                        placeholder = { Text("Minimum 6 characters", color = c.inkMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    tint = c.inkMuted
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

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = c.accent,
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
                        containerColor = c.accent,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = c.onAccent,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = if (authTab == AuthTab.SIGN_IN) "Sign In with Email" else "Create Cloud Account",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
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
                            profileName = nameInput.ifBlank { "Local Profile" },
                            offline = true
                        )
                        onEnteredApp()
                    }
                }
            },
            shape = CircleShape,
            color = c.surface,
            border = BorderStroke(1.dp, c.hairline),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "Continue Offline (Local Profile) →",
                    color = c.inkPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            }
        }

        Text(
            text = "All habits, reminders, and Google Calendar reads stay on-device. Cloud sync is optional.",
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
    Surface(
        shape = CircleShape,
        color = if (accented) c.accent.copy(alpha = 0.12f) else c.recessed,
        border = BorderStroke(1.dp, if (accented) c.accent.copy(alpha = 0.4f) else c.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Text(
            text = text,
            color = if (accented) c.accent else c.inkMuted,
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
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) c.surface else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) c.hairline else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) c.inkPrimary else c.inkMuted,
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
