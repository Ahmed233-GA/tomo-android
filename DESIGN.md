# Design System: Tomo — Habits & Calendar (3B Tactile Monochrome Utility)

## 1. Visual Theme & Atmosphere
A quiet, Swiss-inspired tactile mobile instrument built for effortless 10-second daily habit check-ins alongside real Google Calendar schedule context. Inspired by Dieter Rams / Braun industrial clarity and native Android Material 3 precision: crisp cool near-neutral surfaces, whisper-thin structural hairlines instead of heavy drop shadows, generous 8pt whitespace rhythm, and a single calibrated Swiss Vermilion accent reserved strictly for active completion states and primary actions. Calm, purposeful, anti-clutter, and 100% free of generic AI neon or playful toy bloat.

## 2. Color Palette & Material 3 Semantic Roles (Light + Dark Verified WCAG AA)

### Light Theme (Primary Showcase)
- **Canvas Mist (`surface`)** `#F4F5F6` — Primary app background surface (soft cool off-white, never harsh `#FFFFFF`).
- **Recessed Stone (`surfaceContainer`)** `#EAECEF` — Quiet recessed container for read-only Google Calendar blocks, inactive chips, and secondary metadata strips.
- **Tactile Card (`surfaceContainerLowest`)** `#FAFAFB` — Crisp primary surface for tappable Habit rows, modal sheets, and focal cards.
- **Graphite Ink (`onSurface`)** `#141619` — Primary headlines, habit titles, and high-contrast legibility (never pure `#000000`).
- **Slate Muted (`onSurfaceVariant`)** `#5A606A` — Secondary metadata, calendar descriptions, and quiet section labels (WCAG AA >= 5.7:1).
- **Hairline Steel (`outlineVariant`)** `#D5D9E0` — Subtle `1dp` structural card borders and sheet top dividers.
- **Swiss Vermilion (`primary`)** `#C93B1D` — Single brand accent reserved strictly for primary CTAs (`Save Habit`, `Done`, `+` FAB), active day indicator, and completed habit checks (contrast >= 5.4:1 against `#FAFAFB`).
- **On Vermilion (`onPrimary`)** `#FAFAFB` — High-contrast label/icon color on primary accent buttons.
- **Soft Vermilion Tint (`primaryContainer`)** `#FBEAE6` — Subtle accent tint for open calendar free-gap chips and active progress badge (`onPrimaryContainer`: `#7D210E`).

### Dark Theme (Verified Companion)
- **Obsidian Slate (`surface`)** `#121417` — Deep near-neutral dark canvas (never pure `#000000`).
- **Recessed Graphite (`surfaceContainer`)** `#1B1E23` — Quiet recessed Google Calendar slots and secondary controls.
- **Elevated Carbon (`surfaceContainerHigh`)** `#22262C` — Primary Habit rows, bottom sheets, and focus cards with subtle `1dp` `#2E343D` top hairline.
- **Chalk Ink (`onSurface`)** `#F1F3F5` — Primary text.
- **Cool Ash (`onSurfaceVariant`)** `#9BA3AF` — Secondary labels and muted calendar titles.
- **Signal Vermilion (`primary`)** `#F26444` — Calibrated dark-mode primary accent (`onPrimary`: `#141619`, contrast >= 6.2:1).

## 3. Typography Rules (2-Font Discipline)
- **Primary UI & Headlines:** `Geist` — Geometric precision sans-serif, tight tracking (`-0.025em`) on screen titles (`24sp` SemiBold), `15sp` SemiBold on habit titles, `14sp` Regular on body/descriptions, generous line height.
- **Tabular Time & Counters:** `JetBrains Mono` — Strictly for calendar timestamps (`10:00–11:30`), day numbers (`11`), habit counters (`2/3`), and compact status tags (`tabular-nums`).
- **Banned Fonts:** No `Inter`, no generic serifs (`Times New Roman`, `Georgia`), no decorative script fonts.

