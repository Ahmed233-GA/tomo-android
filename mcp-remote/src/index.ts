import { sealToken, timingSafeStringEqual, toBase64Url, unsealToken, verifyPkceS256 } from "./crypto";
import { handleMcpPost } from "./mcp";
import { createOAuthStateStore } from "./state";
import { createUserSupabaseStore, refreshSupabaseSession, signInWithSupabase } from "./supabase";
import type { WorkerEnv } from "./types";
import {
  htmlResponse,
  renderConnectedPage,
  renderErrorPage,
  renderLandingPage,
  renderSignInPage
} from "./ui";

const AUTH_TX_TTL_SEC = 10 * 60; // 10 minutes to finish signing in
const AUTH_CODE_TTL_SEC = 5 * 60; // 5 minutes to exchange authorization code
const ACCESS_TOKEN_TTL_SEC = 60 * 60; // 1 hour
const REFRESH_TOKEN_TTL_SEC = 30 * 24 * 60 * 60; // 30 days
const DEFAULT_SCOPES = "tomo:read tomo:write";
const CSRF_COOKIE_NAME = "tomo_oauth_tx";

interface RegisteredClientPayload extends Record<string, unknown> {
  clientName: string;
  redirectUris: string[];
}

interface AuthTransactionPayload extends Record<string, unknown> {
  clientId: string;
  clientName: string;
  redirectUri: string;
  state: string;
  codeChallenge: string;
  scope: string;
  resource: string;
  csrfNonce: string;
}

interface AuthCodePayload extends Record<string, unknown> {
  jti: string;
  uid: string;
  email: string;
  sbAccess: string;
  sbRefresh: string;
  clientId: string;
  redirectUri: string;
  codeChallenge: string;
  scope: string;
  resource: string;
}

interface AccessTokenPayload extends Record<string, unknown> {
  uid: string;
  email: string;
  sbAccess: string;
  sbRefresh: string;
  sid: string;
  clientId: string;
  scope: string;
}

interface RefreshTokenPayload extends Record<string, unknown> {
  uid: string;
  email: string;
  sbRefresh: string;
  sid: string;
  clientId: string;
  scope: string;
}

function randomNonce(bytes = 18): string {
  const buf = new Uint8Array(bytes);
  crypto.getRandomValues(buf);
  return toBase64Url(buf);
}

function parseCookieHeader(cookieHeader: string | null): Record<string, string> {
  const out: Record<string, string> = {};
  if (!cookieHeader) return out;
  for (const part of cookieHeader.split(";")) {
    const eq = part.indexOf("=");
    if (eq <= 0) continue;
    const key = part.slice(0, eq).trim();
    const val = part.slice(eq + 1).trim();
    if (key) out[key] = val;
  }
  return out;
}

function buildCsrfCookie(nonce: string, maxAgeSec: number): string {
  return `${CSRF_COOKIE_NAME}=${nonce}; Path=/authorize; HttpOnly; Secure; SameSite=Lax; Max-Age=${maxAgeSec}`;
}

function corsHeaders(): Record<string, string> {
  return {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
    "Access-Control-Allow-Headers":
      "Authorization, Content-Type, Accept, MCP-Protocol-Version, Mcp-Session-Id",
    "Access-Control-Expose-Headers": "WWW-Authenticate, Mcp-Session-Id, MCP-Protocol-Version"
  };
}

function jsonResponse(data: unknown, status = 200, extraHeaders: Record<string, string> = {}): Response {
  return Response.json(data, {
    status,
    headers: {
      "Cache-Control": "no-store",
      ...corsHeaders(),
      ...extraHeaders
    }
  });
}

function oauthError(error: string, description: string, status = 400): Response {
  return jsonResponse({ error, error_description: description }, status);
}

function isSafeRedirectUri(raw: string): boolean {
  if (!raw || raw.length > 1024) return false;
  let parsed: URL;
  try {
    parsed = new URL(raw);
  } catch {
    return false;
  }
  const proto = parsed.protocol.toLowerCase();
  if (proto === "javascript:" || proto === "data:" || proto === "vbscript:" || proto === "file:") {
    return false;
  }
  if (proto === "https:") return true;
  if (proto === "http:") {
    const host = parsed.hostname.toLowerCase();
    return host === "localhost" || host === "127.0.0.1" || host === "[::1]";
  }
  // Allow native desktop/mobile custom schemes used by AI tools (e.g. cursor://, vscode://, antigravity://, claude://)
  return /^[a-z][a-z0-9+.-]{1,30}:$/.test(proto);
}

