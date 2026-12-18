function escapeHtml(value: string): string {
  return value
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

const TOMO_ICON_SVG = `<svg width="48" height="48" viewBox="0 0 64 64" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
  <rect width="64" height="64" rx="16" fill="#141413"/>
  <circle cx="32" cy="32" r="19" stroke="#363532" stroke-width="3.5"/>
  <path d="M32 13 A19 19 0 0 1 51 32" stroke="#C84B31" stroke-width="3.75" stroke-linecap="round"/>
  <path d="M23.5 32.5 L29.5 38.5 L41.5 25.5" stroke="#FAF9F6" stroke-width="3.75" stroke-linecap="round" stroke-linejoin="round"/>
</svg>`;

const BASE_CSS = `:root{--paper:#FAF9F6;--surface:#FFFFFF;--ink:#141413;--muted:#6E6A63;--border:#E7E5E0;--accent:#C84B31;--error-bg:#FDF2F0;--error-border:#F2C6BD;--error-ink:#9E2E19;--ok-bg:#F3F6F1;--ok-border:#CBD8C5;--ok-ink:#294D22}*{box-sizing:border-box}html,body{margin:0;padding:0;min-height:100%;background:var(--paper);color:var(--ink);font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Inter,Roboto,Helvetica,Arial,sans-serif;-webkit-font-smoothing:antialiased}body{display:flex;align-items:center;justify-content:center;padding:24px 16px}.card{width:100%;max-width:420px;background:var(--surface);border:1px solid var(--border);border-radius:20px;padding:32px 28px;box-shadow:0 10px 30px rgba(20,20,19,.04)}.brand{display:flex;align-items:center;gap:14px;margin-bottom:20px}.brand-title{margin:0;font-size:20px;font-weight:700;letter-spacing:-.02em;line-height:1.2}.brand-sub{margin:3px 0 0;font-size:13px;color:var(--muted)}.client-pill{display:inline-flex;align-items:center;gap:8px;padding:7px 12px;border-radius:999px;border:1px solid var(--border);background:var(--paper);font-size:12.5px;color:var(--ink);margin-bottom:18px}.dot{width:7px;height:7px;border-radius:50%;background:var(--accent);flex-shrink:0}.scope-box{border:1px solid var(--border);border-radius:12px;padding:12px 14px;background:var(--paper);margin-bottom:20px;font-size:13px;color:var(--muted);line-height:1.5}.scope-box strong{display:block;color:var(--ink);font-size:12px;text-transform:uppercase;letter-spacing:.06em;margin-bottom:4px}.alert{border-radius:12px;padding:12px 14px;font-size:13px;line-height:1.45;margin-bottom:16px}.alert-error{background:var(--error-bg);border:1px solid var(--error-border);color:var(--error-ink)}.alert-ok{background:var(--ok-bg);border:1px solid var(--ok-border);color:var(--ok-ink)}label{display:block;font-size:12.5px;font-weight:600;color:var(--ink);margin-bottom:6px}input[type="email"],input[type="password"],input[type="text"]{width:100%;height:44px;padding:0 13px;border-radius:10px;border:1px solid var(--border);background:var(--paper);color:var(--ink);font-size:14.5px;outline:none;transition:border-color .15s ease,background .15s ease}input:focus{border-color:var(--ink);background:var(--surface)}.field{margin-bottom:14px}.btn{width:100%;height:46px;border:0;border-radius:12px;background:var(--ink);color:var(--paper);font-size:14.5px;font-weight:600;cursor:pointer;margin-top:6px;transition:opacity .15s ease}.btn:hover{opacity:.9}.hint{margin:16px 0 0;font-size:12px;color:var(--muted);line-height:1.5;text-align:center}.url-box{width:100%;padding:11px 12px;border-radius:10px;border:1px solid var(--border);background:var(--paper);font-family:ui-monospace,SFMono-Regular,Menlo,Consolas,monospace;font-size:12.5px;color:var(--ink);margin:8px 0 16px;word-break:break-all}ol{margin:0;padding-left:18px;font-size:13.5px;color:var(--muted);line-height:1.65}ol li strong{color:var(--ink)}.footer-link{display:block;margin-top:18px;text-align:center;font-size:12.5px;color:var(--muted);text-decoration:none}.footer-link:hover{color:var(--ink);text-decoration:underline}`;

function htmlShell(title: string, body: string): string {
  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>${escapeHtml(title)}</title>
  <style>${BASE_CSS}</style>
</head>
<body>
  <main class="card">
    ${body}
  </main>
</body>
</html>`;
}

export function htmlResponse(html: string, status = 200): Response {
  return new Response(html, {
    status,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
      "X-Frame-Options": "DENY",
      "Referrer-Policy": "no-referrer",
      "Content-Security-Policy":
        "default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'"
    }
  });
}

export function renderSignInPage(params: {
  clientName: string;
  txToken: string;
  email?: string;
  errorMessage?: string;
}): string {
  const errHtml = params.errorMessage
    ? `<div class="alert alert-error" role="alert">${escapeHtml(params.errorMessage)}</div>`
    : "";

  return htmlShell(
    "Sign in to Tomo",
    `
    <div class="brand">
      ${TOMO_ICON_SVG}
      <div>
        <h1 class="brand-title">Sign in to Tomo</h1>
        <p class="brand-sub">Habits, Check-ins &amp; Focus Sessions</p>
      </div>
    </div>

    <div class="client-pill">
      <span class="dot"></span>
      <span>Connecting to <strong>${escapeHtml(params.clientName)}</strong></span>
    </div>

    <div class="scope-box">
      <strong>Permissions requested</strong>
      Read your habits &amp; EWMA strength, create or update habits, log daily check-ins, and record focus sessions.
    </div>

    ${errHtml}

    <form method="POST" action="/authorize" autocomplete="on">
      <input type="hidden" name="tx" value="${escapeHtml(params.txToken)}" />
      <div class="field">
        <label for="email">Tomo Email</label>
        <input id="email" name="email" type="email" required autocomplete="email" placeholder="you@example.com" value="${escapeHtml(params.email ?? "")}" />
      </div>
      <div class="field">
        <label for="password">Password</label>
        <input id="password" name="password" type="password" required autocomplete="current-password" placeholder="Your Tomo Cloud Sync password" />
      </div>
      <button class="btn" type="submit">Sign in &amp; Authorize</button>
    </form>

    <p class="hint">
      Use the same email and password from <strong>Tomo Android → Settings → Cloud Sync</strong>.
      Your password is sent directly to Supabase Auth and is never stored.
    </p>
    `
  );
}

export function renderLandingPage(origin: string): string {
  const mcpUrl = `${origin}/mcp`;
  return htmlShell(
    "Tomo Remote MCP",
    `
    <div class="brand">
      ${TOMO_ICON_SVG}
      <div>
        <h1 class="brand-title">Tomo Remote MCP</h1>
        <p class="brand-sub">1-Link OAuth 2.1 Server for AI Assistants</p>
      </div>
    </div>

    <div class="alert alert-ok">
      Server is live and ready. Paste the URL below into Antigravity, Claude, ChatGPT, or Cursor.
    </div>

    <label for="mcp-url">Remote MCP Server URL</label>
    <input id="mcp-url" class="url-box" type="text" readonly value="${escapeHtml(mcpUrl)}" />

    <ol>
      <li>Paste <strong>${escapeHtml(mcpUrl)}</strong> into your AI tool's Remote MCP settings.</li>
      <li>Your browser opens the <strong>Tomo Sign-In</strong> page automatically.</li>
      <li>Sign in with your <strong>Tomo Cloud Sync</strong> email &amp; password, then return to your AI tool.</li>
    </ol>

    <a class="footer-link" href="https://github.com/Ahmed233-GA/tomo-android" rel="noopener noreferrer">
      Tomo for Android on GitHub →
    </a>
    `
  );
}

export function renderConnectedPage(email: string): string {
  return htmlShell(
    "Connected to Tomo",
    `
    <div class="brand">
      ${TOMO_ICON_SVG}
      <div>
        <h1 class="brand-title">Connected to Tomo</h1>
        <p class="brand-sub">Signed in as ${escapeHtml(email)}</p>
      </div>
    </div>

    <div class="alert alert-ok">
      All set! You can close this browser tab and return to your AI tool now.
    </div>
    `
  );
}

export function renderErrorPage(title: string, detail: string): string {
  return htmlShell(
    title,
    `
    <div class="brand">
      ${TOMO_ICON_SVG}
      <div>
        <h1 class="brand-title">${escapeHtml(title)}</h1>
        <p class="brand-sub">Tomo OAuth 2.1</p>
      </div>
    </div>

    <div class="alert alert-error" role="alert">${escapeHtml(detail)}</div>

    <p class="hint">Return to your AI tool and restart the Tomo connection.</p>
    `
  );
}
