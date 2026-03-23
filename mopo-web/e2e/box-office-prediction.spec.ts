import { test, expect } from "@playwright/test";
import { loginAsB2B, getAuthTokens } from "./helpers/auth";

/**
 * The B2B crawler only loads /b2b/ai/box-office and waits — it does not click
 * "Generate Prediction". This spec mocks the predict API with a partial payload
 * (no comparable_films) to ensure the page does not throw at render time.
 */
test.describe("Box Office Prediction — generate flow", () => {
  test("renders results when API omits comparable_films and uses snake_case", async ({
    page,
  }) => {
    let token = "";
    try {
      const tokens = await getAuthTokens();
      token = tokens.b2bToken;
    } catch {
      test.skip(true, "Backend not available for B2B token");
    }
    if (!token) test.skip(true, "No B2B token — start backend with demo users");

    await page.route("**/api/v1/movies/search**", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          success: true,
          data: {
            items: [
              {
                id: 999001,
                title: "Zootopia 2",
                posterUrl: "",
                year: 2025,
              },
            ],
            page: 0,
            size: 10,
            totalItems: 1,
            totalPages: 1,
            hasNext: false,
            hasPrevious: false,
          },
        }),
      });
    });

    await page.route("**/api/v1/box-office-prediction/predict", async (route) => {
      if (route.request().method() !== "POST") {
        await route.continue();
        return;
      }
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          success: true,
          data: {
            predicted_opening_weekend: 120_000_000,
            predicted_domestic_total: 280_000_000,
            predicted_worldwide_total: 520_000_000,
            confidence_score: 68,
            // Heuristic backend often omits these — must not crash UI
            market_breakdown: { US: 140_000_000, IN: 90_000_000 },
            key_risk_factors: ["Competition from same-week releases"],
            key_strengths: ["Strong franchise recognition"],
          },
          message: "ok",
        }),
      });
    });

    await loginAsB2B(page, token);
    await page.goto("/b2b/ai/box-office", { waitUntil: "domcontentloaded" });
    await page.waitForLoadState("networkidle").catch(() => {});

    const searchInput = page.getByPlaceholder("Search for a movie...");
    await searchInput.click();
    await searchInput.pressSequentially("Zoo", { delay: 100 });
    await expect(page.getByText("Zootopia 2")).toBeVisible({ timeout: 15_000 });
    await page.getByText("Zootopia 2").click();

    await page.getByRole("button", { name: /Generate Prediction/i }).click();

    // Mocked opening weekend 120M — avoids strict-mode clash with FeatureGuide prose ("opening weekend")
    await expect(page.getByText("$120.0M")).toBeVisible({ timeout: 15_000 });
    await expect(page.getByText("Comparable Films")).toBeVisible();
    // No Next.js error overlay
    await expect(page.getByText("Unhandled Runtime Error")).not.toBeVisible();
    await expect(page.getByText("Application error")).not.toBeVisible();
  });
});