function unauthorizedMcpResponse(origin: string, detail?: string): Response {
  const metadataUrl = `${origin}/.well-known/oauth-protected-resource`;
  const wwwAuth = detail
    ? `Bearer realm="tomo-mcp", resource_metadata="${metadataUrl}", scope="${DEFAULT_SCOPES}", error="invalid_token", error_description="${detail.replace(/"/g, "'")}"`
    : `Bearer realm="tomo-mcp", resource_metadata="${metadataUrl}", scope="${DEFAULT_SCOPES}"`;

  return jsonResponse(
    {
      error: "unauthorized",
      error_description: detail || "Sign in to Tomo via OAuth 2.1 to access this MCP endpoint."
    },
    401,
    { "WWW-Authenticate": wwwAuth }
  );
}

async function handleRegister(request: Request, env: WorkerEnv): Promise<Response> {
  let body: Record<string, unknown>;
  try {
    body = (await request.json()) as Record<string, unknown>;
  } catch {
    return oauthError("invalid_client_metadata", "Registration body must be valid JSON.");
  }

  const rawUris = body.redirect_uris;
  if (!Array.isArray(rawUris) || rawUris.length === 0 || rawUris.length > 10) {
    return oauthError("invalid_redirect_uri", '"redirect_uris" must be a non-empty array (max 10 URIs).');
  }

  const redirectUris: string[] = [];
  for (const item of rawUris) {
    if (typeof item !== "string" || !isSafeRedirectUri(item)) {
      return oauthError("invalid_redirect_uri", `Unsupported or unsafe redirect_uri: "${String(item)}".`);
    }
    redirectUris.push(item);
  }

  const clientName =
    typeof body.client_name === "string" && body.client_name.trim().length > 0
      ? body.client_name.trim().slice(0, 80)
      : "AI Assistant";

  const clientId = await sealToken<RegisteredClientPayload>(env.TOMO_OAUTH_SECRET, "client", {
    clientName,
    redirectUris
  });

  return jsonResponse(
    {
      client_id: clientId,
      client_id_issued_at: Math.floor(Date.now() / 1000),
      client_name: clientName,
      redirect_uris: redirectUris,
      grant_types: ["authorization_code", "refresh_token"],
      response_types: ["code"],
      token_endpoint_auth_method: "none"
    },
    201
  );
}

async function handleAuthorizeGet(request: Request, env: WorkerEnv): Promise<Response> {
  const url = new URL(request.url);
  const responseType = url.searchParams.get("response_type") ?? "";
  const clientId = url.searchParams.get("client_id") ?? "";
  const redirectUri = url.searchParams.get("redirect_uri") ?? "";
  const state = url.searchParams.get("state") ?? "";
  const codeChallenge = url.searchParams.get("code_challenge") ?? "";
  const codeChallengeMethod = (url.searchParams.get("code_challenge_method") ?? "S256").toUpperCase();
  const scope = url.searchParams.get("scope") || DEFAULT_SCOPES;
  const resource = url.searchParams.get("resource") ?? "";

  if (responseType !== "code") {
    return htmlResponse(renderErrorPage("Invalid Request", 'Only response_type="code" is supported.'), 400);
  }
  if (!clientId) {
    return htmlResponse(renderErrorPage("Missing Client ID", 'Query parameter "client_id" is required.'), 400);
  }
  if (!redirectUri || !isSafeRedirectUri(redirectUri)) {
    return htmlResponse(
      renderErrorPage("Invalid Redirect URI", "The AI client provided an invalid or unsupported redirect_uri."),
      400
    );
  }
  if (!codeChallenge || codeChallengeMethod !== "S256") {
    return htmlResponse(
      renderErrorPage("PKCE Required", 'OAuth 2.1 requires "code_challenge" with code_challenge_method="S256".'),
      400
    );
  }

  // Strictly enforce registered Dynamic Client Registration (tomo_cli_*) clients to block open redirects.
  if (!clientId.startsWith("tomo_cli_")) {
    return htmlResponse(
      renderErrorPage(
        "Unregistered Client",
        "This AI client is not registered. Register via /register (RFC 7591) before authorizing."
      ),
      400
    );
  }

  const reg = await unsealToken<RegisteredClientPayload>(env.TOMO_OAUTH_SECRET, "client", clientId);
  if (!reg) {
    return htmlResponse(renderErrorPage("Unknown Client", "Client registration token is invalid."), 400);
  }
  if (!reg.redirectUris.includes(redirectUri)) {
    return htmlResponse(
      renderErrorPage("Redirect URI Mismatch", "The redirect_uri does not match this client's registered URIs."),
      400
    );
  }

  const csrfNonce = randomNonce(18);
  const txToken = await sealToken<AuthTransactionPayload>(
    env.TOMO_OAUTH_SECRET,
    "tx",
    {
      clientId,
      clientName: reg.clientName,
      redirectUri,
      state,
      codeChallenge,
      scope,
      resource,
      csrfNonce
    },
    AUTH_TX_TTL_SEC
  );

  const res = htmlResponse(renderSignInPage({ clientName: reg.clientName, txToken }), 200);
  const headers = new Headers(res.headers);
  headers.set("Set-Cookie", buildCsrfCookie(csrfNonce, AUTH_TX_TTL_SEC));
  return new Response(res.body, { status: res.status, headers });
}