## 4. Component Stylings & Android Material 3 Ergonomics
- **Habit Cards (Primary Focal Plane):** `12dp` corner radius, `#FAFAFB` fill (`#22262C` dark), `1dp` `#D5D9E0` hairline border, `min-height: 64dp`, `16dp` outer horizontal screen margins. Supports 3 distinct `>= 48dp` tactile controls on the left:
  1. **Check (`✓`)**: `44dp` square-rounded (`8dp` radius) outline box that fills `#C93B1D` on completion.
  2. **Counter (`+1`)**: Precision monospace stepper button (`+1 1/3`) filling `#C93B1D` when daily target is hit.
  3. **Manual Note (`Log`)**: Crisp outlined utility pill opening the quick-log sheet.
- **Google Calendar Context Blocks (Visually De-Emphasized):** Recessed `#EAECEF` (`#1B1E23` dark) tonal surface, `10dp` radius, lower visual contrast than Habits, monospace time range on left + muted title + quiet `"Google Calendar · Quiet mode"` subtext so users never confuse fixed events with tappable habits.
- **Compact Week Strip:** 7 equal columns (`M T W T F S S`), `48dp` tall cells, selected day highlighted in solid `#C93B1D` with `#FAFAFB` text. Never put a full month grid on the Today screen.
- **Bottom Navigation Bar:** Native Android Material 3 bottom bar with exactly 3 labeled destinations (`Today`, `Calendar`, `Settings`) using stroke-consistent `24dp` monochrome vector icons.
- **Bottom Quick-Log Sheet (Mode 2 Default) & Full-Screen Focus Card (Mode 3):** Unified Check-In anatomy — `40dp`/`56dp` tonal monochrome icon badge, habit title, optional 1-line user-written personal cue (never canned quotes), clean outlined input or `+1` stepper, and thumb-reachable bottom action bar where `Done` is the sole `#C93B1D` primary button while `Snooze` and `Skip` stay quiet neutral secondary buttons.
- **Buttons & Inputs:** Flat tactile press (`scale(0.97)`), zero drop shadows or neon glows, `>= 48dp` height, labels above inputs, always-enabled Save buttons with clean inline validation below.

## 5. Layout Principles (8pt Grid & Edge-to-Edge)
- Strict 8pt spacing scale (`4, 8, 12, 16, 24, 32dp`). Minimum `16dp` horizontal screen padding.
- Respect Android 15–16 edge-to-edge safe areas (`statusBarsPadding`, `navigationBarsPadding`, `imePadding`).
- One clear focal action per screen; whitespace separates groups instead of heavy horizontal divider lines.
- Design for narrow `360dp` Android phones and `1.5x` dynamic font scaling without clipping.

## 6. Motion & Interaction Philosophy
- Fast, interruptible tactile motion under `300ms`: `120–150ms` `scale(0.97)` press feedback + crisp spring detent on check-off; `220ms` `ease-out` bottom-sheet entrance; exits ~20% faster (`170ms`). Respect Android reduced-motion settings.

## 7. Anti-Patterns (Strictly Banned) & Brand Identity Lock
- **Locked App Icon (Icon #4 — Day Clock Arc + Checkmark):** Minimalist circular day-clock ring with subtle cardinal ticks, an open Swiss Vermilion time-gap arc in the upper-right quadrant, and one crisp Vermilion checkmark centered inside (Light `#FAFAFB`, Dark `#1B1E23`, plus `24dp` monochrome status icon).
- **Onboarding Editorial Character Standard:** Friendly young **male developer** (neat light beard, stylish glasses, casual modern hoodie/overshirt) drawn in flat ink-line Notion/Monocle style strictly on a **borderless transparent / pure `#FFFFFF` (`mix-blend-multiply`) surface** — NEVER enclosed inside a visible gray card, square box, or frame.
- ZERO emojis anywhere in UI labels, navigation, or habit icons (monochrome vector glyphs only).
- ZERO neon purple/cyan glows, rainbow per-habit color pickers, glassmorphism blur over readable text, or gradient text headers.
- ZERO fake dashboard charts, streak rings, sparkle icons, or canned AI motivational quotes.
- ZERO forced Google login walls or disabled Save buttons.
- ZERO pure `#000000` black or heavy Material 2 drop shadows.
