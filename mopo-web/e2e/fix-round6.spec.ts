import { test, expect } from "@playwright/test";

/**
 * Fix round 6 regression tests (NB-6, NB-7, BR-17).
 *
 * NB-6 — Favorite / Watchlist add silently failed. Root cause: the
 * frontend posted to /api/v1/movies/{id}/favorite|watchlist, but no such
 * endpoint exists. MovieApiController (@RequestMapping("/api/v1/movies"))
 * has no favorite/watchlist mapping; the real endpoints live in
 * SocialApiController (@RequestMapping("/api/v1/social")) at
 * /api/v1/social/movies/{id}/favorite|watchlist. The backend answered
 * 404, the api client threw "API Error: 404", and the mutations had no
 * onError — so the button spun (30–60s while the free backend woke) and
 * reverted with no error shown. Proven live Dec 7 with a throwaway
 * account: old path 404s, /social path toggles and the lists update.
 * The list pages had the same wrong path as DELETEs
 * (api.delete(`/api/v1/movies/{id}/favorite|watchlist`)); there is no
 * DELETE endpoint at all — the toggle POST removes the item.
 *
 * NB-7 — the homepage hero prev chevron sat vertically centered
 * (absolute left-2 top-1/2), overlapping the first letter of the huge
 * hero title ("V" of "Vrushakarma"). The chevrons now live in the
 * bottom row with the dots, clear of the title.
 *
 * BR-17 — first Discover load showed a false "No movies found" with no
 * filters. Root cause: publicGet returns null on ANY failure, and the
 * grid queryFn turned that null into an empty page — so a failed first
 * load (cold-start timeout / proxy abort) rendered as "no results", and
 * "Clear Filters" could not fix it because the filters were already the
 * defaults (no query-key change, no refetch); only a reload worked. The
 * queryFn now throws on a null fetch so the page shows an error state
 * with a retry button instead of lying about an empty catalogue.
 *
 * The backend is mocked at the route level so these tests prove the
 * frontend behaviour without a running backend.
 */

const FAN_USER = {
  id: 99,
  name: "Test Fan",
  email: "testfan@example.com",
  role: "B2C_USER",
  totalPoints: 0,
  fanLevel: "Newcomer",
  emailVerified: true,
};

const MAHAVEER = {
  id: 314,
  title: "Mahaveer Karna",
  description: "Based on the Mahabharata.",
  posterUrl: "https://image.tmdb.org/t/p/w500/AkNUpyCIPfr5E57jDrTYJouqXL5.jpg",
  trailerUrl: null,
  genre: "Action, Drama, Adventure",
  language: "Telugu",
  director: "Ramesh Varma",
  cast: "Raghava Lawrence",
  releaseDate: "2026-12-04",
  runtimeMinutes: 0,
  certification: null,
  bannerUrl: null,
  tagline: "Born a Hero Destined Legend",
  tmdbRating: 0,
  tmdbVoteCount: 0,
  popularity: 1,
};

const detailBundle = (isFavorited: boolean, isInWatchlist: boolean) => ({
  success: true,
  data: {
    movie: { ...MAHAVEER },
    reviews: [],
    reviewCount: 0,
    averageRating: 0,
    comments: [],
    isFavorited,
    isInWatchlist,
    userReview: null,
  },
  timestamp: "2026-12-07T00:00:00Z",
});

const EMPTY_LIST = {
  success: true,
  data: [],
  timestamp: "2026-12-07T00:00:00Z",
};

async function mockSignedInFan(page: import("@playwright/test").Page) {
  // The B2C layout hydrates the session from GET /api/v1/auth/me on
  // mount; returning a fan user makes the detail-page action buttons
  // fire their mutations instead of showing the sign-in hint.
  await page.route("**/api/v1/auth/me", async (route) => {
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify({ success: true, data: FAN_USER, timestamp: "2026-12-07T00:00:00Z" }),
    });
  });
}

async function mockDetailSubFetches(page: import("@playwright/test").Page) {
  // The detail page's secondary sections degrade to empty when these
  // fail; mock them so the page under test is stable.
  for (const path of ["similar", "rating", "box-office", "trivia", "quotes", "videos", "content"]) {
    await page.route(`**/api/v1/movies/314/${path}`, async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(EMPTY_LIST),
      });
    });
  }
  await page.route("**/api/v1/recommendations/movies/314/similar", async (route) => {
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify(EMPTY_LIST),
    });
  });
}

