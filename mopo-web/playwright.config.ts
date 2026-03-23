import { defineConfig, devices } from "@playwright/test";

/**
 * MOPO Automated Test Configuration
 *
 * Run: npx playwright test
 * Report: npx playwright show-report
 *
 * This crawls through every B2B and B2C page, tests authentication,
 * API endpoints, and generates a bug report.
 */
export default defineConfig({
  testDir: "./e2e",
  outputDir: "./e2e/results",
  globalSetup: "./e2e/global-setup.ts",
  globalTeardown: "./e2e/global-teardown.ts",
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  workers: process.env.CI ? 2 : 4,
  reporter: [
    ["html", { outputFolder: "./e2e/reports/html", open: "never" }],
    ["json", { outputFile: "./e2e/reports/results.json" }],
    ["list"],
  ],
  use: {
    baseURL: process.env.TEST_BASE_URL || "http://localhost:3000",
    trace: "on-first-retry",
    screenshot: "only-on-failure",
    video: "retain-on-failure",
    actionTimeout: 10000,
    navigationTimeout: 15000,
  },
  projects: [
    {
      name: "chromium",
      use: { ...devices["Desktop Chrome"] },
    },
  ],
  /* Start dev server before tests if not already running */
  webServer: process.env.CI
    ? undefined
    : {
        command: "npm run dev",
        url: "http://localhost:3000",
        reuseExistingServer: true,
        timeout: 30000,
      },
});
