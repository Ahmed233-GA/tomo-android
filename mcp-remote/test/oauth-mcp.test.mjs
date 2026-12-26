import test from "node:test";
import assert from "node:assert/strict";
import { createDecipheriv, createHash, randomBytes } from "node:crypto";
import worker from "../dist/worker.js";

function decryptSealedTokenForTest(secret, purpose, prefix, token) {
  assert.ok(token.startsWith(prefix));
  const raw = Buffer.from(token.slice(prefix.length).replace(/-/g, "+").replace(/_/g, "/"), "base64");
  const iv = raw.subarray(0, 12);
  const tag = raw.subarray(raw.length - 16);
  const ciphertext = raw.subarray(12, raw.length - 16);
  const key = createHash("sha256").update(secret).digest();
  const decipher = createDecipheriv("aes-256-gcm", key, iv);
  decipher.setAAD(Buffer.from(`tomo-oauth-v1:${purpose}`));
  decipher.setAuthTag(tag);
  const plain = Buffer.concat([decipher.update(ciphertext), decipher.final()]).toString("utf8");
  return JSON.parse(plain).d;
}

const ORIGIN = "https://tomo-mcp.tomo-habits.workers.dev";

function createMemoryKv() {
  const store = new Map();
  return {
    store,
    async get(key) {
      return store.has(key) ? store.get(key) : null;
    },
    async put(key, value) {
      store.set(key, value);
    },
    async delete(key) {
      store.delete(key);
    }
  };
}

