# Privacy Policy for Tomo — Habits & Calendar

**Effective Date:** December 26, 2026  
**App Version:** 1.2.0 (`com.tomo.habits`)

Tomo is a **local-first** habit tracker and focus timer. Your data stays on your Android device by default, with zero ads, zero third-party analytics, and zero behavioral tracking.

---

## 1. Data Stored Locally on Your Device

When you use Tomo offline (the default experience), all of your data is stored strictly in local app storage on your Android device:

- **Habits, check-in entries, notes, reminders, and focus sessions** (stored in a local Room SQLite database).
- **App preferences** (theme, language, quiet hours, notification mode, break durations, and vacation mode).

This local data is never sent to any external server unless you explicitly configure and sign in to Cloud Sync.

---

## 2. Optional Cloud Sync (Bring Your Own Supabase)

Tomo supports **opt-in** cloud sync using your own Supabase project (**Settings -> Cloud Sync & AI (MCP)**).

- **No shared developer server:** Google Play builds ship with no preconfigured cloud server or shared database. Nothing is uploaded until you paste your own HTTPS Supabase project URL and publishable key and sign in.
- **Data transmitted when enabled:** Your email address (for authentication with your Supabase project) and your JSON habit/focus backup snapshot, transmitted strictly over **HTTPS (TLS)**.
- **Token protection on device:** Cloud access and refresh tokens are encrypted at rest using the **Android Keystore (`AES-256-GCM`)** and excluded from Android Auto Backup and device-to-device transfer.
- **Optional Remote AI (MCP):** If you connect a self-hosted Tomo Remote MCP server via OAuth 2.1, only the AI assistant you explicitly authorize can read or update your habits in your Supabase project.

---

## 3. On-Device Calendar Access (`READ_CALENDAR`)

If you choose to connect your device calendar:

- Tomo requests **read-only** calendar access (`android.permission.READ_CALENDAR`).
- Calendar events are read **locally on your device** solely to display your daily schedule, calculate free focus windows, and delay habit reminders while you are in a busy event.
- Tomo **never** writes to your calendar and **never** uploads your calendar events to any server or third party.

---

## 4. What Tomo Does NOT Collect or Share

- **No ads or ad SDKs.**
- **No analytics, crash telemetry, or tracking SDKs.**
- **No selling, renting, or sharing of personal data with third parties.**
- **No location tracking, contacts access, microphone access, or camera access.**

---

## 5. Data Retention & Deletion

You remain in full control of your data at all times:

- **Local data:** Export your habits anytime as JSON or CSV in **Settings -> Data & Widgets**. Delete local data by uninstalling Tomo or clearing app storage in Android Settings.
- **Cloud account & cloud backups:** Delete your cloud account and synced backup directly in the app via **Settings -> Cloud Sync & AI (MCP) -> Delete Cloud Account**, or follow the step-by-step web instructions in [ACCOUNT-DELETION.md](ACCOUNT-DELETION.md).

---

## 6. Children's Privacy

Tomo does not knowingly collect personal information from children under 13 (or the applicable digital consent age in your country).

---

## 7. Changes & Contact

If this policy changes in a future release, the updated version will be published with the new effective date in the repository and Play Store listing. For privacy questions or deletion help, open an issue or contact the maintainer via the official Tomo repository listed on the Google Play store page.
