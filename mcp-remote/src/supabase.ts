import { emptySnapshot, normalizeSnapshot, type TomoBackupSnapshot, type WorkerEnv } from "./types";

const BACKUPS_TABLE = "tomo_backups";
const REQUEST_TIMEOUT_MS = 15_000;

export interface SupabaseUserSession {
  userId: string;
  email: string;
  accessToken: string;
  refreshToken: string;
}

export interface SupabaseStoreHooks {
  loadRefreshToken?: () => Promise<string>;
  onSessionRefreshed?: (nextSession: SupabaseUserSession) => Promise<void>;
}

export interface UserTomoStore {
  readonly email: string;
  load(signal?: AbortSignal): Promise<TomoBackupSnapshot>;
  save(snapshot: TomoBackupSnapshot, signal?: AbortSignal): Promise<void>;
}

async function fetchWithTimeout(url: string, init: RequestInit, signal?: AbortSignal): Promise<Response> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
  const onAbort = () => controller.abort();
  signal?.addEventListener("abort", onAbort, { once: true });
  try {
    return await fetch(url, { ...init, signal: controller.signal });
  } finally {
    clearTimeout(timer);
    signal?.removeEventListener("abort", onAbort);
  }
}

function supabaseBaseUrl(env: WorkerEnv): string {
  return env.TOMO_SUPABASE_URL.trim().replace(/\/+$/, "");
}

function parseSupabaseAuthError(rawText: string, status: number): string {
  try {
    const parsed = JSON.parse(rawText) as {
      error_description?: string;
      msg?: string;
      message?: string;
      error?: string;
    };
    const msg = parsed.error_description || parsed.msg || parsed.message || parsed.error;
    if (msg) {
      if (msg.toLowerCase().includes("invalid login credentials")) {
        return "Incorrect email or password. Use the same account you created in Tomo Android -> Settings -> Cloud Sync.";
      }
      if (msg.toLowerCase().includes("email not confirmed")) {
        return "Your email is not confirmed yet. Check your inbox or confirm it in Supabase, then try again.";
      }
      return msg;
    }
  } catch {
    // Fall through to generic status message
  }
  return `Sign-in failed (HTTP ${status}). Please check your email and password and try again.`;
}