function base64Url(buf) {
  return buf.toString("base64").replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function createPkce() {
  const verifier = base64Url(randomBytes(32));
  const challenge = base64Url(createHash("sha256").update(verifier).digest());
  return { verifier, challenge };
}

function extractCookiePair(setCookieHeader) {
  assert.ok(setCookieHeader, "Expected Set-Cookie header");
  assert.ok(setCookieHeader.includes("HttpOnly"), "CSRF cookie must be HttpOnly");
  assert.ok(setCookieHeader.includes("Secure"), "CSRF cookie must be Secure");
  assert.ok(setCookieHeader.includes("SameSite=Lax"), "CSRF cookie must be SameSite=Lax");
  return setCookieHeader.split(";")[0];
}

test("Hardened Remote OAuth 2.1 + KV + Sequential Batch + Timezone + All 10 MCP Tools", async (t) => {
  const kv = createMemoryKv();
  const ENV = {
    TOMO_SUPABASE_URL: "https://mock.supabase.co",
    TOMO_SUPABASE_ANON_KEY: "sb_publishable_test_key",
    TOMO_OAUTH_SECRET: "test_secret_material_with_at_least_32_characters_998877",
    TOMO_OAUTH_KV: kv
  };

  let savedPayload = null;
  let forceNextSupabase401 = false;
  let refreshCount = 0;
  const originalFetch = globalThis.fetch;

  globalThis.fetch = async (input, init = {}) => {
    const url = typeof input === "string" ? input : input.url;
    const method = (init.method || "GET").toUpperCase();

    if (url.startsWith("https://mock.supabase.co/auth/v1/token?grant_type=password")) {
      const body = JSON.parse(String(init.body || "{}"));
      if (body.email === "user@tomo.app" && body.password === "correct-pass-123") {
        return new Response(
          JSON.stringify({
            access_token: "sb_jwt_initial_1",
            refresh_token: "sb_refresh_1",
            user: { id: "user-uuid-123", email: "user@tomo.app" }
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      return new Response(JSON.stringify({ error_description: "Invalid login credentials" }), {
        status: 400,
        headers: { "Content-Type": "application/json" }
      });
    }

    if (url.startsWith("https://mock.supabase.co/auth/v1/token?grant_type=refresh_token")) {
      const body = JSON.parse(String(init.body || "{}"));
      refreshCount++;
      if (body.refresh_token === "sb_refresh_1") {
        return new Response(
          JSON.stringify({
            access_token: "sb_jwt_refreshed_2",
            refresh_token: "sb_refresh_2",
            user: { id: "user-uuid-123", email: "user@tomo.app" }
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      if (body.refresh_token === "sb_refresh_2") {
        return new Response(
          JSON.stringify({
            access_token: "sb_jwt_refreshed_3",
            refresh_token: "sb_refresh_3",
            user: { id: "user-uuid-123", email: "user@tomo.app" }
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      return new Response(JSON.stringify({ error_description: `Invalid refresh token: ${body.refresh_token}` }), { status: 400 });
    }

    if (url.startsWith("https://mock.supabase.co/rest/v1/tomo_backups")) {
      const auth = init.headers?.Authorization || init.headers?.authorization || "";
      if (forceNextSupabase401 && auth === "Bearer sb_jwt_initial_1") {
        forceNextSupabase401 = false;
        return new Response(JSON.stringify({ message: "JWT expired" }), {
          status: 401,
          headers: { "Content-Type": "application/json" }
        });
      }
      assert.ok(
        auth === "Bearer sb_jwt_initial_1" ||
          auth === "Bearer sb_jwt_refreshed_2" ||
          auth === "Bearer sb_jwt_refreshed_3",
        `Unexpected Supabase auth header: ${auth}`
      );
      if (method === "GET") {
        const rows = savedPayload ? [{ payload: savedPayload, updated_at_ms: Date.now() }] : [];
        return new Response(JSON.stringify(rows), {
          status: 200,
          headers: { "Content-Type": "application/json" }
        });
      }
      if (method === "POST") {
        const body = JSON.parse(String(init.body || "{}"));
        assert.equal(body.user_id, "user-uuid-123");
        savedPayload = body.payload;
        return new Response("", { status: 201 });
      }
    }

    throw new Error(`Unexpected external fetch in test: ${method} ${url}`);
  };

  t.after(() => {
    globalThis.fetch = originalFetch;
  });

  // 1. Metadata must NOT claim client_id_metadata_document_supported
  const asRes = await worker.fetch(new Request(`${ORIGIN}/.well-known/oauth-authorization-server`), ENV);
  assert.equal(asRes.status, 200);
  const asMeta = await asRes.json();
  assert.equal(asMeta.client_id_metadata_document_supported, undefined);

  // 2. Unauthenticated /mcp -> 401 with RFC 9728 discovery header
  const unauthRes = await worker.fetch(
    new Request(`${ORIGIN}/mcp`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "initialize" })
    }),
    ENV
  );
  assert.equal(unauthRes.status, 401);

  // 3. Reject unregistered client_id (open-redirect prevention)
  const pkce = createPkce();
  const openRedirectUrl = new URL(`${ORIGIN}/authorize`);
  openRedirectUrl.searchParams.set("response_type", "code");
  openRedirectUrl.searchParams.set("client_id", "https://evil.example/client.json");
  openRedirectUrl.searchParams.set("redirect_uri", "https://evil.example/steal");
  openRedirectUrl.searchParams.set("code_challenge", pkce.challenge);
  openRedirectUrl.searchParams.set("code_challenge_method", "S256");
  const openRedirectRes = await worker.fetch(new Request(openRedirectUrl.toString()), ENV);
  assert.equal(openRedirectRes.status, 400);

  // 4. Dynamic Client Registration
  const redirectUri = "http://127.0.0.1:43210/oauth/callback";
  const regRes = await worker.fetch(
    new Request(`${ORIGIN}/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ client_name: "Antigravity Test", redirect_uris: [redirectUri] })
    }),
    ENV
  );
  assert.equal(regRes.status, 201);
  const client = await regRes.json();
  assert.ok(client.client_id.startsWith("tomo_cli_"));

  // 4b. Reject mismatched redirect_uri for registered client
  const mismatchUrl = new URL(`${ORIGIN}/authorize`);
  mismatchUrl.searchParams.set("response_type", "code");
  mismatchUrl.searchParams.set("client_id", client.client_id);
  mismatchUrl.searchParams.set("redirect_uri", "https://evil.example/callback");
  mismatchUrl.searchParams.set("code_challenge", pkce.challenge);
  mismatchUrl.searchParams.set("code_challenge_method", "S256");
  const mismatchRes = await worker.fetch(new Request(mismatchUrl.toString()), ENV);
  assert.equal(mismatchRes.status, 400);

  // 5. GET /authorize sets HttpOnly; Secure; SameSite=Lax CSRF cookie + tx token
  const state = "csrf-state-xyz";
  const authUrl = new URL(`${ORIGIN}/authorize`);
  authUrl.searchParams.set("response_type", "code");
  authUrl.searchParams.set("client_id", client.client_id);
  authUrl.searchParams.set("redirect_uri", redirectUri);
  authUrl.searchParams.set("state", state);
  authUrl.searchParams.set("code_challenge", pkce.challenge);
  authUrl.searchParams.set("code_challenge_method", "S256");

  const authGetRes = await worker.fetch(new Request(authUrl.toString()), ENV);
  assert.equal(authGetRes.status, 200);
  const csrfCookie = extractCookiePair(authGetRes.headers.get("Set-Cookie"));
  const formHtml = await authGetRes.text();
  const txMatch = /name="tx"\s+value="([^"]+)"/.exec(formHtml);
  assert.ok(txMatch && txMatch[1].startsWith("tomo_tx_"));
  const txToken = txMatch[1];

  // 6. POST /authorize WITHOUT CSRF cookie -> 403 rejected
  const noCookieForm = new FormData();
  noCookieForm.set("tx", txToken);
  noCookieForm.set("email", "user@tomo.app");
  noCookieForm.set("password", "correct-pass-123");
  const noCookieRes = await worker.fetch(
    new Request(`${ORIGIN}/authorize`, { method: "POST", body: noCookieForm }),
    ENV
  );
  assert.equal(noCookieRes.status, 403);

  // 7. POST /authorize WITH CSRF cookie -> 303 redirect with code
  const goodForm = new FormData();
  goodForm.set("tx", txToken);
  goodForm.set("email", "user@tomo.app");
  goodForm.set("password", "correct-pass-123");
  const goodSignIn = await worker.fetch(
    new Request(`${ORIGIN}/authorize`, {
      method: "POST",
      headers: { Cookie: csrfCookie },
      body: goodForm
    }),
    ENV
  );
  assert.equal(goodSignIn.status, 303);
  const location = new URL(goodSignIn.headers.get("Location"));
  const code = location.searchParams.get("code");
  assert.ok(code && code.startsWith("tomo_code_"));

  // 8. POST /token missing client_id or redirect_uri -> 400 invalid_request
  const missingClientRes = await worker.fetch(
    new Request(`${ORIGIN}/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        code,
        redirect_uri: redirectUri,
        code_verifier: pkce.verifier
      }).toString()
    }),
    ENV
  );
  assert.equal(missingClientRes.status, 400);

  const missingRedirectRes = await worker.fetch(
    new Request(`${ORIGIN}/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        code,
        client_id: client.client_id,
        code_verifier: pkce.verifier
      }).toString()
    }),
    ENV
  );
  assert.equal(missingRedirectRes.status, 400);

  // 9. Valid /token exchange -> succeeds + stores sbRefresh in KV (NOT inside token)
  const tokenRes = await worker.fetch(
    new Request(`${ORIGIN}/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        code,
        client_id: client.client_id,
        redirect_uri: redirectUri,
        code_verifier: pkce.verifier
      }).toString()
    }),
    ENV
  );
  assert.equal(tokenRes.status, 200);
  const tokens = await tokenRes.json();
  assert.ok(tokens.access_token.startsWith("tomo_at_"));
  assert.ok(tokens.refresh_token.startsWith("tomo_rt_"));

  const kvKeys = [...kv.store.keys()];
  assert.ok(kvKeys.some((k) => k.startsWith("oauth:used_code:")), "jti must be recorded in KV");
  const sessionKey = kvKeys.find((k) => k.startsWith("oauth:sb_session:"));
  assert.ok(sessionKey, "Server-side Supabase refresh session must be stored in KV");
  assert.equal(JSON.parse(kv.store.get(sessionKey)).sbRefresh, "sb_refresh_1");

  // Verify sbRefresh is NOT embedded inside tomo_at_* when TOMO_OAUTH_KV is bound
  const decodedAccess = decryptSealedTokenForTest(ENV.TOMO_OAUTH_SECRET, "access", "tomo_at_", tokens.access_token);
  assert.equal(decodedAccess.sbRefresh, "");
  assert.ok(decodedAccess.sid && decodedAccess.sid.length > 8);

  // 10. Auth code replay -> 400 invalid_grant!
  const replayRes = await worker.fetch(
    new Request(`${ORIGIN}/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        code,
        client_id: client.client_id,
        redirect_uri: redirectUri,
        code_verifier: pkce.verifier
      }).toString()
    }),
    ENV
  );
  assert.equal(replayRes.status, 400);
  const replayErr = await replayRes.json();
  assert.equal(replayErr.error, "invalid_grant");

  const mcpPost = async (body, bearer = tokens.access_token) => {
    const res = await worker.fetch(
      new Request(`${ORIGIN}/mcp`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${bearer}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify(body)
      }),
      ENV
    );
    return res;
  };

  // 11. Batch > 20 rejection (HTTP 400)
  const oversizedBatch = Array.from({ length: 21 }, (_, idx) => ({
    jsonrpc: "2.0",
    id: idx + 1,
    method: "ping"
  }));
  const oversizedRes = await mcpPost(oversizedBatch);
  assert.equal(oversizedRes.status, 400);

  // 12. Sequential batch mutations (no concurrent overwrite race) + exercise all 10 tools
  const batchRes = await mcpPost([
    {
      jsonrpc: "2.0",
      id: 101,
      method: "tools/call",
      params: { name: "tomo_create_habit", arguments: { name: "Morning Walk", reminder_time: "07:30", timezone: "Africa/Cairo" } }
    },
    {
      jsonrpc: "2.0",
      id: 102,
      method: "tools/call",
      params: { name: "tomo_create_habit", arguments: { name: "Drink Water", log_type: "COUNTER", target_value: 8, unit: "cups" } }
    },
    {
      jsonrpc: "2.0",
      id: 103,
      method: "tools/call",
      params: { name: "tomo_create_habit", arguments: { name: "Temp Habit" } }
    }
  ]);
  assert.equal(batchRes.status, 200);
  const batchJson = await batchRes.json();
  assert.equal(batchJson.length, 3);
  const walkId = batchJson[0].result.structuredContent.habit.id;
  const waterId = batchJson[1].result.structuredContent.habit.id;
  const tempId = batchJson[2].result.structuredContent.habit.id;

  // Verify all 3 survived sequential batch writes (tomo_list_habits)
  const listRes = await (await mcpPost({
    jsonrpc: "2.0",
    id: 201,
    method: "tools/call",
    params: { name: "tomo_list_habits", arguments: { timezone: "Africa/Cairo" } }
  })).json();
  assert.equal(listRes.result.structuredContent.total, 3);

  // tomo_update_habit
  const updateRes = await (await mcpPost({
    jsonrpc: "2.0",
    id: 202,
    method: "tools/call",
    params: { name: "tomo_update_habit", arguments: { habit_id: walkId, question: "Did you walk 20m?" } }
  })).json();
  assert.equal(updateRes.result.structuredContent.habit.question, "Did you walk 20m?");

  // tomo_delete_habit
  const delRes = await (await mcpPost({
    jsonrpc: "2.0",
    id: 203,
    method: "tools/call",
    params: { name: "tomo_delete_habit", arguments: { habit_id: tempId } }
  })).json();
  assert.equal(delRes.result.structuredContent.deleted, true);

  // tomo_log_habit + tomo_unlog_habit
  const logRes = await (await mcpPost({
    jsonrpc: "2.0",
    id: 204,
    method: "tools/call",
    params: { name: "tomo_log_habit", arguments: { habit_id: waterId, delta: 3, timezone: "Asia/Tokyo" } }
  })).json();
  assert.equal(logRes.result.structuredContent.entry.value, 3);
  assert.equal(logRes.result.structuredContent.timezone, "Asia/Tokyo");

  const unlogRes = await (await mcpPost({
    jsonrpc: "2.0",
    id: 205,
    method: "tools/call",
    params: { name: "tomo_unlog_habit", arguments: { habit_id: waterId, timezone: "Asia/Tokyo" } }
  })).json();
  assert.equal(unlogRes.result.structuredContent.cleared, true);

  // tomo_log_focus_session + tomo_get_habit_stats + tomo_get_focus_stats + tomo_get_today
  const focusRes = await (await mcpPost({
    jsonrpc: "2.0",
    id: 206,
    method: "tools/call",
    params: { name: "tomo_log_focus_session", arguments: { duration_minutes: 30, habit_id: walkId, timezone: "America/New_York" } }
  })).json();
  assert.equal(focusRes.result.structuredContent.recorded, true);

  const statsRes = await (await mcpPost({
    jsonrpc: "2.0",
    id: 207,
    method: "tools/call",
    params: { name: "tomo_get_habit_stats", arguments: { habit_id: walkId, timezone: "America/New_York" } }
  })).json();
  assert.equal(statsRes.result.structuredContent.totalCompleted, 1);

  const focusStatsRes = await (await mcpPost({
    jsonrpc: "2.0",
    id: 208,
    method: "tools/call",
    params: { name: "tomo_get_focus_stats", arguments: { days: 7, timezone: "America/New_York" } }
  })).json();
  assert.equal(focusStatsRes.result.structuredContent.todayMinutes, 30);
  assert.ok(focusStatsRes.result.structuredContent.mostFocusedWindow.label.includes("America/New_York"));

  // Invalid IANA timezone returns clean tool error
  const badTzRes = await (await mcpPost({
    jsonrpc: "2.0",
    id: 209,
    method: "tools/call",
    params: { name: "tomo_get_today", arguments: { timezone: "Mars/Olympus_Mons" } }
  })).json();
  assert.equal(badTzRes.result.isError, true);

  // 13. Supabase 401 inside MCP call -> refreshes using KV sbRefresh & persists rotated sb_refresh_2 in KV!
  forceNextSupabase401 = true;
  const refreshedCallRes = await (await mcpPost({
    jsonrpc: "2.0",
    id: 210,
    method: "tools/call",
    params: { name: "tomo_get_today", arguments: { timezone: "America/New_York" } }
  })).json();
  assert.equal(refreshedCallRes.result.structuredContent.doneCount, 1);
  assert.equal(refreshCount, 1);
  assert.equal(JSON.parse(kv.store.get(sessionKey)).sbRefresh, "sb_refresh_2");

  // 14. /token refresh_token requires client_id and uses the rotated sb_refresh_2 from KV!
  const missingClientRefresh = await worker.fetch(
    new Request(`${ORIGIN}/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "refresh_token",
        refresh_token: tokens.refresh_token
      }).toString()
    }),
    ENV
  );
  assert.equal(missingClientRefresh.status, 400);

  const validRefresh = await worker.fetch(
    new Request(`${ORIGIN}/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "refresh_token",
        refresh_token: tokens.refresh_token,
        client_id: client.client_id
      }).toString()
    }),
    ENV
  );
  assert.equal(validRefresh.status, 200);
  assert.equal(JSON.parse(kv.store.get(sessionKey)).sbRefresh, "sb_refresh_3");
});

test("In-memory fallback without KV still enforces code replay protection and IANA timezone dates", async (t) => {
  const ENV_NO_KV = {
    TOMO_SUPABASE_URL: "https://mock.supabase.co",
    TOMO_SUPABASE_ANON_KEY: "sb_publishable_test_key",
    TOMO_OAUTH_SECRET: "test_secret_material_with_at_least_32_characters_998877"
  };

  let savedPayload = JSON.stringify({
    schemaVersion: 2,
    exportedAtMillis: Date.now(),
    timezone: "Pacific/Kiritimati",
    habits: [],
    entries: [],
    reminders: [],
    focusSessions: []
  });

  const originalFetch = globalThis.fetch;
  globalThis.fetch = async (input, init = {}) => {
    const url = typeof input === "string" ? input : input.url;
    if (url.startsWith("https://mock.supabase.co/auth/v1/token?grant_type=password")) {
      return new Response(
        JSON.stringify({
          access_token: "sb_jwt_mem_1",
          refresh_token: "sb_refresh_mem_1",
          user: { id: "user-mem-1", email: "mem@tomo.app" }
        }),
        { status: 200, headers: { "Content-Type": "application/json" } }
      );
    }
    if (url.startsWith("https://mock.supabase.co/rest/v1/tomo_backups")) {
      return new Response(JSON.stringify([{ payload: savedPayload, updated_at_ms: Date.now() }]), {
        status: 200,
        headers: { "Content-Type": "application/json" }
      });
    }
    throw new Error(`Unexpected fetch: ${url}`);
  };
  t.after(() => {
    globalThis.fetch = originalFetch;
  });

  const redirectUri = "http://localhost:5173/cb";
  const reg = await (await worker.fetch(
    new Request(`${ORIGIN}/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ client_name: "Local Test", redirect_uris: [redirectUri] })
    }),
    ENV_NO_KV
  )).json();

  const pkce = createPkce();
  const authUrl = new URL(`${ORIGIN}/authorize`);
  authUrl.searchParams.set("response_type", "code");
  authUrl.searchParams.set("client_id", reg.client_id);
  authUrl.searchParams.set("redirect_uri", redirectUri);
  authUrl.searchParams.set("code_challenge", pkce.challenge);
  authUrl.searchParams.set("code_challenge_method", "S256");

  const getRes = await worker.fetch(new Request(authUrl.toString()), ENV_NO_KV);
  const csrfCookie = extractCookiePair(getRes.headers.get("Set-Cookie"));
  const html = await getRes.text();
  const tx = /name="tx"\s+value="([^"]+)"/.exec(html)[1];

  const form = new FormData();
  form.set("tx", tx);
  form.set("email", "mem@tomo.app");
  form.set("password", "secret-pass");
  const postRes = await worker.fetch(
    new Request(`${ORIGIN}/authorize`, { method: "POST", headers: { Cookie: csrfCookie }, body: form }),
    ENV_NO_KV
  );
  assert.equal(postRes.status, 303);
  const code = new URL(postRes.headers.get("Location")).searchParams.get("code");

  const tokenReqBody = new URLSearchParams({
    grant_type: "authorization_code",
    code,
    client_id: reg.client_id,
    redirect_uri: redirectUri,
    code_verifier: pkce.verifier
  }).toString();

  const firstExchange = await worker.fetch(
    new Request(`${ORIGIN}/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: tokenReqBody
    }),
    ENV_NO_KV
  );
  assert.equal(firstExchange.status, 200);
  const { access_token } = await firstExchange.json();

  // Second exchange with same code must fail even without KV
  const replayExchange = await worker.fetch(
    new Request(`${ORIGIN}/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: tokenReqBody
    }),
    ENV_NO_KV
  );
  assert.equal(replayExchange.status, 400);

  // Snapshot timezone (Pacific/Kiritimati) is used by default, and explicit arg overrides it
  const kiritimatiRes = await (await worker.fetch(
    new Request(`${ORIGIN}/mcp`, {
      method: "POST",
      headers: { Authorization: `Bearer ${access_token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "tools/call", params: { name: "tomo_get_today", arguments: {} } })
    }),
    ENV_NO_KV
  )).json();
  assert.equal(kiritimatiRes.result.structuredContent.timezone, "Pacific/Kiritimati");

  const honoluluRes = await (await worker.fetch(
    new Request(`${ORIGIN}/mcp`, {
      method: "POST",
      headers: { Authorization: `Bearer ${access_token}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        jsonrpc: "2.0",
        id: 2,
        method: "tools/call",
        params: { name: "tomo_get_today", arguments: { timezone: "Pacific/Honolulu" } }
      })
    }),
    ENV_NO_KV
  )).json();
  assert.equal(honoluluRes.result.structuredContent.timezone, "Pacific/Honolulu");
  assert.notEqual(
    kiritimatiRes.result.structuredContent.date,
    honoluluRes.result.structuredContent.date,
    "UTC+14 and UTC-10 must resolve to different calendar dates"
  );
});
