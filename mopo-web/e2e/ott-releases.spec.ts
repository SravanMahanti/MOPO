import { test, expect } from "@playwright/test";

/**
 * OTT teaser + page regression tests (fix round 4).
 *
 * Two regressions, both from the Dec 6 OTT deploy verify:
 *  1. The teaser vanished whenever totalThisWeek was 0 — and a week with
 *     no new premieres is the common case, so the section was invisible
 *     most weeks. It must fall back to the "Still new" titles instead.
 *  2. fetchOttReleases returned the raw ApiResponse wrapper
 *     { success, data, timestamp } as if it were the payload, so
 *     totalThisWeek / thisWeek / stillNew were undefined and the teaser
 *     (data.thisWeek.flatMap) and the OTT page (spreading data.thisWeek)
 *     threw "Application error: a client-side exception" the moment a
 *     slow fetch resolved. The page must render the wrapped payload and
 *     never crash on it.
 *
 * The backend is mocked at the route level so these tests prove the
 * frontend behaviour without a running backend. The homepage's movie
 * catalogue is stubbed empty so the teaser is the only thing under test.
 */

const OTT_WRAPPER = (overrides: Record<string, unknown>) => ({
  success: true,
  data: {
    weekStart: "2026-12-07",
    weekEnd: "2026-12-13",
    totalThisWeek: 0,
    thisWeek: [],
    stillNew: [
      {
        platform: "ZEE5",
        titles: [
          {
            title: "Srimathi",
            platform: "ZEE5",
            ottReleaseDate: "2026-12-04",
            origin: "ORIGINAL",
            movieId: 968,
            posterUrl: "https://image.tmdb.org/t/p/w500/qhiTtaV29vfqfWP3PIo4pQkXmL3.jpg",
            genre: "Family, Drama",
            runtimeMinutes: 120,
            tmdbRating: 7.5,
            source: "MANUAL",
          },
        ],
      },
    ],
    comingSoon: [],
    tmdbLive: true,
    tmdbTitlesFound: 0,
    sourcesNote: "Test data.",
    ...overrides,
  },
  timestamp: "2026-12-06T00:00:00Z",
});

test.describe("OTT teaser (homepage)", () => {
  test.beforeEach(async ({ page }) => {
    // Stub the movie catalogue empty so the homepage renders without a backend.
    await page.route("**/api/v1/movies*", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          success: true,
          data: { content: [], totalElements: 0, totalPages: 0, number: 0, size: 36 },
          timestamp: "2026-12-06T00:00:00Z",
        }),
      });
    });
    await page.route("**/api/v1/promotions/public*", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({ success: true, data: [], timestamp: "2026-12-06T00:00:00Z" }),
      });
    });
    await page.route("**/api/v1/campaigns*", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          success: true,
          data: { liveCampaigns: [], allCampaigns: [] },
          timestamp: "2026-12-06T00:00:00Z",
        }),
      });
    });
    await page.route("**/api/v1/live-events*", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({ success: true, data: [], timestamp: "2026-12-06T00:00:00Z" }),
      });
    });
  });

  test("shows Still-new titles when totalThisWeek is 0 instead of vanishing", async ({ page }) => {
    await page.route("**/api/v1/ott-releases*", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(OTT_WRAPPER({})),
      });
    });

    await page.goto("/");
    const teaser = page.getByLabel("This week on OTT");
    await expect(teaser).toBeVisible();
    await expect(teaser.getByRole("heading", { name: "Still new on OTT" })).toBeVisible();
    await expect(teaser.getByText("Srimathi")).toBeVisible();
    // No client-side crash: the app shell and footer must still be there.
    await expect(page.getByText("Application error")).toHaveCount(0);
  });

  test("shows this week's count when there are new titles", async ({ page }) => {
    await page.route("**/api/v1/ott-releases*", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(
          OTT_WRAPPER({
            totalThisWeek: 2,
            thisWeek: [
              {
                platform: "Netflix",
                titles: [
                  {
                    title: "New Premiere",
                    platform: "Netflix",
                    ottReleaseDate: "2026-12-09",
                    origin: "ORIGINAL",
                    movieId: null,
                    posterUrl: null,
                    genre: null,
                    runtimeMinutes: null,
                    tmdbRating: null,
                    source: "TMDB",
                  },
                ],
              },
            ],
            stillNew: [],
          }),
        ),
      });
    });

    await page.goto("/");
    const teaser = page.getByLabel("This week on OTT");
    await expect(teaser).toBeVisible();
    await expect(teaser.getByRole("heading", { name: "2 titles streaming this week" })).toBeVisible();
    // The no-poster card shows the title twice (fallback art + title line).
    await expect(teaser.getByText("New Premiere").first()).toBeVisible();
    await expect(page.getByText("Application error")).toHaveCount(0);
  });
});

test.describe("OTT releases page", () => {
  test("renders the wrapped payload without crashing", async ({ page }) => {
    await page.route("**/api/v1/ott-releases*", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(OTT_WRAPPER({})),
      });
    });

    await page.goto("/ott-releases");
    // The server-side fetch is not intercepted (it runs in Node, not the
    // browser), so the page first shows the error state; the client fetch
    // IS intercepted, so "Try again" loads the mocked payload.
    await page.getByRole("button", { name: "Try again" }).click();
    await expect(page.getByRole("heading", { name: "0 titles streaming this week" })).toBeVisible();
    await expect(page.getByText("Still new")).toBeVisible();
    await expect(page.getByText("Srimathi").first()).toBeVisible();
    await expect(page.getByText("Application error")).toHaveCount(0);
  });
});
