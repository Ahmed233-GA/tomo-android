# Design System: Tomo — Habits & Calendar (3B Tactile Monochrome Utility)

## 1. Visual Theme & Atmosphere
A quiet, Swiss-inspired tactile mobile instrument built for effortless 10-second daily habit check-ins alongside real on-device calendar schedule context. Inspired by Dieter Rams / Braun industrial clarity and native Android Material 3 precision: crisp cool near-neutral surfaces, whisper-thin structural hairlines instead of heavy drop shadows, generous 8pt whitespace rhythm, and a single calibrated Swiss Vermilion accent reserved strictly for active completion states and primary actions. Calm, purposeful, anti-clutter, fully bilingual (**English + natural Arabic with native RTL**), and 100% free of generic AI neon or playful toy bloat.

## 2. Color Palette & Material 3 Semantic Roles (Light + Dark Verified WCAG AA >= 4.5:1)

### Light Theme (Primary Showcase)
- **Canvas Mist (`canvas` / `surface`)** `#F4F5F6` — Primary app background surface (soft cool off-white, never harsh `#FFFFFF`).
- **Recessed Stone (`recessed` / `surfaceVariant`)** `#EAECEF` — Quiet recessed container for read-only calendar blocks, inactive chips, and secondary metadata strips.
- **Tactile Card (`surface` / `surfaceContainerLowest`)** `#FAFAFB` — Crisp primary surface for tappable Habit rows, modal sheets, and focal cards.
- **Graphite Ink (`inkPrimary` / `onSurface`)** `#141619` — Primary headlines, habit titles, and high-contrast legibility (never pure `#000000`, contrast `17.38:1` on `#FAFAFB`).
- **Slate Muted (`inkMuted` / `onSurfaceVariant`)** `#5A606A` — Secondary metadata, calendar descriptions, and quiet section labels (contrast `6.07:1` on `#FAFAFB`, `5.80:1` on `#F4F5F6`, `5.35:1` on `#EAECEF`).
- **Hairline Steel (`hairline` / `outlineVariant`)** `#D5D9E0` — Subtle `1dp` structural card borders and sheet top dividers.
- **Swiss Vermilion (`accent` / `primary`)** `#C93B1D` — Single brand accent reserved strictly for primary CTAs (`Save Habit`, `Done`, `+` FAB), active day indicator, and completed habit checks (contrast `4.88:1` against `#FAFAFB`).
- **Accent on Recessed (`widget_accent_on_recessed`)** `#B23015` — Calibrated accent text on `#EAECEF` recessed surfaces (contrast `5.33:1`).
- **On Vermilion (`onAccent` / `onPrimary`)** `#FAFAFB` — High-contrast label/icon color on primary accent buttons (`4.88:1`).
- **Soft Vermilion Tint (`primaryContainer`)** `#FBEAE6` — Subtle accent tint for open calendar free-gap chips and active progress badges (`onPrimaryContainer`: `#7D210E`, contrast `8.59:1`).

### Dark Slate Theme (Verified Companion)
- **Obsidian Slate (`canvas`)** `#121417` — Deep near-neutral dark canvas (never pure `#000000`).
- **Recessed Graphite (`recessed`)** `#1B1E23` — Quiet recessed calendar slots and secondary containers (`#2C323B` in Glance widgets for crisp button separation on `#22262C` rows).
- **Elevated Carbon (`surface`)** `#22262C` — Primary Habit rows, bottom sheets, and focus cards with crisp `1dp` `#363D48` hairline border.
- **Hairline Slate (`hairline`)** `#363D48` — Raised dark-mode `1dp` hairline for clear structural separation.
- **Chalk Ink (`inkPrimary`)** `#F1F3F5` — Primary text (`16.59:1` on `#121417`, `13.66:1` on `#22262C`).
- **Cool Ash (`inkMuted`)** `#9AA2AE` — Secondary labels and muted calendar titles (`7.16:1` on `#121417`, `5.90:1` on `#22262C`, `5.01:1` on `#2C323B`).
- **Signal Vermilion (`accent`)** `#F26444` — Calibrated dark-mode primary accent (`onAccent`: `#121417`, contrast `5.87:1`; `4.84:1` on `#22262C` surface; `4.90:1` on `#33201B` badge fill; `#FF7B5C` for widget recessed text at `5.07:1` on `#2C323B`).

## 3. Typography Rules (2-Font Bundled Discipline — SIL OFL)
- **Primary UI, Headlines & All CTA Buttons:** `Geist` (`res/font/geist_regular.ttf`, `geist_semibold.ttf`, `geist_bold.ttf`) — Geometric precision sans-serif, tight tracking (`-0.5sp`) on screen titles (`24sp–28sp` Bold), `15sp` SemiBold on habit titles, `14sp` SemiBold on primary/secondary CTA buttons (never monospace on buttons!).
- **Tabular Time, Counters & Compact Status Tags:** `JetBrains Mono` (`res/font/jetbrains_mono_medium.ttf`) with `fontFeatureSettings = "tnum"` — Strictly for timers (`25:00`), timestamps (`10:00–11:30`), day numbers (`11`), habit counters (`2/3`), and compact status badges.
- **Banned Fonts:** No `Inter`, no generic serifs (`Times New Roman`, `Georgia`), no decorative script fonts.

