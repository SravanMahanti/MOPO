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

  const b2bData = await b2bRes.json().catch(() => ({}));
  const b2cData = await b2cRes.json().catch(() => ({}));

  return {
    b2bToken: b2bData.data?.token || b2bData.token || "",
    b2cToken: b2cData.data?.token || b2cData.token || "",
  };
}

/**
 * Inject JWT token into browser localStorage so the app treats user as logged in.
 */
export async function loginAsB2B(page: Page, token: string) {
  await page.goto("/");
  await page.evaluate((t) => {
    // The auth store persists in localStorage
    const state = {
      state: {
        token: t,
        user: { email: "studio@mopo.com", name: "Test Studio", role: "ROLE_B2B_USER" },
        isAuthenticated: true,
      },
      version: 0,
    };
    localStorage.setItem("auth-storage", JSON.stringify(state));
  }, token);
}

export async function loginAsB2C(page: Page, token: string) {
  await page.goto("/");
  await page.evaluate((t) => {
    const state = {
      state: {
        token: t,
        user: { email: "fan@mopo.com", name: "Test Fan", role: "ROLE_B2C_USER" },
        isAuthenticated: true,
      },
      version: 0,
    };
    localStorage.setItem("auth-storage", JSON.stringify(state));
  }, token);
}
