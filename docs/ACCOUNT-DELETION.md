# Account & Data Deletion Guide — Tomo

**App:** Tomo — Habits & Calendar (`com.tomo.habits`)  
**Applies to:** Local-only profiles and optional Bring-Your-Own-Supabase (BYO-Supabase) cloud sync accounts.

Tomo is local-first. If you never configured Cloud Sync, no account exists on any server. If you enabled optional BYO-Supabase Cloud Sync, you can permanently delete your cloud account and synced backups either **inside the app** or **from the web**.

---

## Option 1: Delete Your Cloud Account Inside Tomo (Recommended)

1. Open **Tomo** on your Android device.
2. Go to **Settings -> Cloud Sync & AI (MCP)**.
3. Tap **Delete Cloud Account**.
4. Confirm the deletion prompt.

### What happens immediately:
- Tomo calls your Supabase project's `delete-account` Edge Function (`POST /functions/v1/delete-account`) with your authenticated session token.
- Your row in `public.tomo_backups` and your user record in `auth.users` are **permanently deleted** (via `on delete cascade`).
- Your encrypted cloud access and refresh tokens are wiped from the device's Android Keystore store, and the app switches cleanly back to a local offline profile.

---

## Option 2: Delete Your Cloud Account & Backup From the Web (No Device Required)

If you uninstalled Tomo or lost access to your device, you can delete all synced data directly in your Supabase Dashboard:

1. Sign in to the [Supabase Dashboard](https://supabase.com/dashboard) and open the Supabase project you connected to Tomo.
2. Open **Authentication -> Users**.
3. Locate your email address, open the row menu (`...`), and choose **Delete user**.
4. Because `public.tomo_backups.user_id` references `auth.users(id) on delete cascade`, deleting your user immediately removes both your authentication record and your synced habit backup row.
5. *(Optional)* Verify in **Table Editor -> `tomo_backups`** that no rows remain for your account.

---

## Option 3: Delete Local Device Data

To remove all local habits, check-in history, reminders, focus sessions, and settings stored on your Android device:

1. *(Optional)* Export a personal copy first in **Settings -> Data & Widgets -> Export JSON / Export CSV**.
2. Open Android **Settings -> Apps -> Tomo -> Storage & cache -> Clear storage**, or uninstall **Tomo**.

---

## Data Retention Summary

| Data Type | Storage Location | Retention After Deletion |
|---|---|---|
| Local habits, entries, focus sessions, settings | On-device Room DB & DataStore | Deleted immediately on Clear Storage or Uninstall |
| Encrypted cloud auth tokens | On-device Android Keystore + backup-excluded prefs | Deleted immediately on Sign Out or Account Deletion |
| Cloud account (`auth.users`) & backup (`tomo_backups`) | User's BYO-Supabase project | Deleted immediately upon confirmation (zero retention) |
