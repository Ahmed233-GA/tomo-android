import { readFile, writeFile, mkdir } from "node:fs/promises";
import { dirname } from "node:path";
import { emptySnapshot, normalizeSnapshot, type TomoBackupSnapshot } from "./types.js";

const DEFAULT_SUPABASE_URL = "https://uhnqtcfxinvgdgdhiioo.supabase.co";
const DEFAULT_SUPABASE_ANON_KEY = "sb_publishable_mQK1Ji3zNyb1Xzw_ja81qw_31ogf4j4";
const BACKUPS_TABLE = "tomo_backups";
const REQUEST_TIMEOUT_MS = 15_000;

interface SupabaseSession {
  accessToken: string;
  refreshToken: string;
  userId: string;
  email: string;
}

export interface TomoStore {
  readonly mode: "supabase" | "local-file";
  load(signal?: AbortSignal): Promise<TomoBackupSnapshot>;
  save(snapshot: TomoBackupSnapshot, signal?: AbortSignal): Promise<void>;
}

export class LocalFileTomoStore implements TomoStore {
  readonly mode = "local-file" as const;

  constructor(private readonly filePath: string) {}

  async load(): Promise<TomoBackupSnapshot> {
    try {
      const text = await readFile(this.filePath, "utf-8");
      return normalizeSnapshot(JSON.parse(text));
    } catch (err) {
      const code = (err as NodeJS.ErrnoException)?.code;
      if (code === "ENOENT") return emptySnapshot();
      throw new Error(`Could not read local Tomo file (${this.filePath}): ${(err as Error).message}`);
    }
  }

  async save(snapshot: TomoBackupSnapshot): Promise<void> {
    snapshot.exportedAtMillis = Date.now();
    await mkdir(dirname(this.filePath), { recursive: true });
    await writeFile(this.filePath, JSON.stringify(snapshot, null, 2), "utf-8");
  }
}

export class SupabaseTomoStore implements TomoStore {
  readonly mode = "supabase" as const;
  private session: SupabaseSession | null = null;
  private readonly baseUrl: string;
  private readonly anonKey: string;
  private readonly email: string;
  private readonly password: string;

  constructor() {
    this.baseUrl = (process.env.TOMO_SUPABASE_URL?.trim() || DEFAULT_SUPABASE_URL).replace(/\/+$/, "");
    this.anonKey = process.env.TOMO_SUPABASE_ANON_KEY?.trim() || DEFAULT_SUPABASE_ANON_KEY;
    this.email = process.env.TOMO_EMAIL?.trim() || "";
    this.password = process.env.TOMO_PASSWORD?.trim() || "";
  }

  private async fetchWithTimeout(url: string, init: RequestInit, signal?: AbortSignal): Promise<Response> {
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

  private async ensureSession(signal?: AbortSignal, forceReauth = false): Promise<SupabaseSession> {
    if (this.session && !forceReauth) return this.session;
    if (!this.email || !this.password) {
      throw new Error(
        "Missing TOMO_EMAIL or TOMO_PASSWORD environment variables. " +
          "Set TOMO_EMAIL and TOMO_PASSWORD (your Tomo Cloud Sync account) in your MCP config, " +
          "or set TOMO_LOCAL_FILE to test with a local Tomo JSON backup."
      );
    }

    const res = await this.fetchWithTimeout(
      `${this.baseUrl}/auth/v1/token?grant_type=password`,
      {
        method: "POST",
        headers: {
          apikey: this.anonKey,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({ email: this.email, password: this.password })
      },
      signal
    );

    const text = await res.text();
    if (!res.ok) {
      throw new Error(
        `Tomo Cloud Sync sign-in failed (HTTP ${res.status}). Check TOMO_EMAIL / TOMO_PASSWORD and confirm you created an account inside the Tomo Android app. Details: ${text.slice(0, 180)}`
      );
    }
    const parsed = JSON.parse(text) as {
      access_token?: string;
      refresh_token?: string;
      user?: { id?: string; email?: string };
    };
    if (!parsed.access_token || !parsed.user?.id) {
      throw new Error("Supabase auth response missing access_token or user.id.");
    }
    this.session = {
      accessToken: parsed.access_token,
      refreshToken: parsed.refresh_token ?? "",
      userId: parsed.user.id,
      email: parsed.user.email ?? this.email
    };
    return this.session;
  }

  async load(signal?: AbortSignal): Promise<TomoBackupSnapshot> {
    let sess = await this.ensureSession(signal);
    const url = `${this.baseUrl}/rest/v1/${BACKUPS_TABLE}?user_id=eq.${encodeURIComponent(sess.userId)}&select=payload,updated_at_ms&limit=1`;

    let res = await this.fetchWithTimeout(
      url,
      {
        method: "GET",
        headers: {
          apikey: this.anonKey,
          Authorization: `Bearer ${sess.accessToken}`,
          Accept: "application/json"
        }
      },
      signal
    );

    if (res.status === 401) {
      sess = await this.ensureSession(signal, true);
      res = await this.fetchWithTimeout(
        url,
        {
          method: "GET",
          headers: {
            apikey: this.anonKey,
            Authorization: `Bearer ${sess.accessToken}`,
            Accept: "application/json"
          }
        },
        signal
      );
    }

    const body = await res.text();
    if (!res.ok) {
      if (res.status === 404 || body.includes("relation") || body.includes("tomo_backups")) {
        throw new Error(
          `Supabase table "${BACKUPS_TABLE}" is not created yet (HTTP ${res.status}). Run the SQL setup in Supabase SQL Editor first, then retry.`
        );
      }
      throw new Error(`Failed loading Tomo cloud backup (HTTP ${res.status}): ${body.slice(0, 200)}`);
    }

    const rows = JSON.parse(body) as Array<{ payload?: string }>;
    if (!Array.isArray(rows) || rows.length === 0 || !rows[0]?.payload) {
      return emptySnapshot();
    }
    return normalizeSnapshot(JSON.parse(rows[0].payload));
  }

  async save(snapshot: TomoBackupSnapshot, signal?: AbortSignal): Promise<void> {
    let sess = await this.ensureSession(signal);
    const now = Date.now();
    snapshot.exportedAtMillis = now;
    const url = `${this.baseUrl}/rest/v1/${BACKUPS_TABLE}?on_conflict=user_id`;

    const makeBody = () =>
      JSON.stringify({
        user_id: sess.userId,
        payload: JSON.stringify(snapshot),
        updated_at_ms: now
      });

    let res = await this.fetchWithTimeout(
      url,
      {
        method: "POST",
        headers: {
          apikey: this.anonKey,
          Authorization: `Bearer ${sess.accessToken}`,
          "Content-Type": "application/json",
          Prefer: "resolution=merge-duplicates,return=minimal"
        },
        body: makeBody()
      },
      signal
    );

    if (res.status === 401) {
      sess = await this.ensureSession(signal, true);
      res = await this.fetchWithTimeout(
        url,
        {
          method: "POST",
          headers: {
            apikey: this.anonKey,
            Authorization: `Bearer ${sess.accessToken}`,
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
      throw new Error(`Failed saving Tomo cloud backup (HTTP ${res.status}): ${body.slice(0, 200)}`);
    }
  }
}

export function createTomoStore(): TomoStore {
  const localPath = process.env.TOMO_LOCAL_FILE?.trim();
  if (localPath) {
    return new LocalFileTomoStore(localPath);
  }
  return new SupabaseTomoStore();
}
