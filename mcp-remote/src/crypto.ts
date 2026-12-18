const encoder = new TextEncoder();
const decoder = new TextDecoder();

export type TokenPurpose = "client" | "tx" | "code" | "access" | "refresh";

const PREFIX_BY_PURPOSE: Record<TokenPurpose, string> = {
  client: "tomo_cli_",
  tx: "tomo_tx_",
  code: "tomo_code_",
  access: "tomo_at_",
  refresh: "tomo_rt_"
};

export function toBase64Url(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export function fromBase64Url(str: string): Uint8Array<ArrayBuffer> {
  const padded = str.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (str.length % 4)) % 4);
  const binary = atob(padded);
  const bytes = new Uint8Array(new ArrayBuffer(binary.length));
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

async function deriveAesKey(secret: string): Promise<CryptoKey> {
  if (!secret || secret.length < 16) {
    throw new Error("TOMO_OAUTH_SECRET is not configured or too short.");
  }
  const keyMaterial = await crypto.subtle.digest("SHA-256", encoder.encode(secret));
  return crypto.subtle.importKey("raw", keyMaterial, { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
}

export async function sealToken<T extends Record<string, unknown>>(
  secret: string,
  purpose: TokenPurpose,
  payload: T,
  ttlSeconds?: number
): Promise<string> {
  const key = await deriveAesKey(secret);
  const iv = new Uint8Array(12);
  crypto.getRandomValues(iv);

  const nowSec = Math.floor(Date.now() / 1000);
  const envelope = {
    p: purpose,
    iat: nowSec,
    ...(ttlSeconds !== undefined ? { exp: nowSec + ttlSeconds } : {}),
    d: payload
  };

  const aad = encoder.encode(`tomo-oauth-v1:${purpose}`);
  const plaintext = encoder.encode(JSON.stringify(envelope));
  const ciphertext = new Uint8Array(
    await crypto.subtle.encrypt({ name: "AES-GCM", iv, additionalData: aad }, key, plaintext)
  );

  const combined = new Uint8Array(iv.length + ciphertext.length);
  combined.set(iv, 0);
  combined.set(ciphertext, iv.length);
  return `${PREFIX_BY_PURPOSE[purpose]}${toBase64Url(combined)}`;
}

export async function unsealToken<T extends Record<string, unknown>>(
  secret: string,
  expectedPurpose: TokenPurpose,
  token: string
): Promise<T | null> {
  const prefix = PREFIX_BY_PURPOSE[expectedPurpose];
  if (!token || !token.startsWith(prefix)) return null;

  try {
    const combined = fromBase64Url(token.slice(prefix.length));
    if (combined.length <= 28) return null; // 12-byte IV + 16-byte GCM tag minimum
    const iv = combined.slice(0, 12);
    const ciphertext = combined.slice(12);
    const key = await deriveAesKey(secret);
    const aad = encoder.encode(`tomo-oauth-v1:${expectedPurpose}`);
    const plaintext = await crypto.subtle.decrypt({ name: "AES-GCM", iv, additionalData: aad }, key, ciphertext);
    const parsed = JSON.parse(decoder.decode(plaintext)) as {
      p?: string;
      exp?: number;
      d?: T;
    };
    if (parsed.p !== expectedPurpose || !parsed.d) return null;
    if (typeof parsed.exp === "number" && Math.floor(Date.now() / 1000) > parsed.exp) {
      return null;
    }
    return parsed.d;
  } catch {
    return null;
  }
}

/** Constant-time equality using fixed-size SHA-256 digests so lengths never leak. */
export async function timingSafeStringEqual(a: string, b: string): Promise<boolean> {
  const [hashA, hashB] = await Promise.all([
    crypto.subtle.digest("SHA-256", encoder.encode(a)),
    crypto.subtle.digest("SHA-256", encoder.encode(b))
  ]);
  const viewA = new Uint8Array(hashA);
  const viewB = new Uint8Array(hashB);
  const subtle = crypto.subtle as SubtleCrypto & {
    timingSafeEqual?: (a: ArrayBuffer | ArrayBufferView, b: ArrayBuffer | ArrayBufferView) => boolean;
  };
  if (typeof subtle.timingSafeEqual === "function") {
    return subtle.timingSafeEqual(viewA, viewB);
  }
  let diff = 0;
  for (let i = 0; i < viewA.length; i++) {
    diff |= viewA[i] ^ viewB[i];
  }
  return diff === 0;
}

/** RFC 7636 PKCE S256 check: BASE64URL(SHA256(code_verifier)) === code_challenge. */
export async function verifyPkceS256(codeVerifier: string, expectedChallenge: string): Promise<boolean> {
  if (!codeVerifier || codeVerifier.length < 43 || codeVerifier.length > 128) return false;
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-256", encoder.encode(codeVerifier)));
  const computed = toBase64Url(digest);
  return timingSafeStringEqual(computed, expectedChallenge);
}