export async function signInWithSupabase(
  env: WorkerEnv,
  email: string,
  password: string,
  signal?: AbortSignal
): Promise<SupabaseUserSession> {
  const res = await fetchWithTimeout(
    `${supabaseBaseUrl(env)}/auth/v1/token?grant_type=password`,
    {
      method: "POST",
      headers: {
        apikey: env.TOMO_SUPABASE_ANON_KEY,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({ email: email.trim(), password })
    },
    signal
  );

  const text = await res.text();
  if (!res.ok) {
    throw new Error(parseSupabaseAuthError(text, res.status));
  }

  const parsed = JSON.parse(text) as {
    access_token?: string;
    refresh_token?: string;
    user?: { id?: string; email?: string };
  };

  if (!parsed.access_token || !parsed.user?.id) {
    throw new Error("Tomo Cloud Sync returned an incomplete login response.");
  }

  return {
    userId: parsed.user.id,
    email: parsed.user.email ?? email.trim(),
    accessToken: parsed.access_token,
    refreshToken: parsed.refresh_token ?? ""
  };
}

export async function refreshSupabaseSession(
  env: WorkerEnv,
  refreshToken: string,
  signal?: AbortSignal
): Promise<SupabaseUserSession> {
  if (!refreshToken) {
    throw new Error("Missing refresh token. Please sign in to Tomo again.");
  }
  const res = await fetchWithTimeout(
    `${supabaseBaseUrl(env)}/auth/v1/token?grant_type=refresh_token`,
    {
      method: "POST",
      headers: {
        apikey: env.TOMO_SUPABASE_ANON_KEY,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({ refresh_token: refreshToken })
    },
    signal
  );

  const text = await res.text();
  if (!res.ok) {
    throw new Error(`Session refresh failed (HTTP ${res.status}). Please reconnect and sign in again.`);
  }

  const parsed = JSON.parse(text) as {
    access_token?: string;
    refresh_token?: string;
    user?: { id?: string; email?: string };
  };

  if (!parsed.access_token || !parsed.user?.id) {
    throw new Error("Session refresh response missing credentials.");
  }

  return {
    userId: parsed.user.id,
    email: parsed.user.email ?? "",
    accessToken: parsed.access_token,
    refreshToken: parsed.refresh_token ?? refreshToken
  };
}

export function createUserSupabaseStore(
  env: WorkerEnv,
  initialSession: SupabaseUserSession,
  hooks: SupabaseStoreHooks = {}
): UserTomoStore {
  const baseUrl = supabaseBaseUrl(env);
  const anonKey = env.TOMO_SUPABASE_ANON_KEY;
  let session: SupabaseUserSession = { ...initialSession };

  async function tryRefresh(signal?: AbortSignal): Promise<boolean> {
    let activeRefresh = session.refreshToken;
    if (!activeRefresh && hooks.loadRefreshToken) {
      activeRefresh = await hooks.loadRefreshToken();
    }
    if (!activeRefresh) return false;
    try {
      const refreshed = await refreshSupabaseSession(env, activeRefresh, signal);
      session = {
        ...refreshed,
        email: refreshed.email || session.email
      };
      if (hooks.onSessionRefreshed) {
        await hooks.onSessionRefreshed(session);
      }
      return true;
    } catch {
      return false;
    }
  }

  return {
    get email() {
      return session.email;
    },

    async load(signal?: AbortSignal): Promise<TomoBackupSnapshot> {
      const url = `${baseUrl}/rest/v1/${BACKUPS_TABLE}?user_id=eq.${encodeURIComponent(session.userId)}&select=payload,updated_at_ms&limit=1`;

      let res = await fetchWithTimeout(
        url,
        {
          method: "GET",
          headers: {
            apikey: anonKey,
            Authorization: `Bearer ${session.accessToken}`,
            Accept: "application/json"
          }
        },
        signal
      );

      if (res.status === 401 && (await tryRefresh(signal))) {
        res = await fetchWithTimeout(
          url,
          {
            method: "GET",
            headers: {
              apikey: anonKey,
              Authorization: `Bearer ${session.accessToken}`,
              Accept: "application/json"
            }
          },
          signal
        );
      }

      const body = await res.text();
      if (!res.ok) {
        throw new Error(`Failed loading Tomo cloud backup (HTTP ${res.status}): ${body.slice(0, 180)}`);
      }

      const rows = JSON.parse(body) as Array<{ payload?: string }>;
      if (!Array.isArray(rows) || rows.length === 0 || !rows[0]?.payload) {
        return emptySnapshot();
      }
      return normalizeSnapshot(JSON.parse(rows[0].payload));
    },

    async save(snapshot: TomoBackupSnapshot, signal?: AbortSignal): Promise<void> {
      const now = Date.now();
      snapshot.exportedAtMillis = now;
      const url = `${baseUrl}/rest/v1/${BACKUPS_TABLE}?on_conflict=user_id`;

      const makeBody = () =>
        JSON.stringify({
          user_id: session.userId,
          payload: JSON.stringify(snapshot),
          updated_at_ms: now
        });

      let res = await fetchWithTimeout(
        url,
        {
          method: "POST",
          headers: {
            apikey: anonKey,
            Authorization: `Bearer ${session.accessToken}`,
            "Content-Type": "application/json",
            Prefer: "resolution=merge-duplicates,return=minimal"
          },
          body: makeBody()
        },
        signal
      );

      if (res.status === 401 && (await tryRefresh(signal))) {
        res = await fetchWithTimeout(
          url,
          {
            method: "POST",
            headers: {
              apikey: anonKey,
              Authorization: `Bearer ${session.accessToken}`,
              "Content-Type": "application/json",
              Prefer: "resolution=merge-duplicates,return=minimal"
            },
            body: makeBody()
          },
          signal
        );
      }

      if (!res.ok) {
        const body = await res.text();
        throw new Error(`Failed saving Tomo cloud backup (HTTP ${res.status}): ${body.slice(0, 180)}`);
      }
    }
  };
}
