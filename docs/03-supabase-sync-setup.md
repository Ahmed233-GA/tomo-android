# Tomo — Bring Your Own Supabase (BYO-Supabase) Cloud Sync Setup

Tomo v1.2.0 uses a **Local-First + Opt-In BYO-Supabase** architecture (Option A). Google Play builds ship with zero preconfigured shared servers — you keep 100% ownership of your cloud database on your own free-tier Supabase project.

---

## 1. Create a Free Supabase Project

1. Go to [supabase.com](https://supabase.com/) and create a new project.
2. Open **Project Settings -> Data API / API Keys** and copy:
   - **Project URL** (`https://<your-ref>.supabase.co`)
   - **Publishable / Anon Key** (`sb_publishable_...` or `eyJ...`)
3. Open Tomo on Android -> **Settings -> Cloud Sync & AI (MCP)** -> paste your **HTTPS Project URL** and **Publishable Key**, then tap **Save**.

---

## 2. Create `tomo_backups` Table, RLS Policies & `updated_at_ms` Monotonic Trigger

Run this once in your Supabase **SQL Editor**:

```sql
create table if not exists public.tomo_backups (
  user_id uuid primary key references auth.users(id) on delete cascade,
  payload text not null,
  updated_at_ms bigint not null default 0
);

alter table public.tomo_backups enable row level security;

grant usage on schema public to authenticated;
grant select, insert, update, delete on table public.tomo_backups to authenticated;

drop policy if exists "Users manage own Tomo backups" on public.tomo_backups;
create policy "Users manage own Tomo backups"
  on public.tomo_backups
  for all
  to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

-- Optimistic concurrency guard: reject stale client writes with older updated_at_ms
create or replace function public.tomo_guard_monotonic_updated_at()
returns trigger
language plpgsql
as $$
begin
  if tg_op = 'UPDATE' and new.updated_at_ms < old.updated_at_ms then
    raise exception 'Stale backup rejected: incoming updated_at_ms (%) is older than stored (%)',
      new.updated_at_ms, old.updated_at_ms
      using errcode = '40001';
  end if;
  return new;
end;
$$;

drop trigger if exists trg_tomo_backups_monotonic_updated_at on public.tomo_backups;
create trigger trg_tomo_backups_monotonic_updated_at
  before update on public.tomo_backups
  for each row
  execute function public.tomo_guard_monotonic_updated_at();

notify pgrst, 'reload schema';
```

---

## 3. Deploy the `delete-account` Edge Function (Required for In-App Account Deletion)

To allow **Settings -> Cloud Sync & AI (MCP) -> Delete Cloud Account** to permanently remove both `public.tomo_backups` and `auth.users`, create a Supabase Edge Function named `delete-account`:

```ts
// supabase/functions/delete-account/index.ts
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

Deno.serve(async (req) => {
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), { status: 405 });
  }

  const authHeader = req.headers.get("Authorization");
  if (!authHeader?.startsWith("Bearer ")) {
    return new Response(JSON.stringify({ error: "Missing bearer token" }), { status: 401 });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY")!;
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;

  // 1. Verify the caller's JWT using the anon client
  const userClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authHeader } }
  });
  const { data: { user }, error: userError } = await userClient.auth.getUser();
  if (userError || !user) {
    return new Response(JSON.stringify({ error: "Unauthorized" }), { status: 401 });
  }

  // 2. Delete the authenticated user via Admin API (cascades to public.tomo_backups)
  const adminClient = createClient(supabaseUrl, serviceRoleKey);
  const { error: deleteError } = await adminClient.auth.admin.deleteUser(user.id);
  if (deleteError) {
    return new Response(JSON.stringify({ error: deleteError.message }), { status: 500 });
  }

  return new Response(JSON.stringify({ deleted: true }), {
    status: 200,
    headers: { "Content-Type": "application/json" }
  });
});
```

Deploy it with the Supabase CLI:

```bash
supabase functions deploy delete-account --no-verify-jwt
```

---

## 4. Security Notes

- **HTTPS Only:** Tomo rejects non-HTTPS (`http://`) Supabase server URLs.
- **Encrypted Tokens at Rest:** Cloud access and refresh tokens are encrypted using the Android Keystore (`AES-256-GCM`) and excluded from Android Auto Backup and device transfer.
- **Offline First:** You can skip Cloud Sync entirely and keep 100% of your habits, notes, and focus sessions locally in Room SQLite with manual JSON/CSV exports.
