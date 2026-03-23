import { test, expect, Page } from "@playwright/test";
import { loginAsB2C, getAuthTokens } from "./helpers/auth";
import { reportBug } from "./helpers/bug-reporter";

/**
 * B2C Page Crawler — Visits every B2C page and checks for:
 * 1. Page loads without crash
 * 2. No JavaScript console errors
 * 3. Key UI elements are visible
 * 4. No error messages visible
 * 5. Page responds within acceptable time
 */

const B2C_PAGES = [
  { path: "/b2c", label: "B2C Home", expectText: ["MOPO", "Discover"] },
  { path: "/b2c/discover", label: "Discover Movies", expectText: ["Discover", "Search", "Movie"] },
  { path: "/b2c/campaigns", label: "Campaigns", expectText: ["Campaign"] },
  { path: "/b2c/community", label: "Community", expectText: ["Community", "Discussion", "Poll"] },
  { path: "/b2c/favorites", label: "Favorites", expectText: ["Favorite"] },
  { path: "/b2c/watchlist", label: "Watchlist", expectText: ["Watchlist", "Watch"] },
  { path: "/b2c/lists", label: "Movie Lists", expectText: ["List"] },
  { path: "/b2c/stats", label: "Watch Stats", expectText: ["Stats", "Watch"] },
  { path: "/b2c/leaderboard", label: "Leaderboard", expectText: ["Leaderboard", "Rank"] },
  { path: "/b2c/rewards", label: "Rewards", expectText: ["Reward"] },
  { path: "/b2c/notifications", label: "Notifications", expectText: ["Notification"] },
  { path: "/b2c/profile", label: "Profile", expectText: ["Profile"] },
  { path: "/b2c/ai/mood-journey", label: "AI Mood Journey", expectText: ["Mood", "Journey"] },
  { path: "/b2c/ai/spoiler-shield", label: "AI Spoiler Shield", expectText: ["Spoiler"] },
  { path: "/b2c/ai/scene-vibes", label: "AI Scene Vibes", expectText: ["Scene", "Vibe"] },
];

const ERROR_PATTERNS = [
  "Failed to fetch",
  "Error loading",
  "Something went wrong",
  "Unhandled Runtime Error",
  "Application error",
  "500 Internal Server Error",
  "Cannot read properties",
  "TypeError",
  "ReferenceError",
];

async function checkPage(page: Page, route: (typeof B2C_PAGES)[0]) {
  const consoleErrors: string[] = [];
  const networkFailures: string[] = [];

  page.on("console", (msg) => {
    if (msg.type() === "error") consoleErrors.push(msg.text());
  });

  page.on("requestfailed", (req) => {
    networkFailures.push(`${req.method()} ${req.url()} — ${req.failure()?.errorText || "unknown"}`);
  });

  const start = Date.now();

  try {
    const response = await page.goto(route.path, { waitUntil: "domcontentloaded", timeout: 15000 });
    const loadTime = Date.now() - start;

    if (response && response.status() >= 400) {
      reportBug({
        severity: response.status() === 404 ? "HIGH" : "CRITICAL",
        category: "NAVIGATION",
        page: route.path,
        title: `${route.label}: HTTP ${response.status()}`,
        description: `Page returned HTTP ${response.status()}.`,
      });
      return;
    }

    await page.waitForTimeout(2000);

    const bodyText = await page.textContent("body").catch(() => "");

    for (const pattern of ERROR_PATTERNS) {
      if (bodyText && bodyText.includes(pattern)) {
        reportBug({
          severity: pattern.includes("500") || pattern.includes("Runtime") ? "CRITICAL" : "HIGH",
          category: "UI",
          page: route.path,
          title: `${route.label}: "${pattern}" visible on page`,
          description: `Error message "${pattern}" found on the page.`,
          consoleErrors: consoleErrors.slice(0, 5),
          networkFailures: networkFailures.slice(0, 5),
        });
      }
    }

    const hasExpectedContent = route.expectText.some((text) => bodyText?.includes(text));
    if (!hasExpectedContent) {
      reportBug({
        severity: "MEDIUM",
        category: "UI",
        page: route.path,
        title: `${route.label}: Expected content missing`,
        description: `None of [${route.expectText.join(", ")}] found on the page.`,
        consoleErrors: consoleErrors.slice(0, 5),
      });
    }

    const significantErrors = consoleErrors.filter(
      (e) => !e.includes("favicon") && !e.includes("manifest") && !e.includes("hydrat")
    );
    if (significantErrors.length > 0) {
      reportBug({
        severity: "MEDIUM",
        category: "UI",
        page: route.path,
        title: `${route.label}: ${significantErrors.length} console error(s)`,
        description: `JavaScript console errors detected.`,
        consoleErrors: significantErrors.slice(0, 5),
      });
    }

    if (loadTime > 8000) {
      reportBug({
        severity: "LOW",
        category: "PERFORMANCE",
        page: route.path,
        title: `${route.label}: Slow page load (${loadTime}ms)`,
        description: `Page took ${loadTime}ms. Target is < 8000ms.`,
      });
    }

    const apiFailures = networkFailures.filter((f) => f.includes("/api/"));
    if (apiFailures.length > 0) {
      reportBug({
        severity: "HIGH",
        category: "API",
        page: route.path,
        title: `${route.label}: ${apiFailures.length} API request(s) failed`,
        description: `API requests failed during page load.`,
        networkFailures: apiFailures.slice(0, 5),
      });
    }
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : String(err);
    reportBug({
      severity: "CRITICAL",
      category: "NAVIGATION",
      page: route.path,
      title: `${route.label}: Page failed to load`,
      description: `Navigation error: ${message}`,
    });
  }
}

test.describe("B2C Page Crawler", () => {
  let b2cToken = "";

  test.beforeAll(async () => {
    try {
      const tokens = await getAuthTokens();
      b2cToken = tokens.b2cToken;
    } catch {
      reportBug({
        severity: "CRITICAL",
        category: "AUTH",
        page: "/api/v1/auth/login",
        title: "Cannot authenticate B2C user — backend may be down",
        description: "Failed to get auth tokens. Is the backend running on port 8081?",
      });
    }
  });

  for (const route of B2C_PAGES) {
    test(`${route.label} (${route.path})`, async ({ page }) => {
      if (b2cToken) {
        await loginAsB2C(page, b2cToken);
      }
      await checkPage(page, route);
    });
  }
});
