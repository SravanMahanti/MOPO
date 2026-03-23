import { test, expect, Page } from "@playwright/test";
import { loginAsB2B, getAuthTokens } from "./helpers/auth";
import { reportBug } from "./helpers/bug-reporter";

/**
 * B2B Page Crawler — Visits every B2B page and checks for:
 * 1. Page loads without crash (no error boundaries)
 * 2. No JavaScript console errors
 * 3. Key UI elements are visible
 * 4. No "Failed to fetch" or error messages visible
 * 5. Page responds within acceptable time
 */

const B2B_PAGES = [
  { path: "/b2b/dashboard", label: "Mission Control Dashboard", expectText: ["Dashboard", "MOPO"] },
  { path: "/b2b/piracy-protection", label: "Piracy Protection Center", expectText: ["Protection", "Piracy"] },
  { path: "/b2b/piracy-protection/scan", label: "Scan & Takedown", expectText: ["Scan", "Takedown"] },
  { path: "/b2b/piracy-protection/takedowns", label: "Takedown History", expectText: ["Takedown", "History"] },
  { path: "/b2b/piracy-protection/monitoring", label: "Piracy Monitoring", expectText: ["Monitor"] },
  { path: "/b2b/piracy-protection/authorize", label: "DMCA Authorization", expectText: ["Authoriz"] },
  { path: "/b2b/ai/health-score", label: "Film Health Score", expectText: ["Health Score", "Select"] },
  { path: "/b2b/ai/box-office", label: "Box Office Prediction", expectText: ["Box Office"] },
  { path: "/b2b/ai/audience-dna", label: "Audience DNA", expectText: ["Audience"] },
  { path: "/b2b/ai/release-timing", label: "Release Timing", expectText: ["Release", "Timing"] },
  { path: "/b2b/ai/rights-clearance", label: "Rights Clearance", expectText: ["Rights", "Clearance"] },
  { path: "/b2b/ai/piracy-shield", label: "Piracy Shield", expectText: ["Piracy", "Shield"] },
  { path: "/b2b/ai/marketing-brief", label: "Marketing Brief", expectText: ["Marketing"] },
  { path: "/b2b/valuation", label: "Valuation", expectText: ["Valuation"] },
  { path: "/b2b/supercuts", label: "Smart Clips", expectText: ["Smart Clip", "Supercut", "Clip"] },
  { path: "/b2b/campaigns", label: "Campaigns", expectText: ["Campaign"] },
  { path: "/b2b/promotions", label: "Promotions", expectText: ["Promotion"] },
  { path: "/b2b/studio-bridge", label: "Studio Bridge", expectText: ["Studio Bridge", "Bridge"] },
  { path: "/b2b/analytics", label: "Analytics Overview", expectText: ["Analytics"] },
  { path: "/b2b/analytics/box-office", label: "Box Office Data", expectText: ["Box Office"] },
  { path: "/b2b/analytics/movie-talk", label: "Movie Talk", expectText: ["Movie Talk", "Sentiment"] },
  { path: "/b2b/analytics/movies", label: "Movie Search", expectText: ["Movie", "Search"] },
  { path: "/b2b/analytics/piracy", label: "Piracy Detection", expectText: ["Piracy"] },
  { path: "/b2b/billing", label: "Billing", expectText: ["Billing", "Plan", "Subscription"] },
];

const ERROR_PATTERNS = [
  "Failed to fetch",
  "Analysis failed",
  "Error loading",
  "Something went wrong",
  "Unhandled Runtime Error",
  "Application error",
  "500 Internal Server Error",
  "Cannot read properties",
  "TypeError",
  "ReferenceError",
];

async function checkPage(page: Page, route: (typeof B2B_PAGES)[0]) {
  const consoleErrors: string[] = [];
  const networkFailures: string[] = [];

  // Capture console errors
  page.on("console", (msg) => {
    if (msg.type() === "error") {
      consoleErrors.push(msg.text());
    }
  });

  // Capture failed network requests
  page.on("requestfailed", (req) => {
    networkFailures.push(`${req.method()} ${req.url()} — ${req.failure()?.errorText || "unknown"}`);
  });

  const start = Date.now();

  try {
    const response = await page.goto(route.path, { waitUntil: "domcontentloaded", timeout: 15000 });
    const loadTime = Date.now() - start;

    // Check HTTP status
    if (response && response.status() >= 400) {
      reportBug({
        severity: response.status() === 404 ? "HIGH" : "CRITICAL",
        category: "NAVIGATION",
        page: route.path,
        title: `${route.label}: HTTP ${response.status()}`,
        description: `Page returned HTTP ${response.status()}. The route may not exist or the server returned an error.`,
      });
      return;
    }

    // Wait for content to render
    await page.waitForTimeout(2000);

    // Check for error messages in the page
    const bodyText = await page.textContent("body").catch(() => "");
    for (const pattern of ERROR_PATTERNS) {
      if (bodyText && bodyText.includes(pattern)) {
        reportBug({
          severity: pattern.includes("500") || pattern.includes("Runtime") ? "CRITICAL" : "HIGH",
          category: "UI",
          page: route.path,
          title: `${route.label}: "${pattern}" visible on page`,
          description: `The page displays an error message containing "${pattern}". This indicates a broken feature or failed API call.`,
          consoleErrors: consoleErrors.slice(0, 5),
          networkFailures: networkFailures.slice(0, 5),
        });
      }
    }

    // Check expected text is present (at least one match)
    const hasExpectedContent = route.expectText.some((text) => bodyText?.includes(text));
    if (!hasExpectedContent) {
      reportBug({
        severity: "MEDIUM",
        category: "UI",
        page: route.path,
        title: `${route.label}: Expected content missing`,
        description: `None of the expected texts [${route.expectText.join(", ")}] were found on the page. The page may be blank or rendering incorrectly.`,
        consoleErrors: consoleErrors.slice(0, 5),
      });
    }

    // Check for console errors
    const significantErrors = consoleErrors.filter(
      (e) => !e.includes("favicon") && !e.includes("manifest") && !e.includes("hydrat")
    );
    if (significantErrors.length > 0) {
      reportBug({
        severity: "MEDIUM",
        category: "UI",
        page: route.path,
        title: `${route.label}: ${significantErrors.length} console error(s)`,
        description: `JavaScript console errors detected on page load.`,
        consoleErrors: significantErrors.slice(0, 5),
      });
    }

    // Performance check
    if (loadTime > 8000) {
      reportBug({
        severity: "LOW",
        category: "PERFORMANCE",
        page: route.path,
        title: `${route.label}: Slow page load (${loadTime}ms)`,
        description: `Page took ${loadTime}ms to load. Target is < 8000ms.`,
      });
    }

    // Network failure check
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
      description: `Navigation to ${route.path} threw an error: ${message}`,
    });
  }
}

test.describe("B2B Page Crawler", () => {
  let b2bToken = "";

  test.beforeAll(async () => {
    try {
      const tokens = await getAuthTokens();
      b2bToken = tokens.b2bToken;
    } catch {
      reportBug({
        severity: "CRITICAL",
        category: "AUTH",
        page: "/api/v1/auth/login",
        title: "Cannot authenticate B2B user — backend may be down",
        description: "Failed to get auth tokens. Is the backend running on port 8081?",
      });
    }
  });

  for (const route of B2B_PAGES) {
    test(`${route.label} (${route.path})`, async ({ page }) => {
      if (b2bToken) {
        await loginAsB2B(page, b2bToken);
      }
      await checkPage(page, route);
    });
  }
});
