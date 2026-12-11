import { test, expect } from "@playwright/test";
import { loginAsB2B, getAuthTokens } from "./helpers/auth";

/**
 * Studio Buzz (/b2b/buzz) smoke tests.
 * Written defensively: the buzz backend may have no tracked movies, no
 * YouTube API key, or no data yet — every one of those must render an
 * honest empty/disabled state, never a crash and never sample numbers.
 */

test.describe("Studio Buzz", () => {
  let b2bToken = "";

  test.beforeAll(async () => {
    try {
      const tokens = await getAuthTokens();
      b2bToken = tokens.b2bToken;
    } catch {
      // Backend down — tests below skip rather than fail noisily.
    }
  });

  test.beforeEach(async ({ page }) => {
    test.skip(!b2bToken, "No B2B auth token — backend may be down");
    await loginAsB2B(page, b2bToken);
    await page.goto("/b2b/buzz");
  });

  test("renders the dashboard shell without crashing", async ({ page }) => {
    await expect(
      page.getByRole("heading", { name: /studio buzz/i })
    ).toBeVisible({ timeout: 30_000 });
    // Either a tracked movie, the empty state, or an honest error — but
    // always the track-a-movie entry point or an explanation.
    await expect(
      page
        .getByRole("button", { name: /track a movie/i })
        .or(page.getByText(/no movies tracked yet/i))
        .or(page.getByText(/couldn't load/i))
        .first()
    ).toBeVisible({ timeout: 30_000 });
  });

  test("no horizontal overflow at 390px", async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 844 });
    await expect(
      page.getByRole("heading", { name: /studio buzz/i })
    ).toBeVisible({ timeout: 30_000 });
    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth
    );
    expect(overflow).toBeLessThanOrEqual(1);
  });

  test("add-movie form validates an empty title", async ({ page }) => {
    const trackButton = page.getByRole("button", { name: /track a movie/i });
    test.skip(!(await trackButton.isVisible().catch(() => false)), "Track button not shown");
    await trackButton.click();
    await page.getByRole("button", { name: /start tracking/i }).click();
    // Native required validation or our inline message — either blocks submit.
    const titleInput = page.getByLabel(/title \*/i);
    const validity = await titleInput.evaluate(
      (el) => (el as HTMLInputElement).validity.valid
    );
    const inlineError = page.getByText(/movie title is required/i);
    expect(validity === false || (await inlineError.isVisible().catch(() => false))).toBe(true);
  });

  test("producer picks reject non-X URLs client-side", async ({ page }) => {
    const urlInput = page.getByLabel(/add a post by url/i);
    test.skip(
      !(await urlInput.isVisible().catch(() => false)),
      "No tracked movie selected — producer picks panel not shown"
    );
    await urlInput.fill("https://example.com/some/post");
    await page.getByRole("button", { name: /add pick/i }).click();
    await expect(page.getByText(/only x\.com or twitter\.com/i)).toBeVisible();
  });
});
