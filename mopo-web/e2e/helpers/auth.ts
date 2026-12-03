import { Page, expect } from "@playwright/test";

const API_BASE = process.env.TEST_API_URL || "http://localhost:8081";

/**
 * Phase 1: auth is HttpOnly cookies, not Bearer tokens or localStorage.
 * There is no token string to pass around any more — the "tokens" below are
 * raw `Cookie` header values ("mopo_token=...; mopo_refresh=...") captured
 * from the login response. Specs only check them for truthiness and pass them
 * to loginAsB2B/loginAsB2C, which install them as browser cookies.
 *
 * NOTE: the demo users (studio@mopo.com / fan@mopo.com) were removed in
 * Phase 0 — these helpers return "" until seeded test users exist again.
 * Unverified: Playwright cannot run in this VM, so this helper has not been
 * exercised against a live backend.
 */
export interface AuthTokens {
  b2bToken: string;
  b2cToken: string;
}

function setCookieHeaders(res: Response): string[] {
  const getSetCookie = (res.headers as Headers & { getSetCookie?: () => string[] }).getSetCookie;
  if (typeof getSetCookie === "function") return getSetCookie.call(res.headers);
  const single = res.headers.get("set-cookie");
  return single ? [single] : [];
}

function cookieHeaderValue(setCookie: string[]): string {
  return setCookie.map((h) => h.split(";")[0].trim()).filter(Boolean).join("; ");
}

/** Log in via the API (CSRF token first, then login) and return the auth cookies. */
async function loginCookies(email: string, password: string): Promise<string> {
  const csrfRes = await fetch(`${API_BASE}/api/v1/auth/csrf`, { credentials: "include" });
  const csrfSetCookie = setCookieHeaders(csrfRes);
  const csrfBody = (await csrfRes.json().catch(() => ({}))) as { data?: { csrfToken?: string } };
  const csrfToken = csrfBody?.data?.csrfToken ?? "";

  const loginRes = await fetch(`${API_BASE}/api/v1/auth/login`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      ...(csrfToken ? { "X-XSRF-TOKEN": csrfToken } : {}),
      ...(csrfSetCookie.length ? { Cookie: cookieHeaderValue(csrfSetCookie) } : {}),
    },
    body: JSON.stringify({ email, password }),
  });
  if (!loginRes.ok) return "";
  return cookieHeaderValue(setCookieHeaders(loginRes));
}

/**
 * Get auth cookies for B2B and B2C test users by calling the auth API directly.
 * This avoids flaky UI-based login in every test.
 */
export async function getAuthTokens(): Promise<AuthTokens> {
  const [b2bToken, b2cToken] = await Promise.all([
    loginCookies("studio@mopo.com", "studio123"),
    loginCookies("fan@mopo.com", "fan123"),
  ]);
  return { b2bToken, b2cToken };
}

/** Install auth cookies (a raw `Cookie` header value) into the browser context. */
async function installAuthCookies(page: Page, cookieHeader: string) {
  const origin = process.env.TEST_BASE_URL || "http://localhost:3000";
  const { protocol, hostname } = new URL(origin);
  const cookies = cookieHeader
    .split(";")
    .map((part) => part.trim())
    .filter(Boolean)
    .map((part) => {
      const eq = part.indexOf("=");
      return { name: part.slice(0, eq), value: part.slice(eq + 1) };
    })
    .filter((c) => c.name === "mopo_token" || c.name === "mopo_refresh");
  await page.context().addCookies(
    cookies.map((c) => ({
      name: c.name,
      value: c.value,
      domain: hostname,
      path: c.name === "mopo_refresh" ? "/api/v1/auth" : "/",
      secure: protocol === "https:",
      httpOnly: true,
      sameSite: "Lax" as const,
    }))
  );
}

export async function loginAsB2B(page: Page, cookieHeader: string) {
  await installAuthCookies(page, cookieHeader);
  await page.goto("/b2b/dashboard", { waitUntil: "domcontentloaded" });
}

export async function loginAsB2C(page: Page, cookieHeader: string) {
  await installAuthCookies(page, cookieHeader);
  await page.goto("/b2c", { waitUntil: "domcontentloaded" });
}
