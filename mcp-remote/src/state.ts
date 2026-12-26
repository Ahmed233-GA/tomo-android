import type { OAuthKvNamespace, WorkerEnv } from "./types";

interface MemoryEntry {
  value: string;
  expiresAtMs: number;
}

const memoryFallback = new Map<string, MemoryEntry>();

function pruneExpiredMemory(nowMs: number): void {
  if (memoryFallback.size < 200) return;
  for (const [k, v] of memoryFallback.entries()) {
    if (v.expiresAtMs <= nowMs) memoryFallback.delete(k);
  }
}

export interface OAuthStateStore {
  readonly isPersistentKv: boolean;
  /** Returns true if code jti was unused and is now marked consumed; false on replay. */
  consumeAuthCodeOnce(jti: string, ttlSeconds: number): Promise<boolean>;
  putSessionRefresh(sid: string, payload: StoredServerSession, ttlSeconds: number): Promise<void>;
  getSessionRefresh(sid: string): Promise<StoredServerSession | null>;
  deleteSessionRefresh(sid: string): Promise<void>;
}

export interface StoredServerSession {
  uid: string;
  email: string;
  sbRefresh: string;
  clientId: string;
}

export function createOAuthStateStore(env: WorkerEnv): OAuthStateStore {
  const kv: OAuthKvNamespace | undefined = env.TOMO_OAUTH_KV;

  async function getRaw(key: string): Promise<string | null> {
    if (kv) {
      return kv.get(key);
    }
    const now = Date.now();
    const hit = memoryFallback.get(key);
    if (!hit) return null;
    if (hit.expiresAtMs <= now) {
      memoryFallback.delete(key);
      return null;
    }
    return hit.value;
  }

  async function putRaw(key: string, value: string, ttlSeconds: number): Promise<void> {
    const safeTtl = Math.max(60, Math.trunc(ttlSeconds));
    if (kv) {
      await kv.put(key, value, { expirationTtl: safeTtl });
      return;
    }
    const now = Date.now();
    pruneExpiredMemory(now);
    memoryFallback.set(key, { value, expiresAtMs: now + safeTtl * 1000 });
  }

  async function deleteRaw(key: string): Promise<void> {
    if (kv) {
      await kv.delete(key);
      return;
    }
    memoryFallback.delete(key);
  }

  return {
    isPersistentKv: Boolean(kv),

    async consumeAuthCodeOnce(jti: string, ttlSeconds: number): Promise<boolean> {
      if (!jti) return false;
      const key = `oauth:used_code:${jti}`;
      const existing = await getRaw(key);
      if (existing !== null) return false;
      await putRaw(key, "1", ttlSeconds);
      return true;
    },

    async putSessionRefresh(sid: string, payload: StoredServerSession, ttlSeconds: number): Promise<void> {
      if (!sid) return;
      await putRaw(`oauth:sb_session:${sid}`, JSON.stringify(payload), ttlSeconds);
    },

    async getSessionRefresh(sid: string): Promise<StoredServerSession | null> {
      if (!sid) return null;
      const raw = await getRaw(`oauth:sb_session:${sid}`);
      if (!raw) return null;
      try {
        return JSON.parse(raw) as StoredServerSession;
      } catch {
        return null;
      }
    },

    async deleteSessionRefresh(sid: string): Promise<void> {
      if (!sid) return;
      await deleteRaw(`oauth:sb_session:${sid}`);
    }
  };
}
