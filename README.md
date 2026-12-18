<div align="center">

<img src="assets/tomo-logo.png" alt="Tomo App Icon" width="112" height="112" />

# Tomo — Habits & Calendar

**A calm, tactile native Android Habit Tracker with on-device Google Calendar awareness, Focus Sessions, 10 custom notification sounds, and 3 responsive home-screen widgets.**

[![Latest Release](https://img.shields.io/github/v/release/Ahmed233-GA/tomo-android?color=C93B1D&label=Download%20APK&style=for-the-badge)](https://github.com/Ahmed233-GA/tomo-android/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9336)-141619?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Ahmed233-GA/tomo-android/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3%20%7C%20Compose-5A606A?style=for-the-badge&logo=kotlin&logoColor=white)](#tech-stack)
[![License: MIT](https://img.shields.io/badge/License-MIT-5A606A?style=for-the-badge)](LICENSE)

[**Download Latest APK (v1.1.1)**](https://github.com/Ahmed233-GA/tomo-android/releases/latest) · [**1-Link AI MCP**](#connect-to-any-ai-assistant-remote-mcp) · [**Screenshots**](#screenshots) · [**Features**](#key-features) · [**Build From Source**](#build-from-source)

</div>

---

## Quick Install (Android 8.0+)

1. Tap [**Download Latest APK**](https://github.com/Ahmed233-GA/tomo-android/releases/latest) and download **`Tomo-v1.1.1.apk`**.
2. Open the APK on your Android phone and tap **Install**.
3. Open **Tomo** — works **100% offline** out of the box (no forced sign-in).

> **Automatic Update Alerts:** Whenever a new update or patch is published to GitHub Releases, Tomo automatically notifies you on your phone and shows a clean in-app **Update Now** prompt. Your habits, focus sessions, and settings stay safely preserved across updates.

---

## Connect to Any AI Assistant (Remote MCP)

Control Tomo directly from **Antigravity**, **Claude**, **ChatGPT**, **Cursor**, or any MCP-compatible AI tool with **one single link** (OAuth 2.1 browser sign-in — no JSON passwords, no local install required):

```text
https://tomo-mcp.tomo-habits.workers.dev/mcp
```

### 3-Step Setup
1. **Enable Cloud Sync in Tomo Android:** Open **Settings → Cloud Sync** and sign in (or create a free account). You can also tap **Copy MCP Link** right inside **Settings → AI Assistant (Remote MCP)**.
2. **Paste the URL into your AI tool's Remote MCP settings:** `https://tomo-mcp.tomo-habits.workers.dev/mcp`
3. **Sign in via Browser:** Your browser opens the **Sign in to Tomo** page. Enter your Tomo Cloud Sync email & password and click **Sign in & Authorize** — your AI assistant connects automatically and stays in 2-way sync with your phone!

**10 Built-In AI Tools:**
`tomo_get_today` · `tomo_list_habits` · `tomo_create_habit` · `tomo_update_habit` · `tomo_delete_habit` · `tomo_log_habit` · `tomo_unlog_habit` · `tomo_get_habit_stats` · `tomo_log_focus_session` · `tomo_get_focus_stats` (+ `tomo://today/summary` resource)

---

## Screenshots

<div align="center">
<table>
  <tr>
    <td align="center"><img src="assets/screenshots/01-today-light.png" width="210" alt="Today Light" /><br/><sub><b>Today Dashboard (Light)</b></sub></td>
    <td align="center"><img src="assets/screenshots/02-today-dark.png" width="210" alt="Today Dark & Focus Mini-Bar" /><br/><sub><b>Dark Slate & Active Mini-Bar</b></sub></td>
    <td align="center"><img src="assets/screenshots/03-focus-timer.png" width="210" alt="Focus Timer" /><br/><sub><b>TickTick-Style Focus Dial</b></sub></td>
    <td align="center"><img src="assets/screenshots/04-focus-timeline.png" width="210" alt="Focus Break & Timeline" /><br/><sub><b>Break Cycle & Focus Timeline</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="assets/screenshots/05-habit-detail.png" width="210" alt="Habit Detail EWMA" /><br/><sub><b>EWMA Trend & Safe Backfill</b></sub></td>
    <td align="center"><img src="assets/screenshots/06-quick-log-sheet.png" width="210" alt="Bottom Quick-Log Sheet" /><br/><sub><b>Mode 2 Quick-Log Overlay</b></sub></td>
    <td align="center"><img src="assets/screenshots/07-notification-sounds.png" width="210" alt="10 Custom Notification Sounds" /><br/><sub><b>10 Custom Tomo Sounds</b></sub></td>
    <td align="center"><img src="assets/screenshots/08-glance-widgets.png" width="210" alt="3 Responsive Glance Widgets" /><br/><sub><b>3 Responsive Glance Widgets</b></sub></td>
  </tr>
</table>
</div>

---

## Key Features

### Calm, Forgiving Habit Tracking
- **3 Input Modes:** 1-tap **Check (`✓`)**, zero-typing **Counter (`+1`)**, and **Manual Note / Value** logging.
- **Habit Question Prompts:** Set a clear question per habit (e.g., *"Did you read 15 pages today?"*) displayed on reminders and overlays.
- **Loop-Style EWMA Habit Strength (`0–100%`):** Exponentially weighted strength score with `1M / 3M / 1Y` trend chart, forgiving **Skip / Rest Days**, 5-day quick backfill, 28-day zoomed backfill sheet, 16-week monochrome heatmap, Day-of-Week rhythm bars, and **Archive / Restore**.
- **Flexible Schedules & Icons:** `Daily`, `Specific Days`, `X / week`, `Every N days`, Quick 8 monochrome icons + searchable `1,763+` icon catalog, and a Google Clock–style `12h / 24h` digital time picker.

### Calendar-Aware Smart Notifications & 10 Custom Sounds
- **3 Switchable Notification Modes** in Settings:
  1. **Top Shade Inline:** Native Android notification shade with `RemoteInput` quick reply, `Done`, and `Snooze`.
  2. **Bottom Quick-Log Sheet *(Default)*:** Lightweight translucent pop-up over your current app (zero `SYSTEM_ALERT_WINDOW`).
  3. **Full-Screen Focus Card:** Calm prompt with live free-gap bar, 7-day rhythm strip, and slide-to-complete.
- **10 Built-In Custom Sounds:** `Braun Chime`, `Warm Marimba`, `Glass Tap`, `Soft Kalimba`, `Bamboo Knock`, `Morning Bell`, `Quiet Rhodes`, `Paper Click`, `Deep Gong`, and `Double Pulse` — with live preview and a dedicated **Tomo Haptics** toggle.
- **On-Device Google Calendar Sync (`CalendarContract`):** Reads your device calendar locally to pause habit reminders during busy meetings and surface real **Free Gaps**. Optional mirroring to a local `"Habits"` calendar is **visual-only** (`HAS_ALARM = 0`, `MAX_REMINDERS = 0`) — all alerts, sounds, and haptics fire exclusively from Tomo.

### TickTick-Style Focus Sessions
- **Reliable Background Engine:** Powered by an Android `ForegroundService` (`specialUse`) with `elapsedRealtime` timestamp math and a silent live `Chronometer` notification — survives screen lock and app switching without drift.
- **Pomodoro + Break Cycles + Stopwatch:** `15 / 25 / 45 / 60m` presets, `5m` Short / `15m` Long breaks, persistent **Active Focus Mini-Bar** across tabs, opt-in **Keep Screen Awake** (zero extra permissions), `End Early` Save/Discard protection with Undo, and **Focus Timeline & Weekly Trend** stats.

### 3 Responsive Home-Screen Widgets (Jetpack Glance)
1. **Today Checklist & Free Gap (`2×2` / `4×2` / `4×3`):** 1-tap check-in and `+1` counters straight from your home screen.
2. **Quick Focus Timer (`4×1` / `2×2`):** 1-tap `Start 25m Focus`, live native `<Chronometer>` while running, and today's focus total.
3. **Pinned Habit Streak & Mini Grid (`4×2` / `2×2`):** Loop-style 1-habit check-in button with EWMA strength and a 48-day monochrome consistency grid.

### Privacy & Backup
- **Offline-First & Zero Bloat:** Room local database, optional local JSON/CSV export & restore via Android SAF, and optional Email Cloud Sync.
- **Minimal Permissions:** No `SYSTEM_ALERT_WINDOW`, no `PACKAGE_USAGE_STATS`, no `AccessibilityService`, no Contacts, no Location.

---

## Tech Stack

- **Language & UI:** Kotlin `2.3.20`, Jetpack Compose (`BOM 2026.03.01`), Material 3 (`3B` Tactile Monochrome Utility Light & Dark Slate — see [DESIGN.md](DESIGN.md))
- **Persistence & Sync:** Room `2.8.1` (non-destructive migrations), DataStore Preferences, Android `CalendarContract`
- **Background & Widgets:** Jetpack Glance `1.2.0` (`SizeMode.Responsive`), WorkManager, `ForegroundService` (`specialUse`)
- **Targets:** `minSdk 26` (Android 8.0) · `compileSdk / targetSdk 36` (Android 16) · `JVM 17`

---

## Build From Source

```bash
git clone https://github.com/Ahmed233-GA/tomo-android.git
cd tomo-android
./gradlew assembleDebug testDebugUnitTest
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

---

## License

Released under the [MIT License](LICENSE).