async function handleAuthorizePost(request: Request, env: WorkerEnv): Promise<Response> {
  let form: FormData;
  try {
    form = await request.formData();
  } catch {
    return htmlResponse(renderErrorPage("Invalid Form", "Expected form submission."), 400);
  }

  const txToken = String(form.get("tx") ?? "");
  const email = String(form.get("email") ?? "").trim();
  const password = String(form.get("password") ?? "");

  const tx = await unsealToken<AuthTransactionPayload>(env.TOMO_OAUTH_SECRET, "tx", txToken);
  if (!tx) {
    return htmlResponse(
      renderErrorPage("Sign-In Session Expired", "This login form expired. Return to your AI tool and click Connect again."),
      400
    );
  }

  // Enforce CSRF double-submit binding between txToken and HttpOnly; Secure; SameSite=Lax cookie.
  const cookies = parseCookieHeader(request.headers.get("Cookie"));
  const cookieNonce = cookies[CSRF_COOKIE_NAME] ?? "";
  if (!cookieNonce || !tx.csrfNonce || !(await timingSafeStringEqual(cookieNonce, tx.csrfNonce))) {
    return htmlResponse(
      renderErrorPage(
        "Security Check Failed",
        "Sign-in session cookie is missing or mismatched. Return to your AI tool and click Connect again."
      ),
      403
    );
  }

  if (!email || !password) {
    return htmlResponse(
      renderSignInPage({
        clientName: tx.clientName,
        txToken,
        email,
        errorMessage: "Please enter both your Tomo email and password."
      }),
      400
    );
  }

  try {
    const session = await signInWithSupabase(env, email, password, request.signal);
    const code = await sealToken<AuthCodePayload>(
      env.TOMO_OAUTH_SECRET,
      "code",
      {
        jti: randomNonce(16),
        uid: session.userId,
        email: session.email,
        sbAccess: session.accessToken,
        sbRefresh: session.refreshToken,
        clientId: tx.clientId,
        redirectUri: tx.redirectUri,
        codeChallenge: tx.codeChallenge,
        scope: tx.scope,
        resource: tx.resource
      },
      AUTH_CODE_TTL_SEC
    );

    const target = new URL(tx.redirectUri);
    target.searchParams.set("code", code);
    if (tx.state) target.searchParams.set("state", tx.state);

    console.log(JSON.stringify({ event: "oauth_authorized", clientName: tx.clientName }));

    return new Response(null, {
      status: 303,
      headers: {
        Location: target.toString(),
        "Cache-Control": "no-store",
        "Referrer-Policy": "no-referrer",
        "Set-Cookie": buildCsrfCookie("", 0)
      }
    });
  } catch (err) {
    const msg = err instanceof Error ? err.message : "Sign-in failed. Please try again.";
    console.error(JSON.stringify({ event: "oauth_signin_failed", reason: msg.slice(0, 120) }));
    return htmlResponse(
      renderSignInPage({
        clientName: tx.clientName,
        txToken,
        email,
        errorMessage: msg
      }),
      401
    );
  }
}