test.describe("NB-6: favorite / watchlist add uses the real /social endpoints", () => {
  test("Favorite posts to /api/v1/social and flips the button to Favorited", async ({ page }) => {
    let favorited = false;
    const seenUrls: string[] = [];
    page.on("request", (req) => seenUrls.push(req.url()));

    await mockSignedInFan(page);
    await mockDetailSubFetches(page);
    await page.route("**/api/v1/movies/314", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(detailBundle(favorited, false)),
      });
    });
    await page.route("**/api/v1/social/movies/314/favorite", async (route) => {
      favorited = true;
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          success: true,
          data: { favorited: true, totalFavorites: 1 },
          timestamp: "2026-12-07T00:00:00Z",
        }),
      });
    });

    await page.goto("/b2c/movies/314");
    await expect(page.locator("h1", { hasText: "Mahaveer Karna" })).toBeVisible();
    await page.getByRole("button", { name: "Favorite", exact: true }).click();
    await expect(page.getByRole("button", { name: "Favorited", exact: true })).toBeVisible();

    // The old unmapped path must never be called; the real endpoint must.
    expect(seenUrls.some((u) => u.includes("/api/v1/movies/314/favorite"))).toBe(false);
    expect(seenUrls.some((u) => u.includes("/api/v1/social/movies/314/favorite"))).toBe(true);
    await expect(page.getByText("Application error")).toHaveCount(0);
  });

  test("Watchlist posts to /api/v1/social and flips the button to In Watchlist", async ({ page }) => {
    let inWatchlist = false;
    const seenUrls: string[] = [];
    page.on("request", (req) => seenUrls.push(req.url()));

    await mockSignedInFan(page);
    await mockDetailSubFetches(page);
    await page.route("**/api/v1/movies/314", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(detailBundle(false, inWatchlist)),
      });
    });
    await page.route("**/api/v1/social/movies/314/watchlist", async (route) => {
      inWatchlist = true;
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          success: true,
          data: { inWatchlist: true, totalWatchlist: 1 },
          timestamp: "2026-12-07T00:00:00Z",
        }),
      });
    });

    await page.goto("/b2c/movies/314");
    await expect(page.locator("h1", { hasText: "Mahaveer Karna" })).toBeVisible();
    await page.getByRole("button", { name: "Add to Watchlist", exact: true }).click();
    await expect(page.getByRole("button", { name: "In Watchlist", exact: true })).toBeVisible();

    expect(seenUrls.some((u) => u.includes("/api/v1/movies/314/watchlist"))).toBe(false);
    expect(seenUrls.some((u) => u.includes("/api/v1/social/movies/314/watchlist"))).toBe(true);
    await expect(page.getByText("Application error")).toHaveCount(0);
  });

  test("A failed favorite shows an inline error instead of silently reverting", async ({ page }) => {
    await mockSignedInFan(page);
    await mockDetailSubFetches(page);
    await page.route("**/api/v1/movies/314", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(detailBundle(false, false)),
      });
    });
    await page.route("**/api/v1/social/movies/314/favorite", async (route) => {
      await route.fulfill({
        status: 500,
        contentType: "application/json",
        body: JSON.stringify({ success: false, error: "Failed to toggle favorite" }),
      });
    });

    await page.goto("/b2c/movies/314");
    await expect(page.locator("h1", { hasText: "Mahaveer Karna" })).toBeVisible();
    await page.getByRole("button", { name: "Favorite", exact: true }).click();
    // Before the fix the button silently reverted with no message at all.
    await expect(page.getByText("Failed to toggle favorite")).toBeVisible();
    await expect(page.getByRole("button", { name: "Favorite", exact: true })).toBeVisible();
    await expect(page.getByText("Application error")).toHaveCount(0);
  });
});

