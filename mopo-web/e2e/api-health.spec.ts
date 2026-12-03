import { test, expect } from "@playwright/test";
import { reportBug, saveReport } from "./helpers/bug-reporter";

const API_BASE = process.env.TEST_API_URL || "http://localhost:8081";

/**
 * API Health Scanner — Tests every backend REST endpoint for basic health.
 * Checks: response status, response time, JSON structure.
 * Reports bugs for any endpoint that fails.
 */

interface Endpoint {
  method: "GET" | "POST" | "PUT" | "DELETE";
  path: string;
  label: string;
  requiresAuth: boolean;
  body?: Record<string, unknown>;
  expectedStatus?: number;
}

// Public endpoints (no auth needed)
const PUBLIC_ENDPOINTS: Endpoint[] = [
  { method: "GET", path: "/api/v1/movies?page=0&size=5", label: "Movie List", requiresAuth: false },
  { method: "GET", path: "/api/v1/movies/autocomplete?q=a", label: "Movie Autocomplete", requiresAuth: false },
  { method: "GET", path: "/api/v1/analytics/movies/search?q=", label: "Movie Search", requiresAuth: false },
];

// B2B endpoints (need auth)
const B2B_ENDPOINTS: Endpoint[] = [
  { method: "GET", path: "/api/v1/analytics/dashboard", label: "Analytics Dashboard", requiresAuth: true },
  { method: "GET", path: "/api/v1/b2b/campaigns", label: "B2B Campaigns List", requiresAuth: true },
  { method: "GET", path: "/api/v1/promotions", label: "Promotions List", requiresAuth: true },
  { method: "GET", path: "/api/v1/studio-bridge/posts/my", label: "Studio Bridge Posts", requiresAuth: true },
  { method: "GET", path: "/api/v1/piracy-protection/authorizations", label: "DMCA Authorizations", requiresAuth: true },
];

// B2C endpoints (need auth)
const B2C_ENDPOINTS: Endpoint[] = [
  { method: "GET", path: "/api/v1/social/favorites", label: "Fan Favorites", requiresAuth: true },
  { method: "GET", path: "/api/v1/social/watchlist", label: "Fan Watchlist", requiresAuth: true },
  { method: "GET", path: "/api/v1/gamification/leaderboard", label: "Leaderboard", requiresAuth: true },
  { method: "GET", path: "/api/v1/notifications", label: "Notifications", requiresAuth: true },
  { method: "GET", path: "/api/v1/community/polls", label: "Community Polls", requiresAuth: true },
  { method: "GET", path: "/api/v1/community/discussions", label: "Discussions", requiresAuth: true },
  { method: "GET", path: "/api/v1/lists/my", label: "My Movie Lists", requiresAuth: true },
  { method: "GET", path: "/api/v1/social/feed", label: "Social Feed", requiresAuth: true },
  { method: "GET", path: "/api/v1/campaigns", label: "B2C Campaigns", requiresAuth: true },
];

async function getToken(email: string, password: string): Promise<string> {
  // Phase 1: login returns HttpOnly cookies, not a Bearer token. Return the
  // raw Cookie header value ("mopo_token=...; mopo_refresh=...") instead.
  try {
    const csrfRes = await fetch(`${API_BASE}/api/v1/auth/csrf`);
    const csrfBody = (await csrfRes.json().catch(() => ({}))) as { data?: { csrfToken?: string } };
    const csrfToken = csrfBody?.data?.csrfToken ?? "";
    const csrfCookie = (csrfRes.headers as Headers & { getSetCookie?: () => string[] }).getSetCookie?.() ?? [];
    const res = await fetch(`${API_BASE}/api/v1/auth/login`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        ...(csrfToken ? { "X-XSRF-TOKEN": csrfToken } : {}),
        ...(csrfCookie.length ? { Cookie: csrfCookie.map((h) => h.split(";")[0].trim()).join("; ") } : {}),
      },
      body: JSON.stringify({ email, password }),
    });
    if (!res.ok) return "";
    const setCookie = (res.headers as Headers & { getSetCookie?: () => string[] }).getSetCookie?.() ?? [];
    return setCookie.map((h) => h.split(";")[0].trim()).filter(Boolean).join("; ");
  } catch {
    return "";
  }
}