async function parseTokenRequestParams(request: Request): Promise<Record<string, string>> {
  const ct = (request.headers.get("Content-Type") ?? "").toLowerCase();
  const out: Record<string, string> = {};

  if (ct.includes("application/json")) {
    const body = (await request.json()) as Record<string, unknown>;
    for (const [k, v] of Object.entries(body)) {
      if (typeof v === "string") out[k] = v;
    }
  } else {
    const text = await request.text();
    const params = new URLSearchParams(text);
    params.forEach((v, k) => {
      out[k] = v;
    });
  }

  // Extract client_id from HTTP Basic auth if client used client_secret_basic
  if (!out.client_id) {
    const auth = request.headers.get("Authorization") ?? "";
    if (auth.startsWith("Basic ")) {
      try {
        const decoded = atob(auth.slice(6).trim());
        const colon = decoded.indexOf(":");
        out.client_id = decodeURIComponent(colon >= 0 ? decoded.slice(0, colon) : decoded);
      } catch {
        // Ignore malformed Basic header
      }
    }
  }

  return out;
}

async function handleToken(request: Request, env: WorkerEnv): Promise<Response> {
  let params: Record<string, string>;
  try {
    params = await parseTokenRequestParams(request);
  } catch {
    return oauthError("invalid_request", "Could not parse token request body.");
  }

  const stateStore = createOAuthStateStore(env);
  const grantType = params.grant_type ?? "";

  if (grantType === "authorization_code") {
    const code = params.code ?? "";
    const codeVerifier = params.code_verifier ?? "";
    const redirectUri = params.redirect_uri ?? "";
    const clientId = params.client_id ?? "";

    if (!code || !codeVerifier || !clientId || !redirectUri) {
      return oauthError(
        "invalid_request",
        '"code", "code_verifier", "client_id", and "redirect_uri" are all required.'
      );
    }

    const payload = await unsealToken<AuthCodePayload>(env.TOMO_OAUTH_SECRET, "code", code);
    if (!payload) {
      return oauthError("invalid_grant", "Authorization code is invalid or expired.");
    }

    if (clientId !== payload.clientId) {
      return oauthError("invalid_grant", "client_id does not match authorization code.");
    }
    if (redirectUri !== payload.redirectUri) {
      return oauthError("invalid_grant", "redirect_uri does not match authorization code.");
    }

    const pkceOk = await verifyPkceS256(codeVerifier, payload.codeChallenge);
    if (!pkceOk) {
      return oauthError("invalid_grant", "PKCE code_verifier verification failed.");
    }

    // Enforce single-use authorization codes via jti replay store (KV or in-memory fallback).
    const firstUse = await stateStore.consumeAuthCodeOnce(payload.jti, AUTH_CODE_TTL_SEC + 60);
    if (!firstUse) {
      return oauthError("invalid_grant", "Authorization code has already been used.");
    }

    const sid = randomNonce(18);
    await stateStore.putSessionRefresh(
      sid,
      {
        uid: payload.uid,
        email: payload.email,
        sbRefresh: payload.sbRefresh,
        clientId: payload.clientId
      },
      REFRESH_TOKEN_TTL_SEC
    );

    // When persistent KV is bound, never embed sbRefresh inside access/refresh tokens.
    const embedRefresh = stateStore.isPersistentKv ? "" : payload.sbRefresh;

    const [accessToken, refreshToken] = await Promise.all([
      sealToken<AccessTokenPayload>(
        env.TOMO_OAUTH_SECRET,
        "access",
        {
          uid: payload.uid,
          email: payload.email,
          sbAccess: payload.sbAccess,
          sbRefresh: embedRefresh,
          sid,
          clientId: payload.clientId,
          scope: payload.scope
        },
        ACCESS_TOKEN_TTL_SEC
      ),
      sealToken<RefreshTokenPayload>(
        env.TOMO_OAUTH_SECRET,
        "refresh",
        {
          uid: payload.uid,
          email: payload.email,
          sbRefresh: embedRefresh,
          sid,
          clientId: payload.clientId,
          scope: payload.scope
        },
        REFRESH_TOKEN_TTL_SEC
      )
    ]);

    return jsonResponse({
      access_token: accessToken,
      token_type: "Bearer",
      expires_in: ACCESS_TOKEN_TTL_SEC,
      refresh_token: refreshToken,
      scope: payload.scope
    });
  }

  if (grantType === "refresh_token") {
    const rawRefresh = params.refresh_token ?? "";
    const clientId = params.client_id ?? "";
    if (!rawRefresh || !clientId) {
      return oauthError("invalid_request", '"refresh_token" and "client_id" are required.');
    }

    const payload = await unsealToken<RefreshTokenPayload>(env.TOMO_OAUTH_SECRET, "refresh", rawRefresh);
    if (!payload) {
      return oauthError("invalid_grant", "Refresh token is invalid or expired.");
    }
    if (clientId !== payload.clientId) {
      return oauthError("invalid_grant", "client_id does not match refresh token.");
    }

    const storedSession = payload.sid ? await stateStore.getSessionRefresh(payload.sid) : null;
    const activeSbRefresh = storedSession?.sbRefresh || payload.sbRefresh;
    if (!activeSbRefresh) {
      return oauthError("invalid_grant", "Refresh session expired. Please reconnect and sign in again.");
    }

    try {
      const refreshed = await refreshSupabaseSession(env, activeSbRefresh, request.signal);
      const nextSid = payload.sid || randomNonce(18);
      await stateStore.putSessionRefresh(
        nextSid,
        {
          uid: refreshed.userId,
          email: refreshed.email || payload.email,
          sbRefresh: refreshed.refreshToken,
          clientId: payload.clientId
        },
        REFRESH_TOKEN_TTL_SEC
      );

      const embedRefresh = stateStore.isPersistentKv ? "" : refreshed.refreshToken;
      const [accessToken, nextRefresh] = await Promise.all([
        sealToken<AccessTokenPayload>(
          env.TOMO_OAUTH_SECRET,
          "access",
          {
            uid: refreshed.userId,
            email: refreshed.email || payload.email,
            sbAccess: refreshed.accessToken,
            sbRefresh: embedRefresh,
            sid: nextSid,
            clientId: payload.clientId,
            scope: payload.scope
          },
          ACCESS_TOKEN_TTL_SEC
        ),
        sealToken<RefreshTokenPayload>(
          env.TOMO_OAUTH_SECRET,
          "refresh",
          {
            uid: refreshed.userId,
            email: refreshed.email || payload.email,
            sbRefresh: embedRefresh,
            sid: nextSid,
            clientId: payload.clientId,
            scope: payload.scope
          },
          REFRESH_TOKEN_TTL_SEC
        )
      ]);

      return jsonResponse({
        access_token: accessToken,
        token_type: "Bearer",
        expires_in: ACCESS_TOKEN_TTL_SEC,
        refresh_token: nextRefresh,
        scope: payload.scope
      });
    } catch (err) {
      const msg = err instanceof Error ? err.message : "Could not refresh session.";
      return oauthError("invalid_grant", msg);
    }
  }

  return oauthError("unsupported_grant_type", `Unsupported grant_type "${grantType}".`);
}

