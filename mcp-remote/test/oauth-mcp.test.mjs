import test from "node:test";
import assert from "node:assert/strict";
import { createHash, randomBytes } from "node:crypto";
import worker from "../dist/worker.js";

const ORIGIN = "https://tomo-mcp.tomo-habits.workers.dev";
const ENV = {
  TOMO_SUPABASE_URL: "https://mock.supabase.co",
  TOMO_SUPABASE_ANON_KEY: "sb_publishable_test_key",
  TOMO_OAUTH_SECRET: "test_secret_material_with_at_least_32_characters_998877"
};

function base64Url(buf) {
  return buf.toString("base64").replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function createPkce() {
  const verifier = base64Url(randomBytes(32));
  const challenge = base64Url(createHash("sha256").update(verifier).digest());
  return { verifier, challenge };
}

test("Full Remote OAuth 2.1 + PKCE + Streamable HTTP MCP end-to-end flow", async (t) => {
  let savedPayload = null;
  const originalFetch = globalThis.fetch;

  globalThis.fetch = async (input, init = {}) => {
    const url = typeof input === "string" ? input : input.url;
    const method = (init.method || "GET").toUpperCase();

    if (url.startsWith("https://mock.supabase.co/auth/v1/token?grant_type=password")) {
      const body = JSON.parse(String(init.body || "{}"));
      if (body.email === "ahmed@tomo.app" && body.password === "correct-pass-123") {
        return new Response(
          JSON.stringify({
            access_token: "sb_jwt_initial_1",
            refresh_token: "sb_refresh_1",
            user: { id: "user-uuid-123", email: "ahmed@tomo.app" }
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
      if (body.refresh_token === "sb_refresh_1") {
        return new Response(
          JSON.stringify({
            access_token: "sb_jwt_refreshed_2",
            refresh_token: "sb_refresh_2",
            user: { id: "user-uuid-123", email: "ahmed@tomo.app" }
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      return new Response(JSON.stringify({ error_description: "Invalid refresh token" }), { status: 400 });
    }

    if (url.startsWith("https://mock.supabase.co/rest/v1/tomo_backups")) {
      const auth = init.headers?.Authorization || init.headers?.authorization || "";
      assert.ok(
        auth === "Bearer sb_jwt_initial_1" || auth === "Bearer sb_jwt_refreshed_2",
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

  // 1. Landing page & Health
  const landingRes = await worker.fetch(new Request(`${ORIGIN}/`), ENV);
  assert.equal(landingRes.status, 200);
  const landingHtml = await landingRes.text();
  assert.ok(landingHtml.includes(`${ORIGIN}/mcp`));

  // 2. Unauthenticated /mcp -> 401 with RFC 9728 WWW-Authenticate discovery header
  const unauthRes = await worker.fetch(
    new Request(`${ORIGIN}/mcp`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "initialize" })
    }),
    ENV
  );
  assert.equal(unauthRes.status, 401);
  const wwwAuth = unauthRes.headers.get("WWW-Authenticate") || "";
  assert.ok(wwwAuth.includes(`resource_metadata="${ORIGIN}/.well-known/oauth-protected-resource"`));

  // 3. Discovery metadata endpoints
  const prmRes = await worker.fetch(new Request(`${ORIGIN}/.well-known/oauth-protected-resource`), ENV);
  assert.equal(prmRes.status, 200);
  const prm = await prmRes.json();
  assert.equal(prm.resource, `${ORIGIN}/mcp`);
  assert.deepEqual(prm.authorization_servers, [ORIGIN]);

  const asRes = await worker.fetch(new Request(`${ORIGIN}/.well-known/oauth-authorization-server`), ENV);
  assert.equal(asRes.status, 200);
  const asMeta = await asRes.json();
  assert.equal(asMeta.authorization_endpoint, `${ORIGIN}/authorize`);
  assert.equal(asMeta.token_endpoint, `${ORIGIN}/token`);
  assert.equal(asMeta.registration_endpoint, `${ORIGIN}/register`);

  // 4. Dynamic Client Registration (blocks javascript: URI, accepts localhost callback)
  const badReg = await worker.fetch(
    new Request(`${ORIGIN}/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ client_name: "Bad", redirect_uris: ["javascript:alert(1)"] })
    }),
    ENV
  );
  assert.equal(badReg.status, 400);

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

  // 5. GET /authorize renders Tomo Sign-In form with signed tx token
  const pkce = createPkce();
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
  const authCsp = authGetRes.headers.get("Content-Security-Policy") || "";
  assert.ok(!authCsp.includes("form-action"), "CSP form-action must not block OAuth redirects in Chromium");
  const formHtml = await authGetRes.text();
  assert.ok(formHtml.includes("Antigravity Test"));
  const txMatch = /name="tx"\s+value="([^"]+)"/.exec(formHtml);
  assert.ok(txMatch && txMatch[1].startsWith("tomo_tx_"), "Missing tx token in sign-in form");
  const txToken = txMatch[1];

  // 6. POST /authorize with wrong password -> 401 inline error page
  const badForm = new FormData();
  badForm.set("tx", txToken);
  badForm.set("email", "ahmed@tomo.app");
  badForm.set("password", "wrong-password");
  const badSignIn = await worker.fetch(new Request(`${ORIGIN}/authorize`, { method: "POST", body: badForm }), ENV);
  assert.equal(badSignIn.status, 401);
  const badHtml = await badSignIn.text();
  assert.ok(badHtml.includes("Incorrect email or password"));

  // 7. POST /authorize with valid password -> 302 redirect with ?code=...&state=...
  const goodForm = new FormData();
  goodForm.set("tx", txToken);
  goodForm.set("email", "ahmed@tomo.app");
  goodForm.set("password", "correct-pass-123");
  const goodSignIn = await worker.fetch(new Request(`${ORIGIN}/authorize`, { method: "POST", body: goodForm }), ENV);
  assert.equal(goodSignIn.status, 303);
  const location = new URL(goodSignIn.headers.get("Location"));
  assert.equal(`${location.origin}${location.pathname}`, redirectUri);
  assert.equal(location.searchParams.get("state"), state);
  const code = location.searchParams.get("code");
  assert.ok(code && code.startsWith("tomo_code_"));

  // 8. POST /token with wrong PKCE verifier -> 400 invalid_grant
  const badTokenRes = await worker.fetch(
    new Request(`${ORIGIN}/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        code,
        client_id: client.client_id,
        redirect_uri: redirectUri,
        code_verifier: "wrong_verifier_string_that_is_at_least_43_characters_long_000"
      }).toString()
    }),
    ENV
  );
  assert.equal(badTokenRes.status, 400);

  // 9. POST /token with valid PKCE verifier -> access_token + refresh_token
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

  // 10. Token purpose isolation: refresh_token must NOT work as access_token on /mcp
  const wrongPurposeRes = await worker.fetch(
    new Request(`${ORIGIN}/mcp`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${tokens.refresh_token}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "tools/list" })
    }),
    ENV
  );
  assert.equal(wrongPurposeRes.status, 401);

  // Helper for authenticated MCP calls
  const mcpCall = async (body, bearer = tokens.access_token) => {
    const res = await worker.fetch(
      new Request(`${ORIGIN}/mcp`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${bearer}`,
          "Content-Type": "application/json",
          Accept: "application/json, text/event-stream"
        },
        body: JSON.stringify(body)
      }),
      ENV
    );
    assert.equal(res.status, 200);
    return res.json();
  };

  // 11. MCP initialize + tools/list (all 10 tools)
  const initResp = await mcpCall({
    jsonrpc: "2.0",
    id: 1,
    method: "initialize",
    params: { protocolVersion: "2025-06-18", capabilities: {}, clientInfo: { name: "test", version: "1.0" } }
  });
  assert.equal(initResp.result.protocolVersion, "2025-06-18");
  assert.equal(initResp.result.serverInfo.name, "tomo-mcp-server");

  const listResp = await mcpCall({ jsonrpc: "2.0", id: 2, method: "tools/list" });
  assert.equal(listResp.result.tools.length, 10);

  // 12. Create habit -> Log habit -> Log focus -> Get today -> Read resource
  const createResp = await mcpCall({
    jsonrpc: "2.0",
    id: 3,
    method: "tools/call",
    params: {
      name: "tomo_create_habit",
      arguments: { name: "Morning Walk", question: "Did you walk 20 minutes?", reminder_time: "07:30" }
    }
  });
  assert.equal(createResp.result.structuredContent.created, true);
  const habitId = createResp.result.structuredContent.habit.id;

  const logResp = await mcpCall({
    jsonrpc: "2.0",
    id: 4,
    method: "tools/call",
    params: { name: "tomo_log_habit", arguments: { habit_id: habitId, status: "DONE", note: "Sunny morning" } }
  });
  assert.equal(logResp.result.structuredContent.logged, true);

  const focusResp = await mcpCall({
    jsonrpc: "2.0",
    id: 5,
    method: "tools/call",
    params: { name: "tomo_log_focus_session", arguments: { duration_minutes: 25, habit_id: habitId } }
  });
  assert.equal(focusResp.result.structuredContent.recorded, true);

  const todayResp = await mcpCall({
    jsonrpc: "2.0",
    id: 6,
    method: "tools/call",
    params: { name: "tomo_get_today", arguments: {} }
  });
  assert.equal(todayResp.result.structuredContent.doneCount, 1);
  assert.equal(todayResp.result.structuredContent.todayFocusMinutes, 25);

  const resRead = await mcpCall({
    jsonrpc: "2.0",
    id: 7,
    method: "resources/read",
    params: { uri: "tomo://today/summary" }
  });
  assert.ok(resRead.result.contents[0].text.includes("Morning Walk"));

  // 13. Refresh token rotation -> works on /mcp
  const refreshRes = await worker.fetch(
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
  assert.equal(refreshRes.status, 200);
  const rotated = await refreshRes.json();
  assert.ok(rotated.access_token.startsWith("tomo_at_"));

  const afterRefresh = await mcpCall({ jsonrpc: "2.0", id: 8, method: "tools/call", params: { name: "tomo_get_focus_stats", arguments: {} } }, rotated.access_token);
  assert.equal(afterRefresh.result.structuredContent.todayMinutes, 25);
});