/** Demo seeding / DB can lag right after backend start; parallel workers may hit login first. */
async function getTokenWithRetry(email: string, password: string): Promise<string> {
  for (let attempt = 0; attempt < 8; attempt++) {
    const token = await getToken(email, password);
    if (token) return token;
    await new Promise((r) => setTimeout(r, 250 * (attempt + 1)));
  }
  return "";
}

async function testEndpoint(endpoint: Endpoint, token?: string) {
  const url = `${API_BASE}${endpoint.path}`;
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  if (token) headers["Cookie"] = token;

  const start = Date.now();
  try {
    const res = await fetch(url, {
      method: endpoint.method,
      headers,
      body: endpoint.body ? JSON.stringify(endpoint.body) : undefined,
    });
    const elapsed = Date.now() - start;
    const expected = endpoint.expectedStatus || 200;

    if (res.status !== expected) {
      const body = await res.text().catch(() => "");
      reportBug({
        severity: res.status >= 500 ? "CRITICAL" : "HIGH",
        category: "API",
        page: endpoint.path,
        title: `API ${endpoint.label}: HTTP ${res.status} (expected ${expected})`,
        description: `${endpoint.method} ${endpoint.path} returned ${res.status}. Response: ${body.slice(0, 300)}`,
      });
      return false;
    }

    if (elapsed > 5000) {
      reportBug({
        severity: "MEDIUM",
        category: "PERFORMANCE",
        page: endpoint.path,
        title: `API ${endpoint.label}: Slow response (${elapsed}ms)`,
        description: `${endpoint.method} ${endpoint.path} took ${elapsed}ms. Expected < 5000ms.`,
      });
    }

    return true;
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : String(err);
    reportBug({
      severity: "CRITICAL",
      category: "API",
      page: endpoint.path,
      title: `API ${endpoint.label}: Connection failed`,
      description: `${endpoint.method} ${endpoint.path} — ${message}. Is the backend running on ${API_BASE}?`,
    });
    return false;
  }
}

test.describe("API Health Check — Public Endpoints", () => {
  for (const endpoint of PUBLIC_ENDPOINTS) {
    test(`${endpoint.method} ${endpoint.label}`, async () => {
      const passed = await testEndpoint(endpoint);
      expect(passed).toBeTruthy();
    });
  }
});

test.describe("API Health Check — B2B Endpoints", () => {
  let token = "";

  test.beforeAll(async () => {
    token = await getTokenWithRetry("studio@mopo.com", "studio123");
    if (!token) {
      reportBug({
        severity: "CRITICAL",
        category: "AUTH",
        page: "/api/v1/auth/login",
        title: "B2B Login Failed — Cannot authenticate studio user",
        description: "POST /api/v1/auth/login with studio@mopo.com/studio123 failed to return a token. All B2B tests will fail.",
      });
    }
  });

  for (const endpoint of B2B_ENDPOINTS) {
    test(`${endpoint.method} ${endpoint.label}`, async () => {
      test.skip(!token, "Skipped — B2B auth failed");
      const passed = await testEndpoint(endpoint, token);
      expect(passed).toBeTruthy();
    });
  }
});

test.describe("API Health Check — B2C Endpoints", () => {
  let token = "";

  test.beforeAll(async () => {
    token = await getTokenWithRetry("fan@mopo.com", "fan123");
    if (!token) {
      reportBug({
        severity: "CRITICAL",
        category: "AUTH",
        page: "/api/v1/auth/login",
        title: "B2C Login Failed — Cannot authenticate fan user",
        description: "POST /api/v1/auth/login with fan@mopo.com/fan123 failed to return a token. All B2C tests will fail.",
      });
    }
  });

  for (const endpoint of B2C_ENDPOINTS) {
    test(`${endpoint.method} ${endpoint.label}`, async () => {
      test.skip(!token, "Skipped — B2C auth failed");
      const passed = await testEndpoint(endpoint, token);
      expect(passed).toBeTruthy();
    });
  }
});