async function authenticateMcpRequest(
  request: Request,
  env: WorkerEnv
): Promise<AccessTokenPayload | null> {
  const auth = request.headers.get("Authorization") ?? "";
  if (!auth.startsWith("Bearer ")) return null;
  const token = auth.slice(7).trim();
  if (!token) return null;
  return unsealToken<AccessTokenPayload>(env.TOMO_OAUTH_SECRET, "access", token);
}

export default {
  async fetch(request: Request, env: WorkerEnv): Promise<Response> {
    const url = new URL(request.url);
    const origin = url.origin;
    const path = url.pathname;
    const method = request.method.toUpperCase();

    if (method === "OPTIONS") {
      return new Response(null, { status: 204, headers: corsHeaders() });
    }

    try {
      // Landing & Health
      if (method === "GET" && path === "/") {
        return htmlResponse(renderLandingPage(origin), 200);
      }
      if (method === "GET" && path === "/health") {
        return jsonResponse({ status: "ok", service: "tomo-mcp-remote", version: "1.2.0" });
      }
      if (method === "GET" && path === "/connected") {
        return htmlResponse(renderConnectedPage("your Tomo account"), 200);
      }

      // RFC 9728 Protected Resource Metadata
      if (
        method === "GET" &&
        (path === "/.well-known/oauth-protected-resource" ||
          path === "/.well-known/oauth-protected-resource/mcp")
      ) {
        return jsonResponse({
          resource: `${origin}/mcp`,
          authorization_servers: [origin],
          scopes_supported: ["tomo:read", "tomo:write"],
          bearer_methods_supported: ["header"],
          resource_name: "Tomo — Habits & Calendar MCP"
        });
      }

      // RFC 8414 Authorization Server Metadata (strictly DCR clients only)
      if (
        method === "GET" &&
        (path === "/.well-known/oauth-authorization-server" ||
          path === "/.well-known/openid-configuration")
      ) {
        return jsonResponse({
          issuer: origin,
          authorization_endpoint: `${origin}/authorize`,
          token_endpoint: `${origin}/token`,
          registration_endpoint: `${origin}/register`,
          response_types_supported: ["code"],
          response_modes_supported: ["query"],
          grant_types_supported: ["authorization_code", "refresh_token"],
          token_endpoint_auth_methods_supported: ["none", "client_secret_post", "client_secret_basic"],
          code_challenge_methods_supported: ["S256"],
          scopes_supported: ["tomo:read", "tomo:write"]
        });
      }

      // RFC 7591 Dynamic Client Registration
      if (method === "POST" && path === "/register") {
        return await handleRegister(request, env);
      }

      // OAuth 2.1 Authorization (Browser Sign-In)
      if (path === "/authorize") {
        if (method === "GET") return await handleAuthorizeGet(request, env);
        if (method === "POST") return await handleAuthorizePost(request, env);
        return jsonResponse({ error: "method_not_allowed" }, 405);
      }

      // OAuth 2.1 Token Endpoint
      if (method === "POST" && path === "/token") {
        return await handleToken(request, env);
      }

      // Streamable HTTP MCP Endpoint
      if (path === "/mcp" || path === "/mcp/") {
        if (method === "DELETE") {
          return new Response(null, { status: 204, headers: corsHeaders() });
        }

        const authPayload = await authenticateMcpRequest(request, env);
        if (!authPayload) {
          return unauthorizedMcpResponse(origin);
        }

        if (method === "GET") {
          return new Response("Stateless Streamable HTTP MCP endpoint. Use POST for JSON-RPC requests.", {
            status: 405,
            headers: { ...corsHeaders(), Allow: "POST, DELETE, OPTIONS" }
          });
        }

        if (method === "POST") {
          const stateStore = createOAuthStateStore(env);
          const store = createUserSupabaseStore(
            env,
            {
              userId: authPayload.uid,
              email: authPayload.email,
              accessToken: authPayload.sbAccess,
              refreshToken: authPayload.sbRefresh
            },
            {
              loadRefreshToken: async () => {
                if (!authPayload.sid) return authPayload.sbRefresh;
                const saved = await stateStore.getSessionRefresh(authPayload.sid);
                return saved?.sbRefresh ?? authPayload.sbRefresh;
              },
              onSessionRefreshed: async (nextSession) => {
                if (!authPayload.sid) return;
                await stateStore.putSessionRefresh(
                  authPayload.sid,
                  {
                    uid: nextSession.userId,
                    email: nextSession.email || authPayload.email,
                    sbRefresh: nextSession.refreshToken,
                    clientId: authPayload.clientId
                  },
                  REFRESH_TOKEN_TTL_SEC
                );
              }
            }
          );
          return await handleMcpPost(request, store, corsHeaders());
        }

        return jsonResponse({ error: "method_not_allowed" }, 405);
      }

      return jsonResponse({ error: "not_found", path }, 404);
    } catch (error) {
      const message = error instanceof Error ? error.message : "Unknown error";
      console.error(JSON.stringify({ event: "unhandled_error", path, method, error: message }));
      return jsonResponse({ error: "internal_server_error" }, 500);
    }
  }
} satisfies ExportedHandler<WorkerEnv>;