## 4. Component Stylings & Android Material 3 Ergonomics
- **Habit Cards (Primary Focal Plane):** `10dp–12dp` corner radius, `#FAFAFB` fill (`#22262C` dark), `1dp` hairline border, `min-height: 64dp`, `16dp` outer horizontal screen margins. Supports 3 distinct `>= 48dp` tactile controls:
  1. **Check (`✓`)**: `>= 48dp` hit box around crisp rounded square filling `#C93B1D` / `#F26444` on completion.
  2. **Counter (`-` / `+1`)**: `>= 48dp` precision monospace stepper buttons filling accent when daily target is hit.
  3. **Manual Note (`Log`)**: Crisp outlined utility pill opening the quick-log dialog with inline validation.
- **On-Device Calendar Context Blocks (Read-Only, Visually De-Emphasized):** Recessed `#EAECEF` (`#1B1E23` dark) tonal surface, `10dp` radius, lower visual contrast than Habits, monospace time range + quiet `"Calendar · Quiet mode"` subtext. Read-only (`READ_CALENDAR` only — never writes to user calendars).
- **Compact Week Strip:** 7 equal locale-aware columns (`heightIn(min = 52.dp)` for dynamic font-scale safety), selected day highlighted in solid accent, future check-offs blocked.
- **Bottom Navigation Bar:** Native Android Material 3 bottom bar with 3 labeled destinations (`Today`, `Calendar`, `Settings`) using stroke-consistent `24dp` monochrome vector icons.
- **Categorized Settings Hub:** Calm Dieter Rams 6-category hub (`Reminders & Sound`, `Calendar`, `Appearance & Language`, `Cloud Sync & AI (MCP)`, `Data & Widgets`, `About & Privacy`) with live 1-line subtitles, native Back stack (`Sub-screen -> Hub -> Previous Tab`), bottom `SnackbarHost`, and confirmation dialogs before destructive or overwrite actions.
- **Notification Modes (2 Focused Modes):**
  1. **Top Shade Inline (`TOP_SHADE_INLINE`)**: Log, rest day, or snooze directly from the Android notification shade.
  2. **Quick-Log Sheet (`BOTTOM_QUICK_LOG_SHEET`, Default)**: Opens a compact sheet when tapped with dynamic target chips, inline `Start Focus`, and multi-habit queue (`1 of N`).
- **Static Monochrome Icon System:** 72 compile-time `24dp` Android Vector Drawables (`res/drawable/ic_habit_*.xml`) + 12 UI chrome vectors (`ic_ui_*.xml`), zero `material-icons-extended` dependency, zero reflection.
- **Glance Home-Screen Widgets (3):** Today Habits (`4×3`), Quick Focus (`2×1` / `4×2` with day/night `Chronometer`), and Pinned Habit Grid (`2×2` `8×4` bitmap / `4×2` `12×4` bitmap), pinned via 1-tap `requestPinAppWidget()` sheet in Settings.

## 5. Layout Principles, RTL & Accessibility
- Strict 8pt spacing scale (`4, 8, 12, 16, 24, 32dp`). Minimum `16dp` horizontal screen padding.
- Respect Android 14–16 edge-to-edge safe areas (`statusBarsPadding`, `navigationBarsPadding`, `imePadding`) with `WindowInsetsControllerCompat` syncing light/dark status & navigation bar icons to `isDark`.
- Full native **Arabic RTL** support (`res/xml/locales_config.xml` + `AppCompatDelegate.setApplicationLocales`), `Icons.AutoMirrored`, locale-aware dates/weekdays, LTR numeric keypad in `DigitalTimePickerDialog`.
- TalkBack `semantics {}` (`Role.Checkbox`, `Role.RadioButton`, `Role.Switch`, `heading()`, `stateDescription`) and `>= 48dp` interactive touch targets across every control.

## 6. Motion & Interaction Philosophy
- Fast, interruptible tactile motion under `300ms`: crisp detent on check-off, `180ms–220ms` transitions, exits ~20% faster. Zero heavy drop shadows or blur scrims.

## 7. Anti-Patterns (Strictly Banned) & Brand Identity Lock
- **Locked App Icon (Icon #4 — Day Clock Arc + Checkmark):** Minimalist 3/4 circular day-clock ring with 4 inward cardinal ticks, a crisp open gap framing the Swiss/Signal Vermilion time-gap arc in the upper-right quadrant, and one centered Vermilion checkmark (Light `ic_launcher_foreground.xml` / `brand/tomo-logo-light.svg`, Dark `ic_launcher_foreground_dark.xml` / `brand/tomo-logo-dark.svg`, plus `24dp` monochrome `ic_stat_tomo.xml`).
- **Onboarding Editorial Vector Standard:** Transparent, light/dark-adaptive **object-centric Swiss ink-line vector drawables** (`ic_onboarding_rhythm.xml`, `ic_onboarding_calendar.xml`, `ic_onboarding_focus.xml` — desk clock arc, calendar free gap, Braun focus dial). Zero white rectangular slab, zero persona/gender narrowing.
- ZERO emojis anywhere in UI labels, navigation, or habit icons (monochrome vector glyphs only).
- ZERO neon glows, rainbow per-habit color pickers, gradient headers, or Material 2 drop shadows.
- ZERO forced login walls, ZERO shared cloud defaults (Local-first + optional BYO-Supabase synced over HTTPS), ZERO raw technical jargon (`EWMA`, `CalendarContract`, `FreeGapScanner`, `LWW`, `SAF`) in everyday UI copy.
