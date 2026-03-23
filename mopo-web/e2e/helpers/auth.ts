import { Page, expect } from "@playwright/test";

const API_BASE = process.env.TEST_API_URL || "http://localhost:8081";

export interface AuthTokens {
  b2bToken: string;
  b2cToken: string;
}

/**
 * Get JWT tokens for B2B and B2C test users by calling the auth API directly.
 * This avoids flaky UI-based login in every test.
 */
export async function getAuthTokens(): Promise<AuthTokens> {
  const [b2bRes, b2cRes] = await Promise.all([
    fetch(`${API_BASE}/api/v1/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: "studio@mopo.com", password: "studio123" }),
    }),
    fetch(`${API_BASE}/api/v1/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: "fan@mopo.com", password: "fan123" }),
    }),
  ]);

  const b2bData = (await b2bRes.json().catch(() => ({}))) as Record<string, unknown>;
  const b2cData = (await b2cRes.json().catch(() => ({}))) as Record<string, unknown>;

  const pick = (d: Record<string, unknown>) => {
    const inner = d.data as Record<string, unknown> | undefined;
    return (
      (inner?.token as string) ||
      (d.token as string) ||
      (inner?.accessToken as string) ||
      ""
    );
  };

  return {
    b2bToken: pick(b2bData),
    b2cToken: pick(b2cData),
  };
}

/**
 * Inject JWT token into browser localStorage so the app treats user as logged in.
 */
const AUTH_STORAGE_KEY = "mopo-auth";

/** Zustand persist shape must match src/stores/auth-store.ts (name: "mopo-auth"). */
function persistedAuthState(token: string, user: Record<string, unknown>) {
  return JSON.stringify({
    state: {
      token,
      user,
      isAuthenticated: true,
    },
    version: 0,
  });
}

export async function loginAsB2B(page: Page, token: string) {
  const value = persistedAuthState(token, {
    id: 1,
    email: "studio@mopo.com",
    name: "Demo Studio",
    role: "B2B_USER",
    companyName: "Mythri Movie Makers",
  });
  await page.addInitScript(
    ({ key, json }: { key: string; json: string }) => {
      localStorage.setItem(key, json);
    },
    { key: AUTH_STORAGE_KEY, json: value }
  );
  await page.goto("/b2b/dashboard", { waitUntil: "domcontentloaded" });
}

export async function loginAsB2C(page: Page, token: string) {
  const value = persistedAuthState(token, {
    id: 2,
    email: "fan@mopo.com",
    name: "Demo Fan",
    role: "B2C_USER",
  });
  await page.addInitScript(
    ({ key, json }: { key: string; json: string }) => {
      localStorage.setItem(key, json);
    },
    { key: AUTH_STORAGE_KEY, json: value }
  );
  await page.goto("/b2c", { waitUntil: "domcontentloaded" });
}
