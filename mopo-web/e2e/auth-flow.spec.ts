import { test, expect } from "@playwright/test";
import { reportBug } from "./helpers/bug-reporter";

/**
 * Authentication Flow Tests — Tests login, registration, and redirect behavior.
 */

const API_BASE = process.env.TEST_API_URL || "http://localhost:8081";

test.describe("Authentication Flows", () => {
  test("Login page loads correctly", async ({ page }) => {
    const res = await page.goto("/auth/login", { waitUntil: "domcontentloaded" });
    if (!res || res.status() >= 400) {
      reportBug({
        severity: "CRITICAL",
        category: "AUTH",
        page: "/auth/login",
        title: "Login page returns HTTP error",
        description: `Login page returned ${res?.status() || "no response"}`,
      });
    }
    const body = await page.textContent("body").catch(() => "");
    if (!body?.includes("Login") && !body?.includes("Sign in") && !body?.includes("login")) {
      reportBug({
        severity: "HIGH",
        category: "AUTH",
        page: "/auth/login",
        title: "Login page missing login form",
        description: "The login page doesn't contain expected login text/form elements.",
      });
    }
  });

  test("Register page loads correctly", async ({ page }) => {
    const res = await page.goto("/auth/register", { waitUntil: "domcontentloaded" });
    if (!res || res.status() >= 400) {
      reportBug({
        severity: "CRITICAL",
        category: "AUTH",
        page: "/auth/register",
        title: "Register page returns HTTP error",
        description: `Register page returned ${res?.status() || "no response"}`,
      });
    }
    const body = await page.textContent("body").catch(() => "");
    if (!body?.includes("Register") && !body?.includes("Sign up") && !body?.includes("Create")) {
      reportBug({
        severity: "HIGH",
        category: "AUTH",
        page: "/auth/register",
        title: "Register page missing registration form",
        description: "The register page doesn't contain expected registration form elements.",
      });
    }
  });

  test("B2B login API returns valid token", async () => {
    try {
      const res = await fetch(`${API_BASE}/api/v1/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: "studio@mopo.com", password: "studio123" }),
      });

      const raw = await res.text().catch(() => "");
      if (res.status !== 200) {
        reportBug({
          severity: "CRITICAL",
          category: "AUTH",
          page: "/api/v1/auth/login",
          title: `B2B login returns ${res.status}`,
          description: `Login with studio@mopo.com failed. Response: ${raw.slice(0, 200)}`,
        });
      }
      expect(res.status, "B2B login must return 200 — seed demo users (studio@mopo.com / studio123)").toBe(200);

      const data = JSON.parse(raw || "{}");
      const token = data.data?.token || data.token;
      if (!token) {
        reportBug({
          severity: "CRITICAL",
          category: "AUTH",
          page: "/api/v1/auth/login",
          title: "B2B login returns no token",
          description: `Login succeeded (200) but no token in response: ${JSON.stringify(data).slice(0, 300)}`,
        });
      }
      expect(token).toBeTruthy();
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : String(err);
      reportBug({
        severity: "CRITICAL",
        category: "AUTH",
        page: "/api/v1/auth/login",
        title: "B2B login API unreachable",
        description: `Cannot connect to ${API_BASE}: ${message}`,
      });
    }
  });

  test("B2C login API returns valid token", async () => {
    try {
      const res = await fetch(`${API_BASE}/api/v1/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: "fan@mopo.com", password: "fan123" }),
      });

      const raw = await res.text().catch(() => "");
      if (res.status !== 200) {
        reportBug({
          severity: "CRITICAL",
          category: "AUTH",
          page: "/api/v1/auth/login",
          title: `B2C login returns ${res.status}`,
          description: `Login with fan@mopo.com failed. Response: ${raw.slice(0, 200)}`,
        });
      }
      expect(res.status, "B2C login must return 200 — seed demo users (fan@mopo.com / fan123)").toBe(200);

      const data = JSON.parse(raw || "{}");
      const token = data.data?.token || data.token;
      expect(token).toBeTruthy();
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : String(err);
      reportBug({
        severity: "CRITICAL",
        category: "AUTH",
        page: "/api/v1/auth/login",
        title: "B2C login API unreachable",
        description: `Cannot connect to ${API_BASE}: ${message}`,
      });
    }
  });

  test("Unauthenticated access to B2B redirects to login", async ({ page }) => {
    // Clear all storage first
    await page.goto("/");
    await page.evaluate(() => localStorage.clear());

    await page.goto("/b2b/dashboard", { waitUntil: "domcontentloaded" });
    await page.waitForTimeout(2000);

    const url = page.url();
    // Should redirect to login or show login prompt
    const body = await page.textContent("body").catch(() => "");
    const isOnLogin = url.includes("login") || (body?.includes("Login") || body?.includes("Sign in"));
    const isOnDashboard = body?.includes("Dashboard") || body?.includes("Mission Control");

    // If somehow on dashboard without auth, that's a security bug
    if (isOnDashboard && !isOnLogin) {
      reportBug({
        severity: "CRITICAL",
        category: "AUTH",
        page: "/b2b/dashboard",
        title: "B2B dashboard accessible without authentication",
        description: "Navigating to /b2b/dashboard without a token shows the dashboard instead of redirecting to login.",
      });
    }
  });
});