test.describe("BR-17: a failed Discover load is an error state, not 'No movies found'", () => {
  test("failed fetch shows 'Couldn't load movies' with retry; retry repopulates the grid", async ({
    page,
  }) => {
    let failMovies = true;
    const MOVIES = [
      {
        id: 201,
        title: "Test Film One",
        description: "First test film.",
        posterUrl: null,
        trailerUrl: null,
        genre: "Action",
        language: "Telugu",
        director: "Test Director",
        cast: "Test Actor",
        releaseDate: "2026-12-04",
        runtimeMinutes: 120,
        certification: null,
        bannerUrl: null,
        tagline: null,
        tmdbRating: 7.5,
        tmdbVoteCount: 120,
        popularity: 9,
      },
    ];
    await page.route("**/api/v1/movies*", async (route) => {
      if (failMovies) {
        await route.fulfill({
          status: 500,
          contentType: "application/json",
          body: JSON.stringify({ success: false, error: "boom" }),
        });
        return;
      }
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          success: true,
          data: {
            items: MOVIES,
            page: 0,
            size: 18,
            totalItems: 1,
            totalPages: 1,
            hasNext: false,
            hasPrevious: false,
          },
          timestamp: "2026-12-07T00:00:00Z",
        }),
      });
    });

    await page.goto("/b2c/discover");
    // Before the fix this settled on "No movies found" with no filters.
    await expect(page.getByText("Couldn't load movies")).toBeVisible();
    await expect(page.getByText("No movies found")).toHaveCount(0);

    // Retry with the backend healthy again: the grid repopulates.
    failMovies = false;
    await page.getByRole("button", { name: "Try again", exact: true }).click();
    await expect(page.locator('a[href="/b2c/movies/201"]')).toBeVisible();
    await expect(page.getByText("Test Film One")).toBeVisible();
    await expect(page.getByText("Application error")).toHaveCount(0);
  });
});

test.describe("NB-7: homepage hero chevrons do not overlap the title", () => {
  test("prev/next chevrons sit in the bottom row, clear of the hero title", async ({ page }) => {
    const HERO_MOVIES = [
      {
        ...MAHAVEER,
        id: 401,
        title: "Vrushakarma",
        tagline: "A mystery unfolds.",
        genre: "Mystery",
        releaseDate: "2026-12-06",
        runtimeMinutes: 174,
        tmdbRating: 0,
        tmdbVoteCount: 0,
      },
      {
        ...MAHAVEER,
        id: 402,
        title: "Second Release",
        tagline: "Another new film.",
        genre: "Drama",
        releaseDate: "2026-12-04",
        runtimeMinutes: 130,
        tmdbRating: 6.4,
        tmdbVoteCount: 80,
      },
    ];
    await page.route("**/api/v1/movies*", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          success: true,
          data: {
            items: HERO_MOVIES,
            page: 0,
            size: 36,
            totalItems: 2,
            totalPages: 1,
            hasNext: false,
            hasPrevious: false,
          },
          timestamp: "2026-12-07T00:00:00Z",
        }),
      });
    });
    for (const path of ["promotions/public", "campaigns", "live-events", "ott-releases"]) {
      await page.route(`**/api/v1/${path}*`, async (route) => {
        await route.fulfill({
          status: 200,
          contentType: "application/json",
          body: JSON.stringify({ success: true, data: [], timestamp: "2026-12-07T00:00:00Z" }),
        });
      });
    }

    await page.goto("/");
    const title = page.locator("h1.font-display").first();
    await expect(title).toContainText("Vrushakarma");
    const prev = page.getByRole("button", { name: "Previous latest release" });
    const next = page.getByRole("button", { name: "Next latest release" });
    await expect(prev).toBeVisible();
    await expect(next).toBeVisible();

    // Before the fix the prev chevron was vertically centered (top-1/2),
    // overlapping the title's vertical span. Now both chevrons live in
    // the bottom row with the dots, below the title block.
    const titleBox = await title.boundingBox();
    const prevBox = await prev.boundingBox();
    const nextBox = await next.boundingBox();
    expect(titleBox).not.toBeNull();
    expect(prevBox).not.toBeNull();
    expect(nextBox).not.toBeNull();
    if (titleBox && prevBox) {
      expect(prevBox.y).toBeGreaterThanOrEqual(titleBox.y + titleBox.height);
    }
    if (titleBox && nextBox) {
      expect(nextBox.y).toBeGreaterThanOrEqual(titleBox.y + titleBox.height);
    }
    await expect(page.getByText("Application error")).toHaveCount(0);
  });
});
